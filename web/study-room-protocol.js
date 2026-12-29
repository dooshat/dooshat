// Shared Firestore contract for DOOSHAT Android and Web study rooms.
// Keep names and enum values identical to StudyRoomProtocol.kt.
export const STUDY_ROOM_SCHEMA_VERSION = 1;
export const STUDY_ROOMS = "studyRooms";
export const PARTICIPANTS = "participants";
export const PEERS = "peers";
export const CANDIDATE_COLLECTIONS = Object.freeze({
  offerer: "callerCandidates",
  answerer: "calleeCandidates"
});
export const ROOM_VISIBILITY = Object.freeze({ PUBLIC: "public", PRIVATE: "private" });
export const ROOM_STATUS = Object.freeze({ OPEN: "open", CLOSED: "closed" });
export const PARTICIPANT_STATE = Object.freeze({
  JOINING: "joining", CONNECTED: "connected", LEFT: "left"
});
export const PLATFORM = Object.freeze({ ANDROID: "android", WEB: "web" });
export const DEFAULT_ROOM_SESSION_CAP = 4;

export function createRoomSessionId(cryptoApi = globalThis.crypto) {
  if (!cryptoApi?.randomUUID) {
    throw new Error("This device cannot create a secure room session ID.");
  }
  return cryptoApi.randomUUID();
}

export function peerPairId(sessionA, sessionB) {
  if (!sessionA || !sessionB || sessionA === sessionB) {
    throw new Error("A peer pair requires two different session IDs.");
  }
  return [sessionA, sessionB].sort().join("_");
}
