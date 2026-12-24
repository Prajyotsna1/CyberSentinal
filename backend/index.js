'use strict';

const { initializeApp } = require('firebase-admin/app');
const { getAuth } = require('firebase-admin/auth');
const { getFirestore, FieldPath } = require('firebase-admin/firestore');
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { onSchedule } = require('firebase-functions/v2/scheduler');
const { summary, validate, change, authorize } = require('./contract');
const { finishDeletion, sweep } = require('./jobs');

initializeApp();
const db = getFirestore();
const auth = getAuth();

function localOnly() {
  const env = process.env;
  if (env.FUNCTIONS_EMULATOR !== 'true' || env.GCLOUD_PROJECT !== 'demo-cybersentinel' ||
      env.FIRESTORE_EMULATOR_HOST !== '127.0.0.1:8080' || env.FIREBASE_AUTH_EMULATOR_HOST !== '127.0.0.1:9099') {
    throw new HttpsError('unavailable', 'Account service disabled.');
  }
}

function visible(snapshot, now) {
  const stored = snapshot.data();
  if (!stored || stored.deleted || stored.expiresAt <= now) return null;
  const record = summary(stored.summary, now);
  if (record.id !== snapshot.id || record.expiresAt !== stored.expiresAt) {
    throw new HttpsError('data-loss', 'Invalid stored record.');
  }
  return record;
}

exports.account = onCall(async request => {
  localOnly();
  const { auth: identity, data } = request;
  if (!identity) throw new HttpsError('unauthenticated', 'Sign in first.');
  validate(data, Date.now());
  const user = db.collection('users').doc(identity.uid);
  const summaries = user.collection('summaries');
  const deleting = data.op === 'deleteAccount';
  try {
    const result = await db.runTransaction(async tx => {
      if ((await tx.get(user)).get('deleting')) {
        throw new HttpsError('failed-precondition', 'Deletion in progress.');
      }
      authorize(identity.token, await auth.getUser(identity.uid), deleting, Date.now());
      if (deleting) {
        tx.set(user, { deleting: true, requestedAt: Date.now() });
        return;
      }
      if (data.op === 'list') {
        let query = summaries.orderBy(FieldPath.documentId()).limit(25);
        if (data.after) query = query.startAfter(data.after);
        const page = await tx.get(query);
        const now = Date.now();
        const items = page.docs.map(doc => visible(doc, now)).filter(Boolean)
          .map(({ id, savedAt, expiresAt, revision }) => ({ id, savedAt, expiresAt, revision }));
        return { items, after: page.size === 25 ? page.docs.at(-1).id : null };
      }
      const ref = summaries.doc(data.op === 'put' ? data.summary.id : data.id);
      const snapshot = await tx.get(ref);
      if (data.op === 'get') {
        const record = visible(snapshot, Date.now());
        if (!record) throw new HttpsError('not-found', 'Summary unavailable.');
        return { summary: record };
      }
      const current = snapshot.data();
      const next = change(current, data, Date.now());
      if (next !== current) tx.set(ref, next);
      return next.deleted ? { deleted: true } : { revision: next.summary.revision };
    });
    if (!deleting) return result;
    await finishDeletion(user, auth);
    return { deleted: true };
  } catch (error) {
    if (error instanceof HttpsError) throw error;
    if (error.code === 'auth/user-not-found') throw new HttpsError('unauthenticated', 'Sign in again.');
    throw new HttpsError('unavailable', 'Unable to confirm the operation.');
  }
});

exports.cleanup = onSchedule('every 15 minutes', async () => {
  localOnly();
  try {
    const counts = await sweep(db, auth, Date.now());
    if (counts.more) console.warn('Account cleanup pending', counts);
    else console.info('Account cleanup', counts);
  } catch {
    // SDK errors may contain document paths. Keep scheduler diagnostics aggregate-only.
    throw new Error('Account cleanup unavailable');
  }
});
