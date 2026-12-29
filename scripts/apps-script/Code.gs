/**
 * DOOSHAT push notification gateway.
 * Deploy as Web App: Execute as ME, access ANYONE.
 * Required Script Properties: FIREBASE_API_KEY
 * Required OAuth scopes: cloud-platform
 */
const PROJECT_ID = "eldoshm";
const FIRESTORE = "https://firestore.googleapis.com/v1/projects/" + PROJECT_ID + "/databases/(default)/documents";
const FCM_SEND = "https://fcm.googleapis.com/v1/projects/" + PROJECT_ID + "/messages:send";

function doPost(e) {
  try {
    const body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    const idToken = String(body.idToken || "");
    const action = String(body.action || "");
    if (action === "admin_test_update") {
      const callerUid = verifyFirebaseUser_(idToken);
      if (!callerUid) return output({ok:false,error:"unauthorized"},401);
      return sendAdminTestUpdate_(callerUid);
    }
    if (action === "post_event") {
      const callerUid = verifyFirebaseUser_(idToken);
      if (!callerUid) return output({ok:false,error:"unauthorized"},401);
      return sendPostEvent_(body, callerUid);
    }
    if (action === "friend_event") {
      const callerUid = verifyFirebaseUser_(idToken);
      if (!callerUid) return output({ok:false,error:"unauthorized"},401);
      return sendFriendEvent_(body, callerUid);
    }

    const chatId = String(body.chatId || "");
    const messageId = String(body.messageId || "");
    if (!idToken || !chatId || !messageId) return output({ok:false,error:"missing_fields"},400);

    const callerUid = verifyFirebaseUser_(idToken);
    if (!callerUid) return output({ok:false,error:"unauthorized"},401);

    // Read the committed chat and message using the script owner's Google identity.
    const chat = firestoreGet_("chats/" + encodeURIComponent(chatId));
    const participants = (chat.fields && chat.fields.participantUids && chat.fields.participantUids.arrayValue && chat.fields.participantUids.arrayValue.values || [])
      .map(v => v.stringValue);
    if (participants.indexOf(callerUid) < 0 || participants.length < 2) return output({ok:false,error:"not_chat_member"},403);

    const message = firestoreGet_("chats/" + encodeURIComponent(chatId) + "/messages/" + encodeURIComponent(messageId));
    const senderUid = fieldString_(message, "senderUid");
    const recipientUid = fieldString_(message, "recipientUid");
    const text = fieldString_(message, "text");
    if (senderUid !== callerUid || !recipientUid || recipientUid === callerUid || participants.indexOf(recipientUid) < 0) {
      return output({ok:false,error:"message_mismatch"},403);
    }

    const sender = firestoreGet_("users/" + encodeURIComponent(callerUid));
    const senderName = fieldString_(sender, "displayName") || fieldString_(sender, "name") ||
      fieldString_(sender, "username") || "رسالة جديدة";
    const mediaType = fieldString_(message, "mediaType");
    const mediaPreview = ({
      image: "📷 أرسل صورة",
      audio: "🎙 أرسل رسالة صوتية",
      file: "📎 أرسل ملفًا",
      contact: "👤 أرسل جهة اتصال",
      location: "📍 أرسل موقعًا",
      call: "📞 مكالمة"
    })[mediaType] || "أرسل لك رسالة";
    const notificationBody = (text || mediaPreview).substring(0, 180);
    firestoreCreateNotification_(recipientUid, "message_" + messageId, {
      type: "message", title: senderName, body: notificationBody,
      senderUid: callerUid, targetId: chatId, read: false
    });
    const tokenDocs = firestoreList_("userDevices/" + encodeURIComponent(recipientUid) + "/tokens");
    const tokens = tokenDocs.map(d => fieldString_(d, "token")).filter(Boolean);
    if (!tokens.length) return output({ok:true,sent:0,reason:"no_registered_devices",saved:true});

    let sent = 0, failed = 0;
    tokens.forEach(token => {
      const payload = {
        message: {
          token: token,
          data: {
            type: "message",
            title: senderName,
            body: notificationBody,
            targetId: chatId,
            senderUid: callerUid
          },
          android: { priority: "HIGH" }
        }
      };
      const res = UrlFetchApp.fetch(FCM_SEND, {
        method:"post", contentType:"application/json",
        headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()},
        payload:JSON.stringify(payload), muteHttpExceptions:true
      });
      const status = res.getResponseCode();
      if (status >= 200 && status < 300) sent++;
      else {
        failed++;
        // Remove expired/unregistered tokens.
        if (status === 404 || (status === 400 && /UNREGISTERED|registration-token-not-registered/i.test(res.getContentText()))) {
          const name = dNameForToken_(recipientUid, token);
          if (name) firestoreDelete_(name);
        }
      }
    });
    return output({ok:true,sent:sent,failed:failed});
  } catch (err) {
    console.error(err && err.stack ? err.stack : err);
    return output({ok:false,error:String(err && err.message || err)},500);
  }
}

/**
 * Validate a committed post comment/reaction, persist it in the recipient's
 * private notification feed, and send the matching FCM data message.
 */
function sendPostEvent_(body, callerUid) {
  const postId = String(body.postId || "");
  const eventType = String(body.eventType || "");
  const itemId = String(body.itemId || "");
  if (!postId || !itemId || ["post_comment", "post_reaction"].indexOf(eventType) < 0) {
    return output({ok:false,error:"invalid_post_event"},400);
  }
  const post = firestoreGet_("posts/" + encodeURIComponent(postId));
  const recipientUid = fieldString_(post, "ownerUid");
  if (!recipientUid || recipientUid === callerUid) return output({ok:true,sent:0,reason:"self_event"});

  const itemPath = "posts/" + encodeURIComponent(postId) + "/" +
    (eventType === "post_comment" ? "comments/" : "likes/") + encodeURIComponent(itemId);
  const item = firestoreGet_(itemPath);
  const actorUid = fieldString_(item, "uid") || (eventType === "post_reaction" ? itemId : "");
  if (actorUid !== callerUid) return output({ok:false,error:"event_actor_mismatch"},403);

  const sender = firestoreGet_("users/" + encodeURIComponent(callerUid));
  const senderName = fieldString_(sender, "displayName") || fieldString_(sender, "username") || "مستخدم DOOSHAT";
  let bodyText = "تفاعل مع منشورك";
  if (eventType === "post_comment") {
    bodyText = fieldString_(item, "content") || "كتب تعليقًا على منشورك";
  } else {
    const reaction = fieldString_(item, "reaction") || "love";
    const emojis = {like:"👍", love:"❤️", haha:"😂", wow:"😮", sad:"😢", angry:"😡"};
    bodyText = "تفاعل " + (emojis[reaction] || "❤️") + " مع منشورك";
  }
  bodyText = bodyText.substring(0, 180);
  const notificationId = eventType + "_" + itemId;
  firestoreCreateNotification_(recipientUid, notificationId, {
    type: eventType, title: senderName, body: bodyText,
    senderUid: callerUid, targetId: postId, read: false
  });

  const tokenDocs = firestoreList_("userDevices/" + encodeURIComponent(recipientUid) + "/tokens");
  const tokens = tokenDocs.map(d => fieldString_(d, "token")).filter(Boolean);
  let sent = 0, failed = 0;
  tokens.forEach(token => {
    const payload = {message:{
      token:token,
      data:{type:eventType,title:senderName,body:bodyText,targetId:postId,senderUid:callerUid},
      android:{priority:"HIGH"}
    }};
    const res = UrlFetchApp.fetch(FCM_SEND, {
      method:"post", contentType:"application/json",
      headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()},
      payload:JSON.stringify(payload), muteHttpExceptions:true
    });
    const status = res.getResponseCode();
    if (status >= 200 && status < 300) sent++;
    else {
      failed++;
      if (status === 404 || (status === 400 && /UNREGISTERED|registration-token-not-registered/i.test(res.getContentText()))) {
        const name = dNameForToken_(recipientUid, token);
        if (name) firestoreDelete_(name);
      }
    }
  });
  return output({ok:true,sent:sent,failed:failed,saved:true});
}

function firestoreCreateNotification_(uid, notificationId, data) {
  const fields = {
    type:{stringValue:String(data.type || "general")},
    title:{stringValue:String(data.title || "إشعار جديد")},
    body:{stringValue:String(data.body || "")},
    senderUid:{stringValue:String(data.senderUid || "")},
    targetId:{stringValue:String(data.targetId || "")},
    read:{booleanValue:data.read === true},
    createdAt:{timestampValue:new Date().toISOString()}
  };
  const url = FIRESTORE + "/users/" + encodeURIComponent(uid) +
    "/notifications?documentId=" + encodeURIComponent(notificationId);
  const response = UrlFetchApp.fetch(url, {
    method:"post", contentType:"application/json",
    headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()},
    payload:JSON.stringify({fields:fields}), muteHttpExceptions:true
  });
  const status = response.getResponseCode();
  if (status < 200 || status >= 300) {
    if (status !== 409) throw new Error("Notification write failed (" + status + "): " + response.getContentText());
  }
}

function sendFriendEvent_(body, callerUid) {
  const requestId = String(body.requestId || "");
  const eventType = String(body.eventType || "");
  if (!requestId || ["friend_request", "friend_accepted"].indexOf(eventType) < 0) {
    return output({ok:false,error:"invalid_friend_event"},400);
  }
  const request = firestoreGet_("friendRequests/" + encodeURIComponent(requestId));
  const senderUid = fieldString_(request, "senderUid");
  const recipientUid = fieldString_(request, "recipientUid");
  const status = fieldString_(request, "status");
  let targetUid = "";
  if (eventType === "friend_request" && senderUid === callerUid && status === "pending") targetUid = recipientUid;
  if (eventType === "friend_accepted" && recipientUid === callerUid && status === "accepted") targetUid = senderUid;
  if (!targetUid || targetUid === callerUid) return output({ok:false,error:"friend_event_mismatch"},403);

  const sender = firestoreGet_("users/" + encodeURIComponent(callerUid));
  const senderName = fieldString_(sender, "displayName") || fieldString_(sender, "username") || "مستخدم DOOSHAT";
  const bodyText = eventType === "friend_request" ? "أرسل لك طلب صداقة" : "قبل طلب الصداقة";
  firestoreCreateNotification_(targetUid, eventType + "_" + requestId, {
    type:eventType, title:senderName, body:bodyText, senderUid:callerUid,
    targetId:requestId, read:false
  });
  const tokenDocs = firestoreList_("userDevices/" + encodeURIComponent(targetUid) + "/tokens");
  const tokens = tokenDocs.map(d => fieldString_(d, "token")).filter(Boolean);
  let sent = 0, failed = 0;
  tokens.forEach(token => {
    const payload = {message:{
      token:token,
      data:{type:eventType,title:senderName,body:bodyText,targetId:requestId,senderUid:callerUid},
      android:{priority:"HIGH"}
    }};
    const res = UrlFetchApp.fetch(FCM_SEND, {
      method:"post", contentType:"application/json",
      headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()},
      payload:JSON.stringify(payload), muteHttpExceptions:true
    });
    const status = res.getResponseCode();
    if (status >= 200 && status < 300) sent++;
    else failed++;
  });
  return output({ok:true,sent:sent,failed:failed,saved:true});
}


/**
 * Sends a clearly labeled test update notification.
 * Access is restricted server-side to the active Firestore super_admin document.
 */
function sendAdminTestUpdate_(uid) {
  const admin = firestoreGet_("admins/" + encodeURIComponent(uid));
  const role = fieldString_(admin, "role");
  const active = !!(admin.fields && admin.fields.active && admin.fields.active.booleanValue === true);
  if (role !== "super_admin" || !active) return output({ok:false,error:"admin_only"},403);

  const payload = {
    message: {
      topic: "dooshat_updates",
      data: {
        type: "app_update",
        title: "اختبار إشعارات DOOSHAT",
        body: "ده إشعار تجريبي للتأكد من وصول تنبيهات التحديث.",
        targetId: "https://github.com/dooshat/dooshat/releases/latest"
      },
      android: {priority:"HIGH"}
    }
  };
  const res = UrlFetchApp.fetch(FCM_SEND, {
    method:"post", contentType:"application/json",
    headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()},
    payload:JSON.stringify(payload), muteHttpExceptions:true
  });
  const status = res.getResponseCode();
  if (status < 200 || status >= 300) {
    console.error("FCM test send failed: " + status + " " + res.getContentText());
    return output({ok:false,error:"fcm_send_failed",status:status},502);
  }
  return output({ok:true,sent:true,type:"admin_test_update"});
}

function verifyFirebaseUser_(idToken) {
  const apiKey = PropertiesService.getScriptProperties().getProperty("FIREBASE_API_KEY");
  if (!apiKey) throw new Error("Set FIREBASE_API_KEY in Script Properties");
  const res = UrlFetchApp.fetch("https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=" + encodeURIComponent(apiKey), {
    method:"post", contentType:"application/json", payload:JSON.stringify({idToken:idToken}), muteHttpExceptions:true
  });
  if (res.getResponseCode() !== 200) return "";
  const users = JSON.parse(res.getContentText()).users || [];
  return users.length ? String(users[0].localId || "") : "";
}

function firestoreGet_(path) {
  const res = UrlFetchApp.fetch(FIRESTORE + "/" + path, {headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()}, muteHttpExceptions:true});
  if (res.getResponseCode() !== 200) throw new Error("Firestore read failed (" + res.getResponseCode() + "): " + res.getContentText());
  return JSON.parse(res.getContentText());
}
function firestoreList_(path) {
  const res = UrlFetchApp.fetch(FIRESTORE + "/" + path, {headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()}, muteHttpExceptions:true});
  if (res.getResponseCode() !== 200) throw new Error("Device token read failed (" + res.getResponseCode() + "): " + res.getContentText());
  return JSON.parse(res.getContentText()).documents || [];
}
function firestoreDelete_(documentName) {
  const response = UrlFetchApp.fetch("https://firestore.googleapis.com/v1/" + documentName, {
    method:"delete", headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()}, muteHttpExceptions:true
  });
  const status = response.getResponseCode();
  if (status !== 200 && status !== 204 && status !== 404) {
    throw new Error("Firestore delete failed (" + status + "): " + response.getContentText());
  }
}
function fieldString_(doc, key) {
  return doc && doc.fields && doc.fields[key] ? String(doc.fields[key].stringValue || "") : "";
}
function dNameForToken_(uid, token) {
  const docs = firestoreList_("userDevices/" + encodeURIComponent(uid) + "/tokens");
  const found = docs.find(d => fieldString_(d, "token") === token);
  return found ? found.name : "";
}
function output(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}


/**
 * Removes stories whose 12-hour lifetime has ended.
 * Install the 5-minute trigger once by running installStoryExpiryCleanupTrigger()
 * from the Apps Script editor.
 *
 * Optional Script Properties for deleting the matching Cloudinary assets:
 * CLOUDINARY_API_KEY, CLOUDINARY_API_SECRET, CLOUDINARY_CLOUD_NAME
 */
function installStoryExpiryCleanupTrigger() {
  ScriptApp.getProjectTriggers().forEach(function(trigger) {
    if (trigger.getHandlerFunction() === "cleanupExpiredStories") ScriptApp.deleteTrigger(trigger);
  });
  ScriptApp.newTrigger("cleanupExpiredStories").timeBased().everyMinutes(5).create();
  return "تم تفعيل فحص انتهاء الستوري كل ساعة.";
}

function cleanupExpiredStories() {
  const nowIso = new Date().toISOString();
  let deleted = 0;
  let failed = 0;
  // Keep requesting the first page: successful deletions remove those records from the next result.
  for (let page = 0; page < 20; page++) {
    const response = UrlFetchApp.fetch(FIRESTORE + ":runQuery", {
      method: "post",
      contentType: "application/json",
      headers: {Authorization: "Bearer " + ScriptApp.getOAuthToken()},
      payload: JSON.stringify({
        structuredQuery: {
          from: [{collectionId: "stories"}],
          where: {
            fieldFilter: {
              field: {fieldPath: "expiresAt"},
              op: "LESS_THAN_OR_EQUAL",
              value: {timestampValue: nowIso}
            }
          },
          limit: 100
        }
      }),
      muteHttpExceptions: true
    });
    if (response.getResponseCode() < 200 || response.getResponseCode() >= 300) {
      throw new Error("Expired story query failed (" + response.getResponseCode() + "): " + response.getContentText());
    }
    const rows = JSON.parse(response.getContentText()) || [];
    const docs = rows.map(function(row) { return row.document; }).filter(Boolean);
    if (!docs.length) break;
    docs.forEach(function(doc) {
      try {
        const fields = doc.fields || {};
        const mediaUrl = fields.mediaUrl && fields.mediaUrl.stringValue || "";
        const mediaType = fields.mediaType && fields.mediaType.stringValue || "image";
        const thumbnailUrl = fields.thumbnailUrl && fields.thumbnailUrl.stringValue || "";
        const assets = [];
        if (mediaUrl) assets.push({url: mediaUrl, type: mediaType === "video" ? "video" : "image"});
        if (thumbnailUrl && thumbnailUrl !== mediaUrl) assets.push({url: thumbnailUrl, type: "image"});
        // If Cloudinary credentials are configured, delete media before removing its story record.
        const cloudinaryConfigured =
          PropertiesService.getScriptProperties().getProperty("CLOUDINARY_API_KEY") &&
          PropertiesService.getScriptProperties().getProperty("CLOUDINARY_API_SECRET");
        if (cloudinaryConfigured) {
          assets.forEach(function(asset) {
            if (!deleteCloudinaryAsset_(asset.url, asset.type)) {
              throw new Error("تعذر حذف ملف Cloudinary: " + asset.url);
            }
          });
        } else if (assets.length) {
          console.warn("Cloudinary API credentials are not configured; expired story media was not deleted: " + doc.name);
        }
        firestoreDelete_(doc.name);
        deleted++;
      } catch (error) {
        failed++;
        console.error("Expired story cleanup failed for " + doc.name + ": " + error);
      }
    });
    if (docs.length < 100) break;
  }
  console.log("Expired story cleanup complete. Deleted: " + deleted + ", failed: " + failed);
  return {deleted: deleted, failed: failed};
}

function deleteCloudinaryAsset_(secureUrl, resourceType) {
  const props = PropertiesService.getScriptProperties();
  const apiKey = props.getProperty("CLOUDINARY_API_KEY");
  const apiSecret = props.getProperty("CLOUDINARY_API_SECRET");
  const cloudName = props.getProperty("CLOUDINARY_CLOUD_NAME") || "udivymfz";
  if (!apiKey || !apiSecret || !secureUrl) return false;
  const marker = "/upload/";
  const markerAt = secureUrl.indexOf(marker);
  if (markerAt < 0) return false;
  let path = secureUrl.substring(markerAt + marker.length).split("?")[0];
  const parts = path.split("/");
  const versionIndex = parts.findIndex(function(part) { return /^v\\d+$/.test(part); });
  if (versionIndex >= 0) path = parts.slice(versionIndex + 1).join("/");
  path = path.replace(/\\.[^/.]+$/, "");
  if (!path) return false;
  const timestamp = Math.floor(Date.now() / 1000);
  const invalidate = "true";
  const signatureSource = "invalidate=" + invalidate + "&public_id=" + path + "&timestamp=" + timestamp + apiSecret;
  const digest = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_1, signatureSource, Utilities.Charset.UTF_8);
  const signature = digest.map(function(byte) {
    const value = (byte < 0 ? byte + 256 : byte).toString(16);
    return value.length === 1 ? "0" + value : value;
  }).join("");
  const endpoint = "https://api.cloudinary.com/v1_1/" + encodeURIComponent(cloudName) +
    "/" + (resourceType === "video" ? "video" : "image") + "/destroy";
  const response = UrlFetchApp.fetch(endpoint, {
    method: "post",
    payload: {
      public_id: path,
      timestamp: String(timestamp),
      invalidate: invalidate,
      api_key: apiKey,
      signature: signature
    },
    muteHttpExceptions: true
  });
  if (response.getResponseCode() < 200 || response.getResponseCode() >= 300) {
    console.error("Cloudinary deletion failed: " + response.getResponseCode() + " " + response.getContentText());
    return false;
  }
  const result = JSON.parse(response.getContentText()).result;
  return result === "ok" || result === "not found";
}
