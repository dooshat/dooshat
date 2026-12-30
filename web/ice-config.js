import { METERED_API_KEY } from "./metered-config.js";

const FALLBACK_ICE_SERVERS = [{ urls: "stun:stun.l.google.com:19302" }];
let cachedIceServers = null;

export async function getIceServers() {
  if (cachedIceServers) return cachedIceServers;
  if (!METERED_API_KEY) return FALLBACK_ICE_SERVERS;
  try {
    const endpoint = "https://dooshat-voice.metered.live/api/v1/turn/credentials?apiKey=" + encodeURIComponent(METERED_API_KEY);
    const response = await fetch(endpoint, { method: "GET", cache: "no-store" });
    if (!response.ok) throw new Error("Metered TURN HTTP " + response.status);
    const data = await response.json();
    if (!Array.isArray(data)) throw new Error("Invalid Metered ICE server response");
    const servers = data.filter(item => item && (item.urls || item.url));
    if (!servers.length) throw new Error("Metered returned no ICE servers");
    cachedIceServers = servers;
    return cachedIceServers;
  } catch (error) {
    console.warn("DOOSHAT Metered TURN unavailable; using STUN fallback.", error);
    return FALLBACK_ICE_SERVERS;
  }
}
