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

console.log("ALL CDP ENGINE JS TESTS PASSED (player ads + feed ads + anti-adblock pruner)");
