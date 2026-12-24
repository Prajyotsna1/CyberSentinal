'use strict';

const { HttpsError } = require('firebase-functions/v2/https');
const { isDeepStrictEqual } = require('node:util');

const RETENTION = 30 * 24 * 60 * 60 * 1000;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
const CUES = new Set([
  'MESSAGE', 'PROTECTIVE', 'PAYMENT_REQUEST', 'DISCLOSURE', 'REFUND', 'SCRIPT', 'CLAIMED_ROLE',
  'THREAT', 'URGENCY', 'SECRECY', 'GIVE_CODE', 'GIVE_PIN', 'SEND_MONEY', 'SHARE_SCREEN',
  'PIN_FOR_RECEIPT', 'BYPASS_WARNING',
]);

function requireValid(ok) {
  if (!ok) throw new HttpsError('invalid-argument', 'Invalid summary request.');
}

function exact(value, fields) {
  requireValid(value && typeof value === 'object' && !Array.isArray(value) &&
    Object.keys(value).length === fields.length && fields.every(k => Object.hasOwn(value, k)));
}

function id(value) {
  requireValid(typeof value === 'string' && UUID.test(value));
}

function lifetime(record, now) {
  id(record.id);
  requireValid(Number.isSafeInteger(record.savedAt) && record.savedAt > 0 && record.savedAt <= now &&
    record.expiresAt === record.savedAt + RETENTION);
  if (record.expiresAt <= now) throw new HttpsError('failed-precondition', 'Summary expired.');
}

// Never spread a client object into storage. Reads pass through the same allowlist.
function summary(record, now) {
  const fields = ['schemaVersion', 'id', 'savedAt', 'expiresAt', 'revision', 'category', 'cues', 'intent'];
  const amount = record != null && Object.hasOwn(record, 'paise');
  exact(record, amount ? [...fields, 'paise'] : fields);
  lifetime(record, now);
  const { schemaVersion, id, savedAt, expiresAt, revision, category, cues, intent, paise } = record;
  requireValid(schemaVersion === 1 && Number.isSafeInteger(revision) && revision >= 1 && revision <= 2147483647);
  requireValid(Array.isArray(cues) && cues.length >= 1 && cues.length <= CUES.size &&
    cues.every(c => CUES.has(c)) && new Set(cues).size === cues.length);
  const payment = cues.includes('PAYMENT_REQUEST');
  requireValid(category === (payment ? 'PAYMENT' : 'MESSAGE'));
  requireValid(intent === 'UNSURE' || (payment && (intent === 'PAY' || intent === 'RECEIVE')));
  requireValid(!amount || (payment && Number.isSafeInteger(paise) && paise > 0));
  const result = { schemaVersion, id, savedAt, expiresAt, revision, category, cues: [...cues], intent };
  if (amount) result.paise = paise;
  return result;
}

function validate(data, now) {
  requireValid(data && typeof data === 'object' && Buffer.byteLength(JSON.stringify(data)) <= 2048);
  if (data.op === 'deleteAccount') {
    exact(data, ['op', 'confirm']);
    requireValid(data.confirm === true);
    return;
  }
  requireValid(data.consentVersion === 1);
  const common = ['op', 'consentVersion'];
  switch (data.op) {
    case 'get':
      exact(data, [...common, 'id']);
      id(data.id);
      return;
    case 'list':
      exact(data, [...common, 'after']);
      if (data.after !== null) id(data.after);
      return;
    case 'put':
      exact(data, [...common, 'operationId', 'summary', 'amountConfirmed']);
      id(data.operationId);
      requireValid(data.amountConfirmed === Object.hasOwn(summary(data.summary, now), 'paise'));
      return;
    case 'delete':
      exact(data, [...common, 'operationId', 'id', 'savedAt', 'expiresAt']);
      id(data.operationId);
      lifetime(data, now);
      return;
    default:
      requireValid(false);
  }
}

// The caller reads the current version and writes the result in one transaction.
// A deletion can precede an offline create. Leave a marker even in that case.
function change(current, data, now) {
  validate(data, now);
  const deletion = data.op === 'delete';
  requireValid(deletion || data.op === 'put');
  const { id, savedAt, expiresAt } = deletion ? data : data.summary;
  if (current && (current.expiresAt !== expiresAt || current.id !== id)) {
    throw new HttpsError('aborted', 'Review the current version.');
  }
  if (deletion) return { id, expiresAt, deleted: true };
  if (current?.deleted) throw new HttpsError('failed-precondition', 'Summary deleted.');
  const next = summary(data.summary, now);
  if (current?.operationId === data.operationId && isDeepStrictEqual(current.summary, next)) return current;
  if (current?.operationId === data.operationId || next.revision !== (current?.summary.revision ?? 0) + 1 ||
      (current && current.summary.savedAt !== savedAt)) {
    throw new HttpsError('aborted', 'Review the current version.');
  }
  return { id, expiresAt, operationId: data.operationId, summary: next };
}

function authorize(token, user, deleting, now) {
  const validAfter = Date.parse(user.tokensValidAfterTime);
  if (!Number.isFinite(validAfter) || user.disabled || !Number.isSafeInteger(token.auth_time) ||
      token.auth_time * 1000 < validAfter ||
      token.auth_time * 1000 > now || token.email !== user.email ||
      token.firebase?.sign_in_provider !== 'password') {
    throw new HttpsError('unauthenticated', 'Sign in again.');
  }
  if (deleting) {
    if (now - token.auth_time * 1000 > 300000) {
      throw new HttpsError('unauthenticated', 'Sign in again before deletion.');
    }
  } else if (!user.emailVerified || token.email_verified !== true) {
    throw new HttpsError('permission-denied', 'Verify your email first.');
  }
}

module.exports = { RETENTION, summary, validate, change, authorize };
