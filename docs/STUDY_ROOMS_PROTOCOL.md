# DOOSHAT Study Rooms — shared protocol v1

## Goals
- One Firestore contract shared by Android and Web.
- A participant is a device session, not a user. The same uid may join from Android and a browser simultaneously.
- Firestore carries room state and WebRTC signaling only. Audio/video/screen media never passes through Firestore.
- Existing calls/{callId} one-to-one calling remains untouched.

## Firestore layout
studyRooms/{roomId}
  participants/{sessionId}
  peers/{pairId}
    offer/{document}
    answer/{document}
    callerCandidates/{candidateId}
    calleeCandidates/{candidateId}

### Room document
schemaVersion: 1, ownerUid, name, visibility: public|private,
status: open|closed, maxParticipants, createdAt, updatedAt.
Private-room admission uses invitedUids; it is never inferred from a room URL.

### Participant session document
uid, sessionId, platform: android|web, displayName, photoUrl,
micEnabled, cameraEnabled, screenSharing, speaking, pingMs,
joinedAt, lastSeenAt, state: joining|connected|left.

Generate a random UUID for every device join. Never use uid as the participant document ID.

### Peer signaling
For each unordered pair of active session IDs, derive pairId by sorting IDs and joining with underscore.
The lexicographically smaller session is the offerer. One offer/answer exchange per pair generation.
ICE candidates are written to the sender-side candidate subcollection. Candidate docs include
sessionId, candidate, sdpMid, sdpMLineIndex, and createdAt.
A peer pair is renegotiated with a new generation ID after a participant joins/leaves.

## Connection topology
Phase 1 uses a small-room WebRTC mesh: each device has one RTCPeerConnection per other active
device. This avoids a paid SFU dependency, but upload bandwidth and CPU grow with participant
count. Set a conservative default cap (4 total sessions) until real-device tests justify raising it.
Mesh is not a large-room architecture.

STUN helps discover direct paths but does not relay traffic. Some carrier/Wi-Fi networks require
TURN; without a TURN relay, those users may fail to connect. Do not claim universal connectivity.
No paid service or credit-card dependency is introduced by this protocol.

## Cross-platform invariants
- Android and Web use identical collection names, field names, enum values, and SDP/ICE semantics.
- Mic starts enabled only after OS/browser permission succeeds; permission denial leaves it muted and explains why.
- Ping is measured as signaling RTT and labeled approximate; it is not guaranteed audio latency.
- Camera and screen share are separate media tracks and require platform-specific permission/capability checks.
- Android screen capture requires MediaProjection consent. Web screen share uses getDisplayMedia and is browser-dependent.
- Two sessions for the same uid are allowed and labeled by platform/device.
- Presence uses lastSeenAt heartbeat and stale-session cleanup; clients may only update their own session.

## Security rules required before enabling clients
Rules must require an authenticated, active, profile-complete member; enforce public/private admission;
allow room creation only by owner; restrict room updates to owner-controlled metadata; allow a user
to create/read/update/delete only their own session; and allow signaling only to active room members
for a pair containing their own session ID. Validate field allowlists, types, string sizes, and
participant caps. Never allow a client to write another user's participant/session document.
Do not allow a permissive wildcard rule. Merge final rules into current firestore.rules and test
in Firebase Emulator before asking for Console publication.

## Rollout order
1. Shared contract and security rules.
2. Web room list/create/join/leave + audio mesh.
3. Android room list/create/join/leave + audio mesh using the same documents.
4. Cross-platform test: Android ↔ Web, and two sessions with the same uid.
5. Add camera and screen sharing only after audio mesh passes real-device tests.

This document defines the contract; it does not claim that room UI, media, TURN, or production
security rules are already implemented.
