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
    const senderName = fieldString_(sender, "name") || fieldString_(sender, "username") || "رسالة جديدة";
    const tokenDocs = firestoreList_("userDevices/" + encodeURIComponent(recipientUid) + "/tokens");
    const tokens = tokenDocs.map(d => fieldString_(d, "token")).filter(Boolean);
    if (!tokens.length) return output({ok:true,sent:0,reason:"no_registered_devices"});

    let sent = 0, failed = 0;
    tokens.forEach(token => {
      const payload = {
        message: {
          token: token,
          data: {
            type: "message",
            title: senderName,
            body: (text || "أرسل لك رسالة").substring(0, 180),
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
  UrlFetchApp.fetch("https://firestore.googleapis.com/v1/" + documentName, {
    method:"delete", headers:{Authorization:"Bearer " + ScriptApp.getOAuthToken()}, muteHttpExceptions:true
  });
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
