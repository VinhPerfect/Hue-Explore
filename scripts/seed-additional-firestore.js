'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

const PROJECT_ID = 'app-review-b49ea';
const DRY_RUN = process.argv.includes('--dry-run');
const CATEGORIES_ONLY = process.argv.includes('--categories-only');
const credentialPath = path.resolve(__dirname, '..', 'secrets', 'service-account.json');

function credential() {
  if (!fs.existsSync(credentialPath)) throw new Error('Không tìm thấy secrets/service-account.json');
  const value = JSON.parse(fs.readFileSync(credentialPath, 'utf8'));
  if (value.project_id !== PROJECT_ID) throw new Error(`Sai Firebase project: ${value.project_id || '(trống)'}`);
  return value;
}

const categories = [
  ['category_001', 'Món nước', 'mon_nuoc', 1, 'https://upload.wikimedia.org/wikipedia/commons/thumb/e/ee/B%C3%BAn_b%C3%B2_Hu%E1%BA%BF_minh28397.jpg/960px-B%C3%BAn_b%C3%B2_Hu%E1%BA%BF_minh28397.jpg'],
  ['category_002', 'Cơm', 'com', 2, 'https://upload.wikimedia.org/wikipedia/commons/thumb/0/00/L%E1%BB%85_h%E1%BB%99i_%E1%BA%A9m_th%E1%BB%B1c_C%E1%BB%ADa_Vi%E1%BB%87t_th4n2023_%C4%91%E1%BA%B7c_s%E1%BA%A3n_c%C6%A1m_h%E1%BA%BFn_V%C4%A9_D%E1%BA%A1_%283%29.jpg/960px-L%E1%BB%85_h%E1%BB%99i_%E1%BA%A9m_th%E1%BB%B1c_C%E1%BB%ADa_Vi%E1%BB%87t_th4n2023_%C4%91%E1%BA%B7c_s%E1%BA%A3n_c%C6%A1m_h%E1%BA%BFn_V%C4%A9_D%E1%BA%A1_%283%29.jpg'],
  ['category_003', 'Bún - Phở', 'bun_pho', 3, 'https://upload.wikimedia.org/wikipedia/commons/thumb/0/00/Bun-Bo-Hue-from-Huong-Giang-2011.jpg/960px-Bun-Bo-Hue-from-Huong-Giang-2011.jpg'],
  ['category_004', 'Đặc sản miền Trung', 'dac_san_mien_trung', 4, 'https://upload.wikimedia.org/wikipedia/commons/thumb/0/0d/B%C3%A1nh_b%C3%A8o_ch%C3%A9n.jpg/960px-B%C3%A1nh_b%C3%A8o_ch%C3%A9n.jpg'],
  ['category_005', 'Ăn vặt', 'an_vat', 5, 'https://upload.wikimedia.org/wikipedia/commons/thumb/d/dc/Chi_ti%E1%BA%BFt_b%C3%A1nh_tr%C3%A1ng_tr%E1%BB%99n_C%C3%B4_Hai_Th%E1%BA%A3o_.jpg/960px-Chi_ti%E1%BA%BFt_b%C3%A1nh_tr%C3%A1ng_tr%E1%BB%99n_C%C3%B4_Hai_Th%E1%BA%A3o_.jpg'],
  ['category_006', 'Đồ chay', 'do_chay', 6, 'https://upload.wikimedia.org/wikipedia/commons/thumb/0/02/G%E1%BB%8Fi_Cu%E1%BB%91n_Chay_Vietnamese_Fresh_Vegetarian_Spring_Roll_2019-1599.jpg/960px-G%E1%BB%8Fi_Cu%E1%BB%91n_Chay_Vietnamese_Fresh_Vegetarian_Spring_Roll_2019-1599.jpg'],
  ['category_007', 'Hải sản', 'hai_san', 7, 'https://upload.wikimedia.org/wikipedia/commons/thumb/4/43/Seafood_with_Bia_Viet%2C_Ho_Chi_Minh_City%2C_2023_%2801%29.jpg/960px-Seafood_with_Bia_Viet%2C_Ho_Chi_Minh_City%2C_2023_%2801%29.jpg'],
  ['category_008', 'Tráng miệng', 'trang_mieng', 8, 'https://upload.wikimedia.org/wikipedia/commons/thumb/d/d1/L%E1%BB%85_h%E1%BB%99i_%E1%BA%A9m_th%E1%BB%B1c_C%E1%BB%ADa_Vi%E1%BB%87t_th4n2023_%C4%91%E1%BA%B7c_s%E1%BA%A3n_m%C3%B3n_ch%C3%A8_Hu%E1%BA%BF_%28ch%C3%A8_h%E1%BA%A1t_sen%29_%282%29.jpg/960px-L%E1%BB%85_h%E1%BB%99i_%E1%BA%A9m_th%E1%BB%B1c_C%E1%BB%ADa_Vi%E1%BB%87t_th4n2023_%C4%91%E1%BA%B7c_s%E1%BA%A3n_m%C3%B3n_ch%C3%A8_Hu%E1%BA%BF_%28ch%C3%A8_h%E1%BA%A1t_sen%29_%282%29.jpg']
].map(([id, name, slug, order, iconUrl]) => ({ id, data: { name, slug, order, iconUrl, categoryType: 'food', active: true } }));

const reviewLikes = Array.from({ length: 10 }, (_, index) => ({
  id: `review_like_${String(index + 1).padStart(3, '0')}`,
  data: {
    reviewId: `review_${String(index + 1).padStart(3, '0')}`,
    userId: `user_${String((index % 5) + 1).padStart(3, '0')}`
  }
}));

const reports = [
  {
    id: 'report_001',
    data: { reporterId: 'user_002', targetType: 'review', targetId: 'review_019', reason: 'Nội dung cần được kiểm tra lại', status: 'pending' }
  },
  {
    id: 'report_002',
    data: { reporterId: 'user_003', targetType: 'review', targetId: 'review_020', reason: 'Thông tin có thể không phù hợp', status: 'pending' }
  },
  {
    id: 'report_003',
    data: { reporterId: 'user_004', targetType: 'restaurant', targetId: 'restaurant_005', reason: 'Đề nghị kiểm tra thông tin địa điểm', status: 'resolved' }
  }
];

const allGroups = [
  ['categories', categories],
  ['reviewLikes', reviewLikes],
  ['reports', reports]
];
const groups = CATEGORIES_ONLY ? [['categories', categories]] : allGroups;

function printPlan() {
  console.log(`✓ Firebase project: ${PROJECT_ID}`);
  console.log(`✓ Mode: ${DRY_RUN ? 'DRY RUN (không ghi Firestore)' : 'SEED THẬT'}`);
  for (const [name, items] of groups) console.log(`✓ ${name}: ${items.length}`);
}

async function validateReferences(db) {
  const restaurantIds = Array.from({ length: 10 }, (_, i) => `restaurant_${String(i + 1).padStart(3, '0')}`);
  const userIds = Array.from({ length: 5 }, (_, i) => `user_${String(i + 1).padStart(3, '0')}`);
  const reviewIds = Array.from({ length: 20 }, (_, i) => `review_${String(i + 1).padStart(3, '0')}`);
  const refs = [
    ...restaurantIds.map(id => db.collection('Restaurants').doc(id)),
    ...userIds.map(id => db.collection('users').doc(id)),
    ...reviewIds.map(id => db.collection('reviews').doc(id))
  ];
  const snapshots = await db.getAll(...refs);
  if (snapshots.some(snapshot => !snapshot.exists)) throw new Error('Thiếu restaurant/user/review được dữ liệu bổ sung tham chiếu tới');
}

async function main() {
  const serviceAccount = credential();
  printPlan();
  if (DRY_RUN) {
    console.log('✓ Dry-run completed; Firestore không bị thay đổi');
    return;
  }

  admin.initializeApp({ credential: admin.credential.cert(serviceAccount), projectId: PROJECT_ID });
  const db = admin.firestore();
  if (!CATEGORIES_ONLY) await validateReferences(db);

  const timestamp = admin.firestore.FieldValue.serverTimestamp();
  const batch = db.batch();
  for (const [collection, items] of groups) {
    for (const item of items) {
      batch.set(db.collection(collection).doc(item.id), { ...item.data, createdAt: timestamp, updatedAt: timestamp }, { merge: true });
    }
  }
  await batch.commit();

  for (const [collection, items] of groups) {
    const snapshots = await db.getAll(...items.map(item => db.collection(collection).doc(item.id)));
    const count = snapshots.filter(snapshot => snapshot.exists).length;
    if (count !== items.length) throw new Error(`Xác minh ${collection} thất bại: ${count}/${items.length}`);
    console.log(`✓ ${collection} verified: ${count}`);
  }
  console.log('✓ Additional seed completed successfully');
}

main().catch(error => {
  console.error(`Additional seed failed: ${error.message || 'Lỗi không xác định'}`);
  process.exitCode = 1;
});
