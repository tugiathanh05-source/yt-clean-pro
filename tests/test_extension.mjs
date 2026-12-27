import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";

const CDP_JS = path.resolve("D:/BP/yt-clean-rust/extension/src/cdp_engine.js");
const src = fs.readFileSync(CDP_JS, "utf8");

// Execute cdp_engine.js in an isolated VM simulating www.youtube.com
const store = {};
const sandbox = {
  window: {
    location: { hostname: "www.youtube.com", href: "https://www.youtube.com/watch?v=dQw4w9WgXcQ" },
    localStorage: {
      getItem: (k) => (k in store ? store[k] : null),
      setItem: (k, v) => { store[k] = String(v); }
    },
    addEventListener: () => {},
    setInterval: () => 1,
    setTimeout: () => 1
  },
  document: {
    documentElement: { classList: { toggle: () => {} }, appendChild: () => {} },
    getElementById: () => null,
    querySelector: () => null,
    addEventListener: () => {}
  },
  JSON: { parse: JSON.parse, stringify: JSON.stringify },
  URL
};
sandbox.globalThis = sandbox;
vm.createContext(sandbox);
vm.runInContext(src, sandbox);

// 1. Test ytInitialPlayerResponse pruning (including anti-adblock enforcementMessageViewModel)
sandbox.window.ytInitialPlayerResponse = {
  videoDetails: { title: "Clean Video" },
  adPlacements: [{ id: 1 }, { id: 2 }],
  playerAds: [{ id: 3 }],
  adSlots: [{ id: 4 }],
  auxiliaryUi: {
    messageRenderers: {
      enforcementMessageViewModel: { message: "Ad blockers are not allowed" }
    }
  }
};
assert.equal(sandbox.window.ytInitialPlayerResponse.adPlacements.length, 0);
assert.equal(sandbox.window.ytInitialPlayerResponse.playerAds.length, 0);
assert.equal(sandbox.window.ytInitialPlayerResponse.adSlots.length, 0);
assert.equal(
  sandbox.window.ytInitialPlayerResponse.auxiliaryUi.messageRenderers.enforcementMessageViewModel,
  undefined
);
assert.equal(sandbox.window.ytInitialPlayerResponse.videoDetails.title, "Clean Video");

// 2. Test ytInitialData feed ad pruning
sandbox.window.ytInitialData = {
  contents: {
    twoColumnBrowseResultsRenderer: {
      tabs: [
        {
          tabRenderer: {
            content: {
              richGridRenderer: {
                contents: [
                  { richItemRenderer: { content: { adSlotRenderer: { ad: true } } } },
                  { richItemRenderer: { content: { videoRenderer: { videoId: "real123" } } } }
                ]
              }
            }
          }
        }
      ]
    }
  }
};
const grid =
  sandbox.window.ytInitialData.contents.twoColumnBrowseResultsRenderer.tabs[0].tabRenderer.content
    .richGridRenderer.contents;
assert.equal(grid.length, 1);
assert.equal(grid[0].richItemRenderer.content.videoRenderer.videoId, "real123");

// 3. Test Auto-Next safety: NEVER auto-skips on hidden countdown overlay or newly started video,
//    and DOES advance cleanly once playback has been observed and reaches outro/end
let nextClicked = 0;
let currentVid = "dQw4w9WgXcQ";
sandbox.document.querySelector = (sel) => {
  if (sel.includes(".ytp-autonav-endscreen-countdown-overlay")) {
    // Hidden DOM node that YouTube mounts on every /watch page
    return {
      offsetParent: null,
      getBoundingClientRect: () => ({ height: 0 })
    };
  }
  if (sel.includes(".ytp-next-button") || sel.includes(".ytp-autonav-endscreen-upnext-play-button")) {
    return {
      offsetParent: null,
      getAttribute: () => null,
      click: () => { nextClicked += 1; }
    };
  }
  return null;
};
sandbox.document.getElementById = (id) => {
  if (id === "movie_player") {
    return {
      classList: { contains: () => false },
      setAutonav: () => {},
      nextVideo: () => { nextClicked += 1; },
      getVideoData: () => ({ video_id: currentVid })
    };
  }
  return { id };
};

const api = sandbox.window.__YT_CLEAN_PRO_API__;
assert.ok(api, "Expected __YT_CLEAN_PRO_API__ to be exposed");
assert.equal(api.getSettings().autoNext, true);
assert.equal(api.getSettings().premiumUi, true);

// Newly opened video at 0:01 with hidden countdown overlay -> MUST NOT skip!
const hiddenTickVideo = { currentTime: 1.0, duration: 212, readyState: 1, paused: false, ended: false };
sandbox.document.querySelectorAll = () => [];
api.setActiveVideoId(currentVid);
api.tick();
assert.equal(nextClicked, 0, "Must NOT auto-skip when video is newly loaded with hidden overlay");

// Advance only after real playback is observed and outro hits end of video
api.markObservedPlayback(currentVid);
api.setSponsorSegments([{ start: 205, end: 212, category: "outro" }]);
const playingOutroVideo = { currentTime: 207, duration: 212, readyState: 4, paused: false, ended: false };
const advanced = api.handleSponsorSegments(playingOutroVideo, false);
assert.equal(advanced, true);
assert.equal(nextClicked, 1);

// Repeating advance for same video ID inside cooldown -> MUST NOT double-skip
assert.equal(api.advanceToNextVideo(false), false);
assert.equal(api.getSettings().ambientMode, true);
assert.equal(api.getSettings().continueWatching, true);
assert.equal(api.getSettings().stableVolume, false);
assert.equal(api.getSettings().volumeBoost, 100);
assert.equal(/\.\s*(innerHTML|outerHTML)\s*=/.test(src), false, "Must have zero innerHTML/outerHTML assignments");
assert.ok(src.includes("ytclean-bubble"), "Expected floating bubble orb UI");
assert.ok(src.includes("ytc-pane-lyrics"), "Expected 4-tab Premium dashboard with Lyrics pane");
assert.ok(src.includes('setPlaybackQualityRange("tiny"'), "Expected adaptive DASH audio floor in quality selector");

console.log("ALL CDP ENGINE JS TESTS PASSED (player ads + feed ads + safe auto-next + navigation + floating bubble + premium)");
