'use strict';

const fs = require('fs');
const path = require('path');

const EXPECTED_PROJECT_ID = 'app-review-b49ea';
const ROOT = path.resolve(__dirname, '..');
const CREDENTIAL_PATH = path.join(ROOT, 'secrets', 'service-account.json');
const DRY_RUN = process.argv.includes('--dry-run');

function loadCredential() {
  if (!fs.existsSync(CREDENTIAL_PATH)) throw new Error('Không tìm thấy secrets/service-account.json');
  const credential = JSON.parse(fs.readFileSync(CREDENTIAL_PATH, 'utf8'));
  if (credential.project_id !== EXPECTED_PROJECT_ID) throw new Error('Sai Firebase project_id');
  return credential;
}

const restaurantRows = [
  ['fZnPxAJwDssejTZpEWIy', 'Bún Bò Huế Bà Tuyết', '47 Nguyễn Công Trứ, Phường Thuận Hóa, Huế, Thành phố Huế', 'Bún - Phở', 'category_003', 'Bún bò Huế đậm vị ruốc, thơm sả, phục vụ cùng rau sống.', 16.4714318, 107.5970870, 30000, 60000, '06:00 - 11:00', 'https://images.unsplash.com/photo-1576577445504-6af96477db52?w=1200'],
  ['restaurant_001', 'Bún Bò O Thu', '237 Chi Lăng, Phường Phú Xuân, Huế, Thành phố Huế', 'Bún - Phở', 'category_003', 'Quán bún bò địa phương với nước dùng đậm đà và rau sống tươi.', 16.4834614, 107.5903041, 25000, 50000, '06:00 - 10:30', 'https://images.unsplash.com/photo-1582878826629-29b7ad1cdc43?w=1200'],
  ['restaurant_002', 'Quán Hạnh', '11-15 Phó Đức Chính, Phú Hội, Phường Thuận Hóa, Huế, Thành phố Huế', 'Đặc sản miền Trung', 'category_004', 'Thực đơn bánh Huế gồm bánh khoái, bánh bèo, bánh nậm và bánh lọc.', 16.4662679, 107.5951097, 25000, 120000, '10:00 - 21:00', 'https://images.unsplash.com/photo-1569058242253-92a9c755a0ec?w=1200'],
  ['restaurant_003', 'Bánh Canh Cua Rời Hương', '30 Phạm Hồng Thái, Vĩnh Ninh, Phường Thuận Hóa, Huế, Thành phố Huế', 'Món nước', 'category_001', 'Bánh canh cua rời với nước dùng ngọt thanh và chả cua.', 16.4648688, 107.5892759, 20000, 45000, '06:00 - 21:00', 'https://images.unsplash.com/photo-1563245372-f21724e3856d?w=1200'],
  ['restaurant_004', 'Cơm Hến Hoa Đông', '64 Kiệt 7 Ưng Bình, Phường Vỹ Dạ, Huế, Thành phố Huế', 'Cơm', 'category_002', 'Cơm hến, bún hến và hến xúc bánh tráng mang hương vị Vỹ Dạ.', 16.4819845, 107.5932336, 15000, 50000, '07:00 - 21:30', 'https://images.unsplash.com/photo-1603133872878-684f208fb84b?w=1200'],
  ['restaurant_005', 'Quán Chay Liên Hoa', '3 Lê Quý Đôn, Phú Hội, Phường Thuận Hóa, Huế, Thành phố Huế', 'Đồ chay', 'category_006', 'Món chay Huế đa dạng trong không gian thanh tịnh và gần gũi.', 16.4647714, 107.5972688, 10000, 60000, '06:30 - 21:00', 'https://images.unsplash.com/photo-1540420773420-3366772f4999?w=1200'],
  ['restaurant_006', 'Chè Hẻm Huế', '1 Kiệt 29 Hùng Vương, Phường Thuận Hóa, Huế, Thành phố Huế', 'Tráng miệng', 'category_008', 'Các món chè Huế truyền thống, chè bột lọc heo quay và chè đậu.', 16.4549713, 107.6005452, 15000, 30000, '10:00 - 22:00', 'https://images.unsplash.com/photo-1563805042-7684c019e1cb?w=1200'],
  ['restaurant_007', 'Thúy - Bánh Canh Nam Phổ', '16 Phạm Hồng Thái, Vĩnh Ninh, Phường Thuận Hóa, Huế, Thành phố Huế', 'Món nước', 'category_001', 'Bánh canh Nam Phổ sánh đỏ, thơm vị tôm cua và chả.', 16.4638934, 107.5899682, 15000, 40000, '12:00 - 20:00', 'https://images.unsplash.com/photo-1555126634-323283e090fa?w=1200'],
  ['restaurant_008', 'Cơm Âm Phủ', '51 Nguyễn Thái Học, Phú Hội, Phường Thuận Hóa, Huế, Thành phố Huế', 'Cơm', 'category_002', 'Đĩa cơm Huế nhiều màu sắc với thịt nướng, trứng, tôm và rau.', 16.4682695, 107.5966947, 35000, 90000, '10:00 - 22:00', 'https://images.unsplash.com/photo-1512058564366-18510be2db19?w=1200'],
  ['restaurant_009', 'Bánh Bèo Nậm Lọc Bà Đỏ', '8 Nguyễn Bỉnh Khiêm, Phường Phú Xuân, Huế, Thành phố Huế', 'Đặc sản miền Trung', 'category_004', 'Quán bánh Huế lâu năm với bánh bèo, bánh nậm và bánh lọc.', 16.4824518, 107.5882714, 20000, 100000, '08:00 - 21:00', 'https://images.unsplash.com/photo-1529042410759-befb1204b468?w=1200'],
  ['restaurant_010', 'Bánh Ướt Huyền Anh', '50 Kim Long, Phường Kim Long, Huế, Thành phố Huế', 'Đặc sản miền Trung', 'category_004', 'Bánh ướt và bún thịt nướng Kim Long với nước lèo đậu phộng.', 16.4588957, 107.5629590, 25000, 75000, '08:00 - 21:00', 'https://images.unsplash.com/photo-1559314809-0d155014e29e?w=1200']
];

// Gallery nằm trong Firestore; Android chỉ đọc URL động. restaurant_001 có 3 ảnh
// để kiểm thử swipe/indicator, các quán khác fallback bằng ảnh cover hiện có.
const galleryImageUrls = {
  restaurant_001: [restaurantRows[1][11], restaurantRows[3][11], restaurantRows[7][11]]
};

const restaurants = restaurantRows.map(r => ({ id: r[0], data: {
  name: r[1], address: r[2], category: r[3], categoryId: r[4], description: r[5],
  placeType: 'food',
  latitude: r[6], longitude: r[7], lat: r[6], lng: r[7],
  minPrice: r[8], maxPrice: r[9],
  priceRange: `${r[8].toLocaleString('vi-VN')}đ - ${r[9].toLocaleString('vi-VN')}đ`,
  openTime: r[10], imageUrl: r[11], imageUrls: galleryImageUrls[r[0]] || [r[11]],
  searchKeywords: `${r[1]} ${r[2]} ${r[3]} ẩm thực Huế`, status: 'active'
} }));

const users = [
  ['Nguyễn Minh Anh', 'minhanh@example.com', 'admin'], ['Trần Hoàng Nam', 'hoangnam@example.com', 'user'],
  ['Lê Thảo Vy', 'thaovy@example.com', 'user'], ['Phạm Quốc Bảo', 'quocbao@example.com', 'user'],
  ['Võ Ngọc Hà', 'ngocha@example.com', 'user']
].map((u, i) => ({ id: `user_${String(i + 1).padStart(3, '0')}`, data: {
  displayName: u[0], email: u[1], role: u[2],
  avatarUrl: `https://i.pravatar.cc/300?img=${i + 11}`
} }));

const reviewTexts = [
  'Món ăn giữ được vị Huế, nêm nếm vừa miệng và phục vụ nhanh.',
  'Không gian sạch sẽ, món được mang ra nóng và phần ăn vừa đủ.',
  'Hương vị đậm đà, nguyên liệu tươi và mức giá hợp lý.',
  'Quán khá đông nhưng nhân viên thân thiện và sắp xếp bàn nhanh.',
  'Mình thích cách nêm nếm truyền thống, lần sau sẽ quay lại.',
  'Địa chỉ dễ tìm, món ăn trình bày gọn gàng và ngon miệng.',
  'Nước dùng thơm, không quá ngọt và rau ăn kèm rất tươi.',
  'Phần ăn phù hợp với giá, phục vụ chu đáo và sạch sẽ.',
  'Món đặc trưng Huế làm khá tròn vị, phù hợp đi cùng gia đình.',
  'Trải nghiệm tốt, món lên nhanh và nhân viên nhiệt tình.'
];

const reviews = Array.from({ length: 20 }, (_, i) => {
  const rating = 3.8 + (i % 7) * 0.2;
  return { id: `review_${String(i + 1).padStart(3, '0')}`, data: {
    restaurantId: `restaurant_${String((i % 10) + 1).padStart(3, '0')}`,
    userId: `user_${String((i % 5) + 1).padStart(3, '0')}`, content: reviewTexts[i % 10], rating,
    foodRating: Math.min(5, rating + 0.2), spaceRating: Math.max(1, rating - 0.2),
    serviceRating: rating, priceRating: Math.max(1, rating - 0.1), imageUrls: [],
    likeCount: (i * 3) % 17, status: i === 18 ? 'pending' : i === 19 ? 'rejected' : 'approved'
  } };
});

const favorites = Array.from({ length: 10 }, (_, i) => ({
  id: `favorite_${String(i + 1).padStart(3, '0')}`,
  data: { userId: `user_${String((i % 5) + 1).padStart(3, '0')}`, restaurantId: `restaurant_${String((i % 10) + 1).padStart(3, '0')}` }
}));

const menuRows = [
  ['restaurant_001','Bún bò đặc biệt','Bún bò đầy đủ thịt, giò và chả cua',50000,'Món chính'],['restaurant_001','Bún bò tái','Bún bò với thịt bò tái mềm',40000,'Món chính'],['restaurant_001','Bún vịt','Bún vịt kiểu Huế',45000,'Món chính'],
  ['restaurant_002','Bánh khoái','Bánh khoái tôm thịt giòn nóng',50000,'Bánh Huế'],['restaurant_002','Nem lụi','Nem lụi nướng ăn cùng rau sống',60000,'Món nướng'],['restaurant_002','Bánh bèo','Khay bánh bèo tôm chấy',45000,'Bánh Huế'],
  ['restaurant_003','Bánh canh cua rời','Bánh canh với thịt cua và chả cua',40000,'Món nước'],['restaurant_003','Bánh canh chả cua','Bánh canh dùng cùng chả cua Huế',30000,'Món nước'],['restaurant_003','Sữa đậu xanh','Sữa đậu xanh xay',15000,'Đồ uống'],
  ['restaurant_004','Cơm hến','Cơm nguội trộn hến và rau thơm',20000,'Món chính'],['restaurant_004','Bún hến','Bún hến kiểu Vỹ Dạ',20000,'Món chính'],['restaurant_004','Hến xúc bánh tráng','Hến xào ăn cùng bánh tráng',40000,'Món ăn kèm'],
  ['restaurant_005','Cơm chay thập cẩm','Cơm chay cùng rau củ và đậu hũ',35000,'Món chính'],['restaurant_005','Bún Huế chay','Bún nước dùng rau củ',30000,'Món nước'],['restaurant_005','Bánh khoái chay','Bánh khoái nhân nấm và rau củ',40000,'Bánh Huế'],
  ['restaurant_006','Chè bột lọc heo quay','Chè ngọt thanh với bột lọc nhân heo quay',25000,'Chè Huế'],['restaurant_006','Chè hạt sen','Chè hạt sen Huế',20000,'Chè Huế'],['restaurant_006','Chè đậu ngự','Chè đậu ngự truyền thống',20000,'Chè Huế'],
  ['restaurant_007','Bánh canh Nam Phổ','Bánh canh sánh với tôm và chả',25000,'Món nước'],['restaurant_007','Bánh bèo','Bánh bèo tôm chấy',20000,'Bánh Huế'],['restaurant_007','Bánh ram ít','Bánh ram giòn và bánh ít dẻo',25000,'Bánh Huế'],
  ['restaurant_008','Cơm Âm Phủ','Cơm với thịt nướng, trứng, tôm và rau',55000,'Món chính'],['restaurant_008','Cơm Huế thập cẩm','Cơm cùng nhiều món Huế',70000,'Món chính'],['restaurant_008','Nem lụi','Nem lụi nướng ăn cùng rau',60000,'Món nướng'],
  ['restaurant_009','Bánh bèo chén','Bánh bèo tôm chấy và tóp mỡ',40000,'Bánh Huế'],['restaurant_009','Bánh nậm','Bánh nậm nhân tôm thịt',40000,'Bánh Huế'],['restaurant_009','Bánh lọc','Bánh lọc nhân tôm thịt',40000,'Bánh Huế'],
  ['restaurant_010','Bánh ướt thịt nướng','Bánh ướt cuốn thịt nướng Kim Long',50000,'Món chính'],['restaurant_010','Bún thịt nướng','Bún thịt nướng với nước lèo đậu phộng',45000,'Món chính'],['restaurant_010','Nem lụi','Nem lụi ăn cùng bánh tráng và rau',55000,'Món nướng'],
  ['fZnPxAJwDssejTZpEWIy','Bún bò đặc biệt','Bún bò đầy đủ giò, chả và thịt bò',55000,'Món chính'],['fZnPxAJwDssejTZpEWIy','Bún bò giò','Bún bò với giò heo',45000,'Món chính'],['fZnPxAJwDssejTZpEWIy','Chả cua Huế','Chả cua dùng thêm',20000,'Món ăn kèm']
];
const menuItems = menuRows.map((m,i)=>({id:`menu_${String(i+1).padStart(3,'0')}`,data:{restaurantId:m[0],name:m[1],description:m[2],price:m[3],imageUrl:restaurants.find(r=>r.id===m[0]).data.imageUrl,category:m[4],itemType:'food',available:true}}));

// Draft để người quản trị điền URL thật sau. ID ổn định theo Restaurant hiện có.
// Draft chỉ được tạo khi document chưa tồn tại; seed lại không ghi đè dữ liệu thủ công.
const restaurantVideos = restaurants.map(restaurant => ({
  id: `video_${restaurant.id}_01`,
  data: {
    restaurantId: restaurant.id,
    title: '',
    thumbnailUrl: '',
    videoUrl: '',
    source: '',
    creatorName: '',
    active: false
  }
}));

const groups = [['Restaurants', restaurants], ['users', users], ['reviews', reviews], ['favorites', favorites], ['menuItems', menuItems], ['restaurantVideos', restaurantVideos]];

function validateData() {
  const restaurantIds = new Set(restaurants.map(x => x.id));
  const userIds = new Set(users.map(x => x.id));
  if (restaurantIds.size !== restaurants.length) throw new Error('Restaurant ID bị trùng');
  for (const r of restaurants) {
    const d=r.data;
    if (!d.address.includes('Huế') || !Number.isFinite(d.latitude) || !Number.isFinite(d.longitude)) throw new Error(`Location không hợp lệ: ${r.id}`);
    if (d.latitude < -90 || d.latitude > 90 || d.longitude < -180 || d.longitude > 180 || (d.latitude===0 && d.longitude===0)) throw new Error(`Tọa độ ngoài phạm vi: ${r.id}`);
    if (typeof d.minPrice!=='number' || typeof d.maxPrice!=='number' || d.minPrice>d.maxPrice) throw new Error(`Giá không hợp lệ: ${r.id}`);
    if (!d.imageUrl.startsWith('https://')) throw new Error(`Ảnh không hợp lệ: ${r.id}`);
    if (!Array.isArray(d.imageUrls) || d.imageUrls.length === 0 || d.imageUrls.some(url => !url.startsWith('https://'))) throw new Error(`Gallery không hợp lệ: ${r.id}`);
  }
  const coordinates = new Set(restaurants.map(r=>`${r.data.latitude},${r.data.longitude}`));
  if (coordinates.size !== restaurants.length) throw new Error('Có restaurant dùng trùng tọa độ');
  for (const x of reviews) if (!restaurantIds.has(x.data.restaurantId)||!userIds.has(x.data.userId)) throw new Error(`Review orphan: ${x.id}`);
  for (const x of favorites) if (!restaurantIds.has(x.data.restaurantId)||!userIds.has(x.data.userId)) throw new Error(`Favorite orphan: ${x.id}`);
  for (const x of menuItems) if (!restaurantIds.has(x.data.restaurantId)||typeof x.data.price!=='number'||typeof x.data.available!=='boolean'||!x.data.imageUrl.startsWith('https://')) throw new Error(`Menu không hợp lệ: ${x.id}`);
  for (const x of restaurantVideos) {
    const d=x.data;
    if (!restaurantIds.has(d.restaurantId)||typeof d.active!=='boolean'||typeof d.videoUrl!=='string'||typeof d.thumbnailUrl!=='string'||typeof d.source!=='string'||typeof d.creatorName!=='string'||typeof d.title!=='string') throw new Error(`Restaurant video sai schema: ${x.id}`);
    if (d.active && !/^https?:\/\/\S+$/i.test(d.videoUrl)) throw new Error(`Video active phải có videoUrl HTTP/HTTPS: ${x.id}`);
    if (d.thumbnailUrl && !/^https?:\/\/\S+$/i.test(d.thumbnailUrl)) throw new Error(`thumbnailUrl không hợp lệ: ${x.id}`);
  }
}

function printPlan() {
  console.log(`✓ Firebase project: ${EXPECTED_PROJECT_ID}`);
  console.log(`✓ Mode: ${DRY_RUN ? 'DRY RUN (không ghi Firestore)' : 'SEED THẬT'}`);
  for (const [name, items] of groups) console.log(`✓ ${name}: ${items.length}`);
  console.log(`✓ Restaurants tại Huế: ${restaurants.filter(r=>r.data.address.includes('Huế')).length}/${restaurants.length}`);
  console.log(`✓ Tọa độ riêng hợp lệ: ${new Set(restaurants.map(r=>r.data.latitude+','+r.data.longitude)).size}/${restaurants.length}`);
  console.log(`✓ restaurantVideos drafts: ${restaurantVideos.length} (active=false)`);
}

async function initialize(credential) {
  const admin=require('firebase-admin');
  if (!admin.apps.length) admin.initializeApp({credential:admin.credential.cert(credential),projectId:EXPECTED_PROJECT_ID});
  return {admin,db:admin.firestore()};
}

async function auditExistingReferences(db) {
  const restaurantIds=new Set(restaurants.map(x=>x.id));
  const reviewIds=new Set(reviews.map(x=>x.id));
  for (const collection of ['reviews','favorites','menuItems','restaurantVideos']) {
    const snapshot=await db.collection(collection).get();
    const orphan=snapshot.docs.filter(d=>d.data().restaurantId && !restaurantIds.has(d.data().restaurantId));
    if (orphan.length) throw new Error(`${collection} có ${orphan.length} restaurantId orphan`);
    console.log(`✓ Existing ${collection}: ${snapshot.size}, orphan restaurantId: 0`);
  }
  for (const collection of ['reviewLikes','reports']) {
    const snapshot=await db.collection(collection).get();
    const orphan=snapshot.docs.filter(d=>d.data().reviewId && !reviewIds.has(d.data().reviewId));
    if (orphan.length) throw new Error(`${collection} có ${orphan.length} reviewId orphan`);
    console.log(`✓ Existing ${collection}: ${snapshot.size}, orphan reviewId: 0`);
  }
}

async function recalculateRestaurantAggregates(admin, db) {
  const approved = await db.collection('reviews').where('status', '==', 'approved').get();
  const values = new Map(restaurants.map(restaurant => [restaurant.id, {sum: 0, count: 0}]));
  for (const review of approved.docs) {
    const data = review.data();
    if (!values.has(data.restaurantId)) throw new Error(`Approved review orphan: ${review.id}`);
    if (typeof data.rating !== 'number' || !Number.isFinite(data.rating) || data.rating < 1 || data.rating > 5) throw new Error(`Approved review rating không hợp lệ: ${review.id}`);
    const value = values.get(data.restaurantId); value.sum += data.rating; value.count++;
  }
  const batch = db.batch();
  const timestamp = admin.firestore.FieldValue.serverTimestamp();
  for (const [restaurantId, value] of values) batch.set(db.collection('Restaurants').doc(restaurantId), {
    rating: value.count === 0 ? 0 : value.sum / value.count,
    reviewCount: value.count,
    avgRating: admin.firestore.FieldValue.delete(),
    totalReviews: admin.firestore.FieldValue.delete(),
    ratingUpdatedAt: timestamp
  }, {merge: true});
  await batch.commit();
  console.log(`✓ Restaurant aggregates recalculated from ${approved.size} approved reviews`);
}

async function seed(admin,db) {
  const timestamp=admin.firestore.FieldValue.serverTimestamp();
  const batch=db.batch();
  for(const [collection,items] of groups) {
    if(collection==='restaurantVideos') continue;
    for(const item of items) batch.set(db.collection(collection).doc(item.id),{...item.data,createdAt:timestamp,updatedAt:timestamp},{merge:true});
  }
  await batch.commit();

  let videoDraftsCreated=0;
  let videoDraftsPreserved=0;
  let legacyDraftsNormalized=0;
  for(const item of restaurantVideos){
    const ref=db.collection('restaurantVideos').doc(item.id);
    const result=await db.runTransaction(async transaction=>{
      const snapshot=await transaction.get(ref);
      if(snapshot.exists){
        const existing=snapshot.data();
        const untouchedLegacyDraft=existing.active===false
          && existing.title==='Video review'
          && existing.videoUrl==='' && existing.thumbnailUrl===''
          && existing.creatorName==='' && existing.source==='';
        if(untouchedLegacyDraft){
          transaction.update(ref,{title:''});
          return 'normalized';
        }
        return 'preserved';
      }
      transaction.create(ref,{...item.data,createdAt:timestamp,updatedAt:timestamp});
      return 'created';
    });
    if(result==='created') videoDraftsCreated++;
    else if(result==='normalized') legacyDraftsNormalized++;
    else videoDraftsPreserved++;
  }
  console.log(`✓ restaurantVideos drafts created: ${videoDraftsCreated}`);
  console.log(`✓ restaurantVideos untouched legacy drafts normalized: ${legacyDraftsNormalized}`);
  console.log(`✓ restaurantVideos existing preserved: ${videoDraftsPreserved}`);
  await recalculateRestaurantAggregates(admin, db);
  for(const [collection,items] of groups){
    if(items.length===0){console.log(`✓ ${collection} verified: 0`);continue;}
    const snapshots=await db.getAll(...items.map(i=>db.collection(collection).doc(i.id)));
    const found=snapshots.filter(s=>s.exists).length;
    if(found!==items.length)throw new Error(`${collection}: ${found}/${items.length}`);
    console.log(`✓ ${collection} verified: ${found}`);
  }
  const restaurantSnapshots=await db.getAll(...restaurants.map(r=>db.collection('Restaurants').doc(r.id)));
  for(const s of restaurantSnapshots){const d=s.data();if(typeof d.latitude!=='number'||typeof d.longitude!=='number'||!d.address.includes('Huế'))throw new Error(`Post-seed Restaurant sai schema: ${s.id}`);}
}

async function main(){
  const credential=loadCredential(); validateData(); printPlan();
  const {admin,db}=await initialize(credential); await auditExistingReferences(db);
  if(DRY_RUN){console.log('✓ Dry-run completed successfully; Firestore không bị thay đổi');return;}
  await seed(admin,db); await auditExistingReferences(db); console.log('✓ Seed completed successfully');
}
main().catch(error=>{console.error(`Seed failed: ${error.message}`);process.exitCode=1;});
