const admin = require("firebase-admin");
const cloudinary = require("cloudinary").v2;

const serviceAccount = JSON.parse(process.env.DOOSHAT_FIREBASE_SERVICE_ACCOUNT);
admin.initializeApp({ credential: admin.credential.cert(serviceAccount) });
const db = admin.firestore();

cloudinary.config({
  cloud_name: process.env.DOOSHAT_CLOUDINARY_CLOUD_NAME || "udivymfz",
  api_key: process.env.DOOSHAT_CLOUDINARY_API_KEY,
  api_secret: process.env.DOOSHAT_CLOUDINARY_API_SECRET,
  secure: true
});

function assetFromUrl(url, resourceTypeHint) {
  if (!url) return null;
  let parsed;
  try { parsed = new URL(url); } catch (_) { return null; }
  if (parsed.hostname !== "res.cloudinary.com") return null;
  const cloud = process.env.DOOSHAT_CLOUDINARY_CLOUD_NAME || "udivymfz";
  const segments = parsed.pathname.split("/").filter(Boolean);
  if (segments.length < 5 || segments[0] !== cloud) return null;
  const type = segments[1];
  const uploadIndex = segments.indexOf("upload");
  if (!["image", "video", "raw"].includes(type) || uploadIndex < 0) return null;
  const tail = segments.slice(uploadIndex + 1);
  const versionIndex = tail.findIndex(part => /^v\d+$/.test(part));
  if (versionIndex < 0 || versionIndex === tail.length - 1) return null;
  const publicId = decodeURIComponent(tail.slice(versionIndex + 1).join("/"))
    .replace(/\.[a-zA-Z0-9]+$/, "");
  return publicId ? { publicId, resourceType: type } : null;
}

function getAsset(data, idField, typeField, url, fallbackType) {
  const savedId = data[idField];
  const savedType = data[typeField];
  if (typeof savedId === "string" && savedId.trim()) {
    return { publicId: savedId, resourceType: savedType || fallbackType };
  }
  return assetFromUrl(url, fallbackType);
}

async function deleteAsset(asset, seen) {
  if (!asset) return;
  const key = asset.resourceType + ":" + asset.publicId;
  if (seen.has(key)) return;
  seen.add(key);
  const result = await cloudinary.uploader.destroy(asset.publicId, {
    resource_type: asset.resourceType,
    invalidate: true
  });
  if (result.result !== "ok" && result.result !== "not found") {
    throw new Error("Cloudinary refused deletion for " + key + ": " + JSON.stringify(result));
  }
  console.log("Cloudinary " + result.result + ": " + key);
}

async function main() {
  if (!process.env.DOOSHAT_FIREBASE_SERVICE_ACCOUNT ||
      !process.env.DOOSHAT_CLOUDINARY_API_KEY ||
      !process.env.DOOSHAT_CLOUDINARY_API_SECRET) {
    throw new Error("Missing DOOSHAT_FIREBASE_SERVICE_ACCOUNT or Cloudinary API credentials GitHub Actions secrets.");
  }

  const now = admin.firestore.Timestamp.now();
  const snapshot = await db.collection("stories").where("expiresAt", "<=", now).get();
  console.log("Expired stories found: " + snapshot.size);

  for (const doc of snapshot.docs) {
    const data = doc.data();
    const seen = new Set();
    const mediaType = data.mediaResourceType || (data.mediaType === "video" ? "video" : "image");
    const media = getAsset(data, "mediaPublicId", "mediaResourceType", data.mediaUrl, mediaType);
    const cover = getAsset(
      data, "thumbnailPublicId", "thumbnailResourceType",
      data.thumbnailUrl || data.coverUrl, "image"
    );

    try {
      await deleteAsset(media, seen);
      await deleteAsset(cover, seen);
      await doc.ref.delete();
      console.log("Deleted expired story document: " + doc.id);
    } catch (error) {
      console.error("Will retry story " + doc.id + " on the next run: " + error.message);
    }
  }
}

main().then(() => process.exit(0)).catch(error => {
  console.error(error);
  process.exit(1);
});
