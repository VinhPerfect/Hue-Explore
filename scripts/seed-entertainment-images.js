'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

const PROJECT_ID = 'app-review-b49ea';
const DRY_RUN = process.argv.includes('--dry-run');
const root = path.resolve(__dirname, '..');

const placeSources = {
  ent_karaoke_vertu: [
    'https://product.hstatic.net/1000268128/product/443716655_936628631807834_4084621595080499010_n_f0d4b1269e3a45ed8e660514736dc40a_master.jpg',
    'https://product.hstatic.net/1000268128/product/436368270_936628481807849_3088786609018275188_n_a6b6af274ad34ac781d3f6936f96c271_master.jpg',
    'https://product.hstatic.net/1000268128/product/436236958_936628578474506_970784785396586258_n_9f26bc10d8e242da823e6369d923acc8_master.jpg'
  ],
  ent_starlight_hue: [
    'https://file.huengaynay.vn/data2/image/news/2017/20170617/origin/1497671138.JPG',
    'https://file.huengaynay.vn/data2/image/fckeditor/upload/2017/20170617/images/IMG_1506.JPG',
    'https://khamphahue.com.vn/Portals/0/Medias/Nam2017/T9/Starlight-Hue-1.jpg'
  ]
};

const categorySources = {
  category_ent_cinema: 'https://commons.wikimedia.org/wiki/Special:Redirect/file/Movie%20theater%20seats%20(Unsplash).jpg?width=1280',
  category_ent_amusement: 'https://commons.wikimedia.org/wiki/Special:Redirect/file/Pop%20music%20arcade%20machines.JPG?width=1280',
  category_ent_sightseeing: 'https://www.quanlynhanuoc.vn/wp-content/uploads/2021/11/thua-thien-hue-1024x768.jpg',
  category_ent_park: 'https://images.unsplash.com/photo-1568380893557-3fc59fd902ef?auto=format&fit=crop&w=1600&q=85',
  category_ent_karaoke: 'https://commons.wikimedia.org/wiki/Special:Redirect/file/Microphone%20on%20a%20karaoke%20night%20(Unsplash).jpg?width=1280',
  category_ent_sport: 'https://images.unsplash.com/photo-1665855031742-a87f5964adf1?auto=format&fit=crop&w=1600&q=85',
  category_ent_culture: 'https://commons.wikimedia.org/wiki/Special:Redirect/file/The%20stage%20and%20audience%20(380858035).jpg?width=1280'
};

const serviceImages = {
  ent_item_cinestar_2d: ['ent_cinestar_hue', 0],
  ent_item_cinestar_bowling: ['ent_cinestar_hue', 0],
  ent_item_starlight_games: ['ent_starlight_hue', 2],
  ent_item_starlight_bowling: ['ent_starlight_hue', 0],
  ent_item_tiniworld_play: ['ent_tiniworld_aeon_hue', 0],
  ent_item_pickleball_rent: ['ent_hue_pickleball_arena', 0],
  ent_item_citadel_visit: ['ent_kinh_thanh_hue', 0],
  ent_item_theatre_show: ['ent_nha_hat_song_huong', 0],
  ent_item_karaoke_sing: ['ent_karaoke_vertu', 0],
  ent_item_lake_checkin: ['ent_ho_thuy_tien', 0]
};

const missingServices = {
  ent_item_karaoke_sing: {
    entertainmentId: 'ent_karaoke_vertu', name: 'Hát Karaoke',
    description: 'Trải nghiệm hát karaoke tại Karaoke VERTU',
    serviceType: 'service', category: 'Dịch vụ', price: null, available: true
  },
  ent_item_lake_checkin: {
    entertainmentId: 'ent_ho_thuy_tien', name: 'Tham quan – Check-in',
    description: 'Tham quan và check-in tại Hồ Thủy Tiên',
    serviceType: 'activity', category: 'Tham quan', price: null, available: true
  }
};

function readProperties(file) {
  if (!fs.existsSync(file)) return {};
  const values = {};
  for (const line of fs.readFileSync(file, 'utf8').split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const index = trimmed.indexOf('=');
    if (index > 0) values[trimmed.slice(0, index).trim()] = trimmed.slice(index + 1).trim();
  }
  return values;
}

async function validateImage(url) {
  const response = await fetch(url, { redirect: 'follow' });
  const type = response.headers.get('content-type') || '';
  if (!response.ok || !type.toLowerCase().startsWith('image/')) {
    throw new Error(`Ảnh nguồn không hợp lệ (${response.status}, ${type}): ${url}`);
  }
  await response.body.cancel();
}

async function uploadRemoteImage(cloudName, preset, sourceUrl) {
  const form = new FormData();
  form.append('file', sourceUrl);
  form.append('upload_preset', preset);
  const response = await fetch(`https://api.cloudinary.com/v1_1/${cloudName}/image/upload`, {
    method: 'POST', body: form
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok || typeof body.secure_url !== 'string'
      || !body.secure_url.startsWith(`https://res.cloudinary.com/${cloudName}/`)) {
    throw new Error(`Cloudinary upload thất bại (${response.status}): ${body.error?.message || 'unknown'}`);
  }
  return body.secure_url;
}

async function main() {
  const credentialPath = path.join(root, 'secrets', 'service-account.json');
  if (!fs.existsSync(credentialPath)) throw new Error('Không tìm thấy secrets/service-account.json');
  const credential = JSON.parse(fs.readFileSync(credentialPath, 'utf8'));
  if (credential.project_id !== PROJECT_ID) throw new Error(`Sai Firebase project: ${credential.project_id || '(trống)'}`);
  const properties = readProperties(path.join(root, 'local.properties'));
  const cloudName = properties.CLOUDINARY_CLOUD_NAME;
  const preset = properties.CLOUDINARY_UPLOAD_PRESET;
  if (!cloudName || !preset) throw new Error('Thiếu cấu hình Cloudinary trong local.properties');

  for (const urls of Object.values(placeSources)) {
    for (const url of urls) await validateImage(url);
  }
  for (const url of Object.values(categorySources)) await validateImage(url);
  console.log(`✓ Source images verified=${Object.values(placeSources).flat().length + Object.keys(categorySources).length}`);
  console.log(`✓ Plan: places=${Object.keys(placeSources).length}, categories=${Object.keys(categorySources).length}, services=${Object.keys(serviceImages).length}`);
  if (DRY_RUN) {
    console.log('✓ DRY RUN hoàn tất; không upload và không ghi Firestore');
    return;
  }

  admin.initializeApp({ credential: admin.credential.cert(credential) });
  const db = admin.firestore();
  const timestamp = admin.firestore.FieldValue.serverTimestamp();

  for (const [categoryId, source] of Object.entries(categorySources)) {
    const ref = db.collection('entertainmentCategories').doc(categoryId);
    const existing = await ref.get();
    if (!existing.exists) throw new Error(`Không tồn tại entertainmentCategories/${categoryId}`);
    const current = existing.get('imageUrl');
    if (typeof current === 'string' && current.startsWith(`https://res.cloudinary.com/${cloudName}/`)) {
      console.log(`✓ entertainmentCategories/${categoryId}: preserved`);
      continue;
    }
    const imageUrl = await uploadRemoteImage(cloudName, preset, source);
    const data = { imageUrl, updatedAt: timestamp };
    if (!existing.get('createdAt')) data.createdAt = timestamp;
    await ref.set(data, { merge: true });
    console.log(`✓ entertainmentCategories/${categoryId}: uploaded`);
  }

  for (const [placeId, sources] of Object.entries(placeSources)) {
    const ref = db.collection('entertainments').doc(placeId);
    const existing = await ref.get();
    if (!existing.exists) throw new Error(`Không tồn tại entertainments/${placeId}`);
    let urls = existing.get('imageUrls');
    const alreadyCloudinary = Array.isArray(urls) && urls.length >= sources.length
      && urls.every(url => typeof url === 'string'
        && url.startsWith(`https://res.cloudinary.com/${cloudName}/`));
    if (!alreadyCloudinary) {
      urls = [];
      for (const source of sources) urls.push(await uploadRemoteImage(cloudName, preset, source));
      await ref.set({ imageUrl: urls[0], imageUrls: urls, updatedAt: timestamp }, { merge: true });
      console.log(`✓ entertainments/${placeId}: uploaded=${urls.length}`);
    } else {
      console.log(`✓ entertainments/${placeId}: preserved=${urls.length}`);
    }
  }

  const placeImages = {};
  const places = await db.collection('entertainments').get();
  for (const document of places.docs) {
    const data = document.data();
    const images = Array.isArray(data.imageUrls) ? data.imageUrls.filter(Boolean) : [];
    if (images.length === 0 && data.imageUrl) images.push(data.imageUrl);
    placeImages[document.id] = images;
  }

  for (const [serviceId, [placeId, imageIndex]] of Object.entries(serviceImages)) {
    const images = placeImages[placeId] || [];
    const imageUrl = images[imageIndex] || images[0];
    if (!imageUrl || !imageUrl.startsWith('https://')) {
      throw new Error(`Không có ảnh HTTPS cho service ${serviceId}`);
    }
    const data = { imageUrl, updatedAt: timestamp };
    if (missingServices[serviceId]) Object.assign(data, missingServices[serviceId]);
    const ref = db.collection('entertainmentServices').doc(serviceId);
    const existing = await ref.get();
    if (!existing.exists) data.createdAt = timestamp;
    await ref.set(data, { merge: true });
    console.log(`✓ entertainmentServices/${serviceId}`);
  }

  const serviceSnapshot = await db.collection('entertainmentServices').get();
  const invalid = serviceSnapshot.docs.filter(document => {
    const url = document.get('imageUrl');
    return typeof url !== 'string' || !url.startsWith('https://');
  });
  if (invalid.length) throw new Error(`Service còn thiếu ảnh: ${invalid.map(v => v.id).join(', ')}`);
  console.log(`✓ Firestore verified: services=${serviceSnapshot.size}, missingImages=0`);

  const categorySnapshot = await db.collection('entertainmentCategories').get();
  const invalidCategories = categorySnapshot.docs.filter(document => {
    const url = document.get('imageUrl');
    return typeof url !== 'string' || !url.startsWith(`https://res.cloudinary.com/${cloudName}/`);
  });
  if (invalidCategories.length) throw new Error(`Category còn thiếu ảnh: ${invalidCategories.map(v => v.id).join(', ')}`);
  console.log(`✓ Firestore verified: entertainmentCategories=${categorySnapshot.size}, missingImages=0`);
}

main().catch(error => {
  console.error(`✗ ${error.message}`);
  process.exitCode = 1;
});
