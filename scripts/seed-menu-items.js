'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

const PROJECT_ID = 'app-review-b49ea';
const credentialPath = path.resolve(__dirname, '..', 'secrets', 'service-account.json');

function loadCredential() {
  if (!fs.existsSync(credentialPath)) throw new Error('Không tìm thấy secrets/service-account.json');
  const credential = JSON.parse(fs.readFileSync(credentialPath, 'utf8'));
  if (credential.project_id !== PROJECT_ID) throw new Error(`Sai Firebase project: ${credential.project_id || '(trống)'}`);
  return credential;
}

const restaurantMenus = [
  ['restaurant_001', [
    ['Bún bò Huế đặc biệt', 'Bún bò với bắp bò, giò heo, chả cua và rau sống.', 55000, 'Món chính'],
    ['Bún bò tái nạm', 'Thịt bò tái mềm, nạm bò và nước dùng cay nhẹ.', 48000, 'Món chính'],
    ['Chả cua Huế', 'Chả cua dai thơm dùng kèm bún bò hoặc gọi riêng.', 25000, 'Món thêm']
  ]],
  ['restaurant_002', [
    ['Phở bò tái', 'Bánh phở mềm, thịt bò tái và nước dùng thơm quế hồi.', 55000, 'Phở'],
    ['Phở bò chín', 'Thịt bò chín mềm, hành lá và nước dùng trong ngọt.', 60000, 'Phở'],
    ['Quẩy nóng', 'Quẩy chiên giòn dùng kèm phở nóng.', 12000, 'Món thêm']
  ]],
  ['restaurant_003', [
    ['Cơm tấm sườn bì chả', 'Sườn nướng, bì, chả trứng và mỡ hành.', 95000, 'Cơm tấm'],
    ['Cơm tấm sườn trứng', 'Sườn nướng nguyên miếng, trứng ốp la và đồ chua.', 85000, 'Cơm tấm'],
    ['Canh khổ qua', 'Canh khổ qua nhồi thịt thanh mát dùng kèm cơm.', 30000, 'Món thêm']
  ]],
  ['restaurant_004', [
    ['Mì Quảng tôm thịt', 'Mì Quảng với tôm, thịt heo, trứng cút và đậu phộng.', 55000, 'Mì Quảng'],
    ['Mì Quảng gà', 'Thịt gà ta thấm vị, bánh tráng và rau sống.', 60000, 'Mì Quảng'],
    ['Ram cuốn cải', 'Ram giòn cuốn cùng cải xanh và nước chấm.', 45000, 'Món ăn kèm']
  ]],
  ['restaurant_005', [
    ['Bánh xèo tôm thịt', 'Bánh xèo vàng giòn với tôm, thịt và giá đỗ.', 90000, 'Bánh xèo'],
    ['Gỏi cuốn tôm thịt', 'Gỏi cuốn tươi với tôm, thịt, bún và rau thơm.', 50000, 'Khai vị'],
    ['Chả giò đặc biệt', 'Chả giò chiên giòn, nhân thịt và khoai môn.', 65000, 'Khai vị']
  ]],
  ['restaurant_006', [
    ['Bún chả truyền thống', 'Thịt nướng và chả viên ăn cùng bún, rau và nước mắm.', 60000, 'Bún chả'],
    ['Bún chả đặc biệt', 'Thêm nem hải sản và phần thịt nướng đầy đặn.', 95000, 'Bún chả'],
    ['Nem hải sản', 'Nem chiên giòn với nhân hải sản béo thơm.', 45000, 'Món thêm']
  ]],
  ['restaurant_007', [
    ['Cao lầu truyền thống', 'Sợi cao lầu, thịt xá xíu, rau Trà Quế và tóp mỡ.', 45000, 'Cao lầu'],
    ['Cao lầu đặc biệt', 'Phần cao lầu nhiều thịt, trứng và rau sống.', 60000, 'Cao lầu'],
    ['Hoành thánh chiên', 'Hoành thánh Hội An chiên giòn sốt cà chua.', 50000, 'Món ăn kèm']
  ]],
  ['restaurant_008', [
    ['Nem nướng Nha Trang', 'Nem nướng, bánh tráng, rau sống và nước chấm đặc biệt.', 80000, 'Nem nướng'],
    ['Bún thịt nướng', 'Bún tươi với thịt nướng, đồ chua và đậu phộng.', 55000, 'Món chính'],
    ['Chả ram tôm đất', 'Chả ram nhỏ giòn rụm với nhân tôm đất.', 60000, 'Món ăn kèm']
  ]],
  ['restaurant_009', [
    ['Bánh căn xíu mại', 'Bánh căn nóng ăn cùng xíu mại và nước chấm hành.', 40000, 'Bánh căn'],
    ['Bánh căn trứng cút', 'Bánh căn nhân trứng cút, xoài xanh và mỡ hành.', 35000, 'Bánh căn'],
    ['Sữa đậu nành nóng', 'Sữa đậu nành thơm nhẹ, phục vụ nóng.', 15000, 'Đồ uống']
  ]],
  ['restaurant_010', [
    ['Hủ tiếu Mỹ Tho đặc biệt', 'Hủ tiếu với tôm, thịt, gan, trứng cút và rau cần.', 65000, 'Hủ tiếu'],
    ['Hủ tiếu khô', 'Hủ tiếu trộn sốt đặc biệt, dùng cùng chén nước súp.', 55000, 'Hủ tiếu'],
    ['Hoành thánh tôm thịt', 'Hoành thánh nhân tôm thịt trong nước dùng thanh ngọt.', 50000, 'Món thêm']
  ]]
];

const imageUrls = [
  'https://images.unsplash.com/photo-1559314809-0d155014e29e?w=1200',
  'https://images.unsplash.com/photo-1569718212165-3a8278d5f624?w=1200',
  'https://images.unsplash.com/photo-1563245372-f21724e3856d?w=1200',
  'https://images.unsplash.com/photo-1603133872878-684f208fb84b?w=1200',
  'https://images.unsplash.com/photo-1555126634-323283e090fa?w=1200',
  'https://images.unsplash.com/photo-1569058242253-92a9c755a0ec?w=1200'
];

const menuItems = [];
let sequence = 1;
for (const [restaurantId, items] of restaurantMenus) {
  for (const [name, description, price, category] of items) {
    menuItems.push({
      id: `menu_${String(sequence).padStart(3, '0')}`,
      data: {
        restaurantId, name, description, price,
        imageUrl: imageUrls[(sequence - 1) % imageUrls.length],
        category, itemType: 'food', available: sequence % 11 !== 0
      }
    });
    sequence += 1;
  }
}

function isHttps(value) {
  try { return new URL(value).protocol === 'https:'; } catch (_) { return false; }
}

function validateLocalData() {
  if (menuItems.length !== 30) throw new Error(`Số menu item không hợp lệ: ${menuItems.length}`);
  for (const item of menuItems) {
    if (typeof item.data.price !== 'number' || item.data.price < 0) throw new Error(`${item.id}.price không hợp lệ`);
    if (typeof item.data.available !== 'boolean') throw new Error(`${item.id}.available không phải Boolean`);
    if (!isHttps(item.data.imageUrl)) throw new Error(`${item.id}.imageUrl không phải HTTPS URL`);
  }
}

async function main() {
  const credential = loadCredential();
  validateLocalData();
  admin.initializeApp({ credential: admin.credential.cert(credential), projectId: PROJECT_ID });
  const db = admin.firestore();

  const restaurantIds = restaurantMenus.map(([id]) => id);
  const restaurantSnapshots = await db.getAll(...restaurantIds.map(id => db.collection('Restaurants').doc(id)));
  const missing = restaurantSnapshots.filter(snapshot => !snapshot.exists).map(snapshot => snapshot.id);
  if (missing.length) throw new Error(`Không ghi dữ liệu vì thiếu Restaurants: ${missing.join(', ')}`);
  console.log(`✓ Đã xác minh restaurantId tồn tại: ${restaurantSnapshots.length}`);

  const timestamp = admin.firestore.FieldValue.serverTimestamp();
  const batch = db.batch();
  for (const item of menuItems) {
    batch.set(db.collection('menuItems').doc(item.id), {
      ...item.data, createdAt: timestamp, updatedAt: timestamp
    }, { merge: true });
  }
  await batch.commit();

  const snapshots = await db.getAll(...menuItems.map(item => db.collection('menuItems').doc(item.id)));
  if (snapshots.some(snapshot => !snapshot.exists)) throw new Error('Thiếu document menuItems sau khi seed');

  const Timestamp = admin.firestore.Timestamp;
  for (const snapshot of snapshots) {
    const data = snapshot.data();
    if (!restaurantIds.includes(data.restaurantId)) throw new Error(`${snapshot.id}.restaurantId không hợp lệ`);
    if (typeof data.price !== 'number' || typeof data.available !== 'boolean' || !isHttps(data.imageUrl)) throw new Error(`${snapshot.id} sai kiểu dữ liệu`);
    if (!(data.createdAt instanceof Timestamp) || !(data.updatedAt instanceof Timestamp)) throw new Error(`${snapshot.id} thiếu Timestamp`);
  }

  const sample = snapshots[0].data();
  console.log(`✓ menuItems verified: ${snapshots.length}`);
  console.log(`✓ Sample ${snapshots[0].id}: ${sample.name} | ${sample.restaurantId} | ${sample.price}đ | available=${sample.available}`);
  console.log('✓ menuItems seed completed successfully');
}

main().catch(error => {
  console.error(`menuItems seed failed: ${error.message || 'Lỗi không xác định'}`);
  process.exitCode = 1;
});
