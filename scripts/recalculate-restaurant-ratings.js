'use strict';

const fs = require('fs');
const path = require('path');

const PROJECT_ID = 'app-review-b49ea';
const ROOT = path.resolve(__dirname, '..');
const CREDENTIAL_PATH = path.join(ROOT, 'secrets', 'service-account.json');
const DRY_RUN = process.argv.includes('--dry-run');

async function main() {
  if (!fs.existsSync(CREDENTIAL_PATH)) throw new Error('Không tìm thấy service account');
  const credential = JSON.parse(fs.readFileSync(CREDENTIAL_PATH, 'utf8'));
  if (credential.project_id !== PROJECT_ID) throw new Error('Sai Firebase project');

  const admin = require('firebase-admin');
  if (!admin.apps.length) {
    admin.initializeApp({ credential: admin.credential.cert(credential), projectId: PROJECT_ID });
  }
  const db = admin.firestore();
  const [restaurantSnapshot, approvedSnapshot] = await Promise.all([
    db.collection('Restaurants').get(),
    db.collection('reviews').where('status', '==', 'approved').get()
  ]);

  const restaurantIds = new Set(restaurantSnapshot.docs.map(document => document.id));
  const aggregate = new Map([...restaurantIds].map(id => [id, { sum: 0, count: 0 }]));
  for (const review of approvedSnapshot.docs) {
    const data = review.data();
    if (!restaurantIds.has(data.restaurantId)) throw new Error(`Review orphan: ${review.id}`);
    if (typeof data.rating !== 'number' || !Number.isFinite(data.rating)
        || data.rating < 1 || data.rating > 5) {
      throw new Error(`Approved review rating không hợp lệ: ${review.id}`);
    }
    const value = aggregate.get(data.restaurantId);
    value.sum += data.rating;
    value.count++;
  }

  console.log(`✓ Project: ${PROJECT_ID}`);
  console.log(`✓ Restaurants: ${restaurantIds.size}`);
  console.log(`✓ Approved reviews: ${approvedSnapshot.size}`);
  for (const [id, value] of aggregate) {
    const rating = value.count === 0 ? 0 : value.sum / value.count;
    console.log(`  ${id}: rating=${rating.toFixed(3)} reviewCount=${value.count}`);
  }
  if (DRY_RUN) {
    console.log('✓ Dry-run: không ghi Firestore');
    return;
  }

  const batch = db.batch();
  const timestamp = admin.firestore.FieldValue.serverTimestamp();
  for (const [id, value] of aggregate) {
    batch.set(db.collection('Restaurants').doc(id), {
      rating: value.count === 0 ? 0 : value.sum / value.count,
      reviewCount: value.count,
      avgRating: admin.firestore.FieldValue.delete(),
      totalReviews: admin.firestore.FieldValue.delete(),
      ratingUpdatedAt: timestamp
    }, { merge: true });
  }
  await batch.commit();

  const verified = await db.getAll(...[...restaurantIds]
    .map(id => db.collection('Restaurants').doc(id)));
  for (const document of verified) {
    const expected = aggregate.get(document.id);
    const expectedRating = expected.count === 0 ? 0 : expected.sum / expected.count;
    const data = document.data();
    if (data.reviewCount !== expected.count || Math.abs(data.rating - expectedRating) > 1e-9) {
      throw new Error(`Aggregate verify failed: ${document.id}`);
    }
  }
  console.log(`✓ Verified: ${verified.length}/${restaurantIds.size}`);
}

main().catch(error => {
  console.error(`Recalculate failed: ${error.message}`);
  process.exitCode = 1;
});
