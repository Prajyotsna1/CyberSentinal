'use strict';

// A durable deletion marker also locks out new summary transactions. If the
// worker stops midway, a later sweep repeats the cleanup before clearing it.
async function finishDeletion(user, auth) {
  const marker = (await user.get()).get('deleting');
  if (marker !== true && marker !== 'retry') return false;
  try {
    await auth.updateUser(user.id, { disabled: true });
    await auth.revokeRefreshTokens(user.id);
  } catch (error) {
    if (error.code !== 'auth/user-not-found') throw error;
  }
  await user.firestore.recursiveDelete(user.collection('summaries'));
  try {
    await auth.deleteUser(user.id);
  } catch (error) {
    if (error.code !== 'auth/user-not-found') throw error;
  }
  await user.delete();
  return true;
}

async function sweep(db, auth, now) {
  // Both markers block account transactions. Keep accepting existing boolean
  // locks and rotate failed requests behind older retries. Reserve capacity
  // for each queue so a page of unavailable identities cannot starve the other.
  const users = db.collection('users');
  const [fresh, retry] = await Promise.all([
    users.where('deleting', '==', true).limit(21).get(),
    users.orderBy('retryOrder').limit(21).get(),
  ]);
  const jobs = new Map();
  for (let i = 0; i < 21; i++) {
    for (const job of [fresh.docs[i], retry.docs[i]]) {
      if (job && [true, 'retry'].includes(job.get('deleting'))) jobs.set(job.id, job);
    }
  }
  let completed = 0, failed = 0, requeueFailures = 0;
  for (const job of [...jobs.values()].slice(0, 20)) {
    try {
      if (await finishDeletion(job.ref, auth)) completed++;
    } catch {
      failed++;
      try {
        // Never recreate a lock removed by an overlapping successful deletion.
        await job.ref.update({ deleting: 'retry', retryOrder: now }, { lastUpdateTime: job.updateTime });
      } catch {
        requeueFailures++;
      }
    }
  }
  const expired = await db.collectionGroup('summaries').where('expiresAt', '<=', now)
    .orderBy('expiresAt').limit(251).get();
  const page = expired.docs.slice(0, 250);
  const batch = db.batch();
  for (const item of page) batch.delete(item.ref, { lastUpdateTime: item.updateTime });
  if (page.length) await batch.commit();
  const maxObservedRequestAgeMs = Math.max(0, ...Array.from(jobs.values(), job => now - (job.get('requestedAt') ?? now)));
  const oldestExpiryMs = expired.empty ? 0 : now - expired.docs[0].get('expiresAt');
  return { completed, failed, requeueFailures, purged: page.length, maxObservedRequestAgeMs, oldestExpiryMs,
    more: failed > 0 || expired.size > 250 || jobs.size > 20 };
}

module.exports = { finishDeletion, sweep };
