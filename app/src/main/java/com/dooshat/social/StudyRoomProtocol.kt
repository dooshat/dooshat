package com.dooshat.social

/**
 * Cross-platform Firestore contract. Keep in sync with web/study-room-protocol.js
 * and docs/STUDY_ROOMS_PROTOCOL.md. Separate from one-to-one calls.
 */
internal object StudyRoomProtocol {
    const val SCHEMA_VERSION = 1
    const val ROOMS = "studyRooms"
    const val PARTICIPANTS = "participants"
    const val PEERS = "peers"
    const val CALLER_CANDIDATES = "callerCandidates"
    const val CALLEE_CANDIDATES = "calleeCandidates"
    const val DEFAULT_SESSION_CAP = 4

    const val VISIBILITY_PUBLIC = "public"
    const val VISIBILITY_PRIVATE = "private"
    const val ROOM_OPEN = "open"
    const val ROOM_CLOSED = "closed"

    const val STATE_JOINING = "joining"
    const val STATE_CONNECTED = "connected"
    const val STATE_LEFT = "left"

    const val PLATFORM_ANDROID = "android"
    const val PLATFORM_WEB = "web"

    fun peerPairId(sessionA: String, sessionB: String): String {
        require(sessionA.isNotBlank() && sessionB.isNotBlank() && sessionA != sessionB) {
            "A peer pair requires two different session IDs"
        }
        return listOf(sessionA, sessionB).sorted().joinToString("_")
    }
}
