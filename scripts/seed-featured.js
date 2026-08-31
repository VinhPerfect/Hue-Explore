'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

const dryRun = process.argv.includes('--dry-run');
const credentialPath = path.resolve(__dirname, '..', 'secrets', 'service-account.json');
if (!fs.existsSync(credentialPath)) throw new Error('Thiếu secrets/service-account.json');
const credential = require(credentialPath);
if (credential.project_id !== 'app-review-b49ea') throw new Error('Firebase project không đúng.');

admin.initializeApp({ credential: admin.credential.cert(credential) });
const db = admin.firestore();

const featured = {
  Restaurants: {
    restaurant_001: 1,
    restaurant_002: 2,
    restaurant_003: 3,
    restaurant_004: 4
  },
  entertainments: {
    ent_cinestar_hue: 1,
    ent_kinh_thanh_hue: 2,
    ent_starlight_hue: 3,
    ent_tiniworld_aeon_hue: 4
  }
};

async function prepareCollection(collectionName) {
  const snapshot = await db.collection(collectionName).get();
  const known = new Set(snapshot.docs.map(doc => doc.id));
  for (const id of Object.keys(featured[collectionName])) {
    if (!known.has(id)) throw new Error(`${collectionName}/${id} không tồn tại; dừng để tránh tạo document giả.`);
  }

  const writes = [];
  for (const doc of snapshot.docs) {
    const data = doc.data();
    const changes = {};
    if (typeof data.isFeatured !== 'boolean') {
      changes.isFeatured = Object.prototype.hasOwnProperty.call(featured[collectionName], doc.id);
    }
    if (typeof data.featuredOrder !== 'number') {
      changes.featuredOrder = featured[collectionName][doc.id] || 999;
    }
    if (Object.keys(changes).length) writes.push({ ref: doc.ref, id: doc.id, changes });
  }
  return { snapshot, writes };
}

async function run() {
  console.log(`Firebase project verified: ${credential.project_id}`);
  const prepared = {};
  for (const name of ['Restaurants', 'entertainments']) {
    prepared[name] = await prepareCollection(name);
    console.log(`${name}: existing=${prepared[name].snapshot.size}, pendingUpdates=${prepared[name].writes.length}`);
  }

  if (dryRun) {
    console.log('DRY-RUN valid; no Firestore writes performed.');
    return;
  }

  const batch = db.batch();
  for (const name of Object.keys(prepared)) {
    for (const write of prepared[name].writes) batch.set(write.ref, write.changes, { merge: true });
  }
  await batch.commit();

  for (const name of ['Restaurants', 'entertainments']) {
    const result = await db.collection(name).where('isFeatured', '==', true).get();
    const rows = result.docs
      .map(doc => ({ id: doc.id, name: doc.get('name'), order: doc.get('featuredOrder') }))
      .sort((a, b) => a.order - b.order);
    console.log(`${name} featured verified=${rows.length}: ${rows.map(row => `${row.order}:${row.name}`).join(' | ')}`);
  }
}

run().catch(error => {
  console.error(`Featured seed failed: ${error.message}`);
  process.exitCode = 1;
});
