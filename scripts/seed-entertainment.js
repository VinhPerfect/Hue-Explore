'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

const PROJECT_ID = 'app-review-b49ea';
const DRY_RUN = process.argv.includes('--dry-run');
const credentialPath = path.resolve(__dirname, '..', 'secrets', 'service-account.json');

const categories = [
  ['category_ent_cinema', 'Rạp chiếu phim', 'cinema', 101, 'cinema'],
  ['category_ent_amusement', 'Khu vui chơi', 'amusement', 102, 'amusement'],
  ['category_ent_sightseeing', 'Tham quan – Check-in', 'sightseeing', 103, 'sightseeing'],
  ['category_ent_park', 'Công viên', 'park', 104, 'park'],
  ['category_ent_karaoke', 'Karaoke', 'karaoke', 105, 'karaoke'],
  ['category_ent_sport', 'Thể thao – Giải trí', 'sport-entertainment', 106, 'sport'],
  ['category_ent_culture', 'Văn hóa – Nghệ thuật', 'culture-art', 107, 'culture']
].map(([id, name, slug, order, iconFallback]) => ({ id, data: {
  name, slug, order, iconUrl: '', iconFallback, active: true
} }));

function fallbackForCategory(categoryId) {
  const category = categories.find(value => value.id === categoryId);
  return category ? category.data.iconFallback : 'amusement';
}

function place(id, name, categoryId, category, address, description, keywords, coordinates) {
  const data = {
    name, categoryId, category, address, description,
    searchKeywords: keywords.join(' '), imageUrl: '', imageUrls: [],
    imageFallback: fallbackForCategory(categoryId), openTime: '',
    minPrice: null, maxPrice: null, priceRange: 'Liên hệ', rating: 0,
    reviewCount: 0, status: 'active'
  };
  if (coordinates) {
    data.latitude = coordinates[0]; data.longitude = coordinates[1];
    data.lat = coordinates[0]; data.lng = coordinates[1];
  }
  return { id, data };
}

// Coordinates are included only where the named POI/building was verified in OpenStreetMap.
// The two uncertain street-only matches are intentionally left without coordinates.
const places = [
  place('ent_cinestar_hue', 'Cinestar Huế', 'category_ent_cinema', 'Rạp chiếu phim',
    '25 Hai Bà Trưng, Thuận Hóa, Huế, Việt Nam',
    'Rạp chiếu phim và tổ hợp giải trí tại trung tâm thành phố Huế.',
    ['cinestar','cinestar hue','rạp phim','rạp chiếu phim','phim','bowling','giải trí','hai bà trưng','huế'],
    [16.4607835, 107.5897656]),
  place('ent_kinh_thanh_hue', 'Kinh thành Huế', 'category_ent_sightseeing', 'Tham quan – Check-in',
    'Phú Xuân, Huế, Việt Nam',
    'Địa điểm tham quan di sản nổi tiếng của Huế, phù hợp tham quan, tìm hiểu văn hóa và chụp ảnh.',
    ['kinh thành','kinh thanh hue','đại nội','dai noi','hoàng thành','di tích','tham quan','check in','huế'],
    [16.4767988, 107.5722125]),
  place('ent_ho_thuy_tien', 'Hồ Thủy Tiên', 'category_ent_sightseeing', 'Tham quan – Check-in',
    'Thủy Xuân, Huế, Việt Nam',
    'Địa điểm được nhiều người biết đến với không gian đặc trưng, phù hợp tham quan và check-in.',
    ['hồ thủy tiên','ho thuy tien','check in','tham quan','thủy xuân','huế'],
    [16.4098334, 107.5767096]),
  place('ent_nha_hat_song_huong', 'Nhà hát Sông Hương', 'category_ent_culture', 'Văn hóa – Nghệ thuật',
    '1 Lê Lợi, Thuận Hóa, Huế, Việt Nam',
    'Không gian biểu diễn văn hóa và nghệ thuật tại trung tâm Huế.',
    ['nhà hát sông hương','nha hat song huong','nhà hát','nghệ thuật','văn hóa','lê lợi','huế'],
    [16.4590328, 107.5773034]),
  place('ent_tiniworld_aeon_hue', 'tiNiWorld AEON Mall Huế', 'category_ent_amusement', 'Khu vui chơi',
    'AEON Mall Huế, 08 Võ Nguyên Giáp, An Cựu, Huế, Việt Nam',
    'Trung tâm vui chơi dành cho trẻ em tại AEON Mall Huế.',
    ['tiniworld','aeon mall hue','khu vui chơi','trẻ em','giải trí','võ nguyên giáp','an cựu','huế'],
    [16.4545160, 107.6147341]),
  place('ent_hue_pickleball_arena', 'Huế Pickleball Arena', 'category_ent_sport', 'Thể thao – Giải trí',
    'Lưu Nhân Chú, Thanh Thủy, Huế, Việt Nam',
    'Địa điểm phục vụ hoạt động thể thao và giải trí pickleball tại Huế.',
    ['pickleball','hue pickleball arena','thể thao','giải trí','sân pickleball','huế']),
  place('ent_karaoke_vertu', 'Karaoke VERTU', 'category_ent_karaoke', 'Karaoke',
    '33 Xuân Thủy, Vỹ Dạ, Huế, Việt Nam',
    'Địa điểm karaoke phục vụ nhu cầu giải trí tại Huế.',
    ['karaoke vertu','karaoke','giải trí','xuân thủy','vỹ dạ','huế']),
  place('ent_starlight_hue', 'Trung tâm giải trí Starlight Huế', 'category_ent_amusement', 'Khu vui chơi',
    '6 Trần Hưng Đạo, Huế, Việt Nam',
    'Trung tâm giải trí tổng hợp với các hoạt động như phim, trò chơi và bowling.',
    ['starlight','starlight hue','giải trí','bowling','game','rạp phim','trần hưng đạo','huế'],
    [16.4709340, 107.5877999])
];

// Direct HTTPS images verified from the venue/official tourism pages or a clearly
// identified venue listing. Missing venues intentionally keep local fallbacks.
const verifiedImages = {
  ent_cinestar_hue: [
    'https://api-website.cinestar.com.vn/media/wysiwyg/cinestar-hue.jpg'
  ],
  ent_kinh_thanh_hue: [
    'https://visithue.vn/Medias/Nam2023/Thang11/13-cua-ra-vao-kinh-thanh-hue.jpg',
    'https://visithue.vn/contents/8dc2ccf4-9e1f-41c2-a7b6-0460632240e8.jpg',
    'https://visithue.vn/contents/58f6625f-69d4-41f2-ae84-b444209cb447.jpg'
  ],
  ent_ho_thuy_tien: [
    'https://statics.vinpearl.com/thuy-tien-lake-2_1678421841.jpg'
  ],
  ent_nha_hat_song_huong: [
    'https://mia.vn/media/uploads/blog-du-lich/nha-hat-song-huong-thuong-thuc-nghe-thuat-giua-khong-gian-kien-truc-hue-tram-ty-1638505263.jpg',
    'https://mia.vn/media/uploads/blog-du-lich/nha-hat-song-huong-thuong-thuc-nghe-thuat-giua-khong-gian-kien-truc-hue-tram-ty-01-1638505423.jpeg',
    'https://mia.vn/media/uploads/blog-du-lich/nha-hat-song-huong-thuong-thuc-nghe-thuat-giua-khong-gian-kien-truc-hue-tram-ty-05-1638505424.jpeg'
  ],
  ent_tiniworld_aeon_hue: [
    'https://aeonmall-review-rikkei.cdn.vccloud.vn/public/wp/21/editors/cSW7FYEluPvStEvpOhlZN6y5271fsb7W4p68Glq9.jpg',
    'https://aeonmall-review-rikkei.cdn.vccloud.vn/website/21/tinymce/November2024/vuong-quoc-keo-tho-mong-tai-tiniworld.jpg',
    'https://tiniworld.com/media/wysiwyg/khu_vui_choi_tiniworld_aeon_hue_-_nha_banh_1_2.jpg'
  ],
  ent_hue_pickleball_arena: [
    'https://pickleballplus.vn/uploads/sancon/1751354778_arena%20ava.jpg'
  ],
  ent_karaoke_vertu: [
    'https://res.cloudinary.com/hikccxx3/image/upload/v1787833640/f6oogu0dwb4bra3oz7uf.jpg',
    'https://res.cloudinary.com/hikccxx3/image/upload/v1787833642/pwci8yk3if1imaraibuj.jpg',
    'https://res.cloudinary.com/hikccxx3/image/upload/v1787833643/qkgepi0vtdaz7vvntxi9.jpg'
  ],
  ent_starlight_hue: [
    'https://res.cloudinary.com/hikccxx3/image/upload/v1787833647/qlcxiklpzfarenidvpfh.jpg',
    'https://res.cloudinary.com/hikccxx3/image/upload/v1787833649/zk6rjbormcpwqzvrdzr5.jpg',
    'https://res.cloudinary.com/hikccxx3/image/upload/v1787833652/aafwlef8aleruwipccgy.jpg'
  ]
};

for (const value of places) {
  const urls = verifiedImages[value.id] || [];
  if (urls.length) {
    value.data.imageUrl = urls[0];
    value.data.imageUrls = urls;
  }
}

const items = [
  ['ent_item_cinestar_2d','ent_cinestar_hue','Xem phim 2D','Vé xem phim 2D','ticket','Vé'],
  ['ent_item_cinestar_bowling','ent_cinestar_hue','Bowling','Hoạt động bowling tại tổ hợp giải trí','activity','Hoạt động'],
  ['ent_item_starlight_games','ent_starlight_hue','Khu trò chơi điện tử','Khu trò chơi điện tử','activity','Hoạt động'],
  ['ent_item_starlight_bowling','ent_starlight_hue','Bowling','Hoạt động bowling','activity','Hoạt động'],
  ['ent_item_tiniworld_play','ent_tiniworld_aeon_hue','Khu vui chơi trẻ em','Không gian vui chơi dành cho trẻ em','activity','Hoạt động'],
  ['ent_item_pickleball_rent','ent_hue_pickleball_arena','Thuê sân Pickleball','Thuê sân phục vụ hoạt động Pickleball','activity','Hoạt động'],
  ['ent_item_citadel_visit','ent_kinh_thanh_hue','Tham quan di tích','Tham quan khu di tích Kinh thành Huế','activity','Tham quan'],
  ['ent_item_theatre_show','ent_nha_hat_song_huong','Xem chương trình biểu diễn','Xem chương trình văn hóa và nghệ thuật','activity','Biểu diễn']
  ,['ent_item_karaoke_sing','ent_karaoke_vertu','Hát Karaoke','Trải nghiệm hát karaoke tại Karaoke VERTU','service','Dịch vụ']
  ,['ent_item_lake_checkin','ent_ho_thuy_tien','Tham quan – Check-in','Tham quan và check-in tại Hồ Thủy Tiên','activity','Tham quan']
].map(([id, entertainmentId, name, description, serviceType, category]) => ({ id, data: {
  entertainmentId, name, description, serviceType, category, price: null,
  imageUrl: '', imageFallback: serviceType === 'ticket' ? 'cinema' : 'sport', available: true
} }));

const serviceImageIndexes = {
  ent_item_starlight_games: 2,
  ent_item_starlight_bowling: 0
};
for (const value of items) {
  const placeValue = places.find(placeValue => placeValue.id === value.data.entertainmentId);
  const index = serviceImageIndexes[value.id] || 0;
  if (placeValue && placeValue.data.imageUrls[index]) {
    value.data.imageUrl = placeValue.data.imageUrls[index];
  } else if (placeValue && placeValue.data.imageUrl) {
    value.data.imageUrl = placeValue.data.imageUrl;
  }
}

const videos = places.map(value => ({
  id: `ent_video_${value.id}_01`,
  data: { entertainmentId: value.id, title: '', thumbnailUrl: '', videoUrl: '',
    source: '', creatorName: '', active: false }
}));

function loadCredential() {
  if (!fs.existsSync(credentialPath)) throw new Error('Không tìm thấy secrets/service-account.json');
  const value = JSON.parse(fs.readFileSync(credentialPath, 'utf8'));
  if (value.project_id !== PROJECT_ID) throw new Error(`Sai Firebase project: ${value.project_id || '(trống)'}`);
  return value;
}

function validate() {
  if (categories.length !== 7 || places.length !== 8 || items.length < 8) throw new Error('Số lượng seed không hợp lệ');
  const categoryIds = new Set(categories.map(value => value.id));
  const placeIds = new Set(places.map(value => value.id));
  for (const value of places) {
    if (!categoryIds.has(value.data.categoryId) || value.data.rating !== 0 || value.data.reviewCount !== 0) throw new Error(`${value.id} sai schema`);
    if (value.data.priceRange !== 'Liên hệ') throw new Error(`${value.id} chứa giá chưa xác minh`);
    if (value.data.imageUrl && !/^https:\/\//i.test(value.data.imageUrl)) throw new Error(`${value.id} có imageUrl không hợp lệ`);
    if (!Array.isArray(value.data.imageUrls)
        || value.data.imageUrls.some(url => !/^https:\/\//i.test(url))) {
      throw new Error(`${value.id} có imageUrls không hợp lệ`);
    }
  }
  for (const value of items) {
    if (!placeIds.has(value.data.entertainmentId) || value.data.price !== null
        || !/^https:\/\//i.test(value.data.imageUrl)) {
      throw new Error(`${value.id} sai tham chiếu/giá/ảnh`);
    }
  }
  for (const value of videos) if (!placeIds.has(value.data.entertainmentId) || value.data.active !== false) throw new Error(`${value.id} sai video draft`);
}

async function createOrFillMissing(db, collection, values, timestamp) {
  let created = 0, enriched = 0, preserved = 0;
  for (const value of values) {
    const ref = db.collection(collection).doc(value.id);
    const result = await db.runTransaction(async transaction => {
      const snapshot = await transaction.get(ref);
      if (snapshot.exists) {
        const existing = snapshot.data();
        const missing = {};
        for (const [key, fieldValue] of Object.entries(value.data)) {
          if (typeof existing[key] === 'undefined') missing[key] = fieldValue;
        }
        if (typeof existing.createdAt === 'undefined') missing.createdAt = timestamp;
        if (Object.keys(missing).length === 0) return 'preserved';
        missing.updatedAt = timestamp;
        transaction.update(ref, missing);
        return 'enriched';
      }
      transaction.create(ref, { ...value.data, createdAt: timestamp, updatedAt: timestamp });
      return 'created';
    });
    if (result === 'created') created++;
    else if (result === 'enriched') enriched++;
    else preserved++;
  }
  console.log(`✓ ${collection}: created=${created}, enriched=${enriched}, preserved=${preserved}`);
}

async function deactivateInvalidVideoDrafts(db, timestamp) {
  const snapshot = await db.collection('restaurantVideos').where('active', '==', true).get();
  let normalized = 0;
  for (const document of snapshot.docs) {
    const videoUrl = document.get('videoUrl');
    if (typeof videoUrl !== 'string' || videoUrl.trim() === '') {
      await document.ref.update({ active: false, updatedAt: timestamp });
      normalized++;
    }
  }
  console.log(`✓ restaurantVideos invalid active drafts normalized=${normalized}`);
}

async function main() {
  validate();
  console.log(`✓ Firebase project: ${PROJECT_ID}`);
  console.log(`✓ Plan: categories=${categories.length}, places=${places.length}, services=${items.length}, videos=${videos.length}`);
  if (DRY_RUN) { console.log('✓ DRY RUN hoàn tất; không ghi Firestore'); return; }
  const credential = loadCredential();
  admin.initializeApp({ credential: admin.credential.cert(credential), projectId: PROJECT_ID });
  const db = admin.firestore();
  const timestamp = admin.firestore.FieldValue.serverTimestamp();
  await createOrFillMissing(db, 'entertainmentCategories', categories, timestamp);
  await createOrFillMissing(db, 'entertainments', places, timestamp);
  await createOrFillMissing(db, 'entertainmentServices', items, timestamp);
  await createOrFillMissing(db, 'entertainmentVideos', videos, timestamp);
  await deactivateInvalidVideoDrafts(db, timestamp);
  const snapshots = await db.getAll(...places.map(value => db.collection('entertainments').doc(value.id)));
  if (snapshots.some(snapshot => !snapshot.exists)) throw new Error('Xác minh entertainments thất bại');
  console.log(`✓ Entertainment places verified: ${snapshots.length}`);
  await admin.app().delete();
}

main().catch(error => { console.error(`Entertainment seed failed: ${error.message || error}`); process.exitCode = 1; });
