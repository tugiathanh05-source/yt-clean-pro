const assert = require("assert");
const fs = require("fs");
const path = require("path");

const enginePath = path.join(__dirname, "..", "app", "src", "main", "assets", "yt_clean_android.js");
const engineSource = fs.readFileSync(enginePath, "utf8");
const engine = require(enginePath);

let passed = 0;
function test(name, fn) {
  fn();
  passed++;
  console.log("PASS:", name);
}

test("Trusted Types CSP compliance: zero innerHTML/outerHTML assignments", () => {
  assert.strictEqual(/\.\s*(innerHTML|outerHTML)\s*=/.test(engineSource), false);
});

test("prunePlayerPayload strips adPlacements, playerAds, adSlots, and enforcement modal", () => {
  const payload = {
    adPlacements: [{ id: 1 }, { id: 2 }],
    playerAds: [{ id: 3 }],
    adSlots: [{ id: 4 }],
    auxiliaryUi: {
      messageRenderers: {
        enforcementMessageViewModel: { text: "Disable adblock" }
      }
    },
    videoDetails: { title: "Real Video" }
  };
  const { obj, removed } = engine.prunePlayerPayload(payload, true);
  assert.strictEqual(removed, 5);
  assert.deepStrictEqual(obj.adPlacements, []);
  assert.deepStrictEqual(obj.playerAds, []);
  assert.deepStrictEqual(obj.adSlots, []);
  assert.strictEqual(obj.auxiliaryUi.messageRenderers.enforcementMessageViewModel, undefined);
  assert.strictEqual(obj.videoDetails.title, "Real Video");
});

test("pruneFeedAds strips promoted & adSlot renderers while preserving real videos", () => {
  const feed = {
    contents: [
      { richItemRenderer: { content: { adSlotRenderer: { id: "ad1" } } } },
      { richItemRenderer: { content: { videoRenderer: { videoId: "abc12345" } } } },
      { promotedSparklesWebRenderer: { id: "ad2" } }
    ]
  };
  const removed = engine.pruneFeedAds(feed, 0);
  assert.strictEqual(removed, 2);
  assert.strictEqual(feed.contents.length, 1);
  assert.strictEqual(feed.contents[0].richItemRenderer.content.videoRenderer.videoId, "abc12345");
});

test("shouldSkipAB enforces valid A-B loop boundaries", () => {
  assert.strictEqual(engine.shouldSkipAB(10.0, 5.0, 15.0), false);
  assert.strictEqual(engine.shouldSkipAB(15.1, 5.0, 15.0), true);
  assert.strictEqual(engine.shouldSkipAB(15.1, 15.0, 15.2), false);
  assert.strictEqual(engine.shouldSkipAB(15.1, null, 15.0), false);
});

test("findSponsorSkipTarget matches active segment and ignores already-passed segments", () => {
  const segs = [
    { start: 10, end: 35, category: "sponsor" },
    { start: 120, end: 140, category: "outro" }
  ];
  assert.strictEqual(engine.findSponsorSkipTarget(5, segs), null);
  assert.strictEqual(engine.findSponsorSkipTarget(12, segs).end, 35);
  assert.strictEqual(engine.findSponsorSkipTarget(34.9, segs), null);
  assert.strictEqual(engine.findSponsorSkipTarget(125, segs).category, "outro");
});

test("extractVideoId handles watch, youtu.be, shorts, and music URLs", () => {
  assert.strictEqual(engine.extractVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ"), "dQw4w9WgXcQ");
  assert.strictEqual(engine.extractVideoId("https://youtu.be/dQw4w9WgXcQ?t=42"), "dQw4w9WgXcQ");
  assert.strictEqual(engine.extractVideoId("https://www.youtube.com/shorts/AbCdEf12345"), "AbCdEf12345");
  assert.strictEqual(engine.extractVideoId("https://music.youtube.com/watch?v=ZzYyXx98765&list=RD"), "ZzYyXx98765");
});

console.log(`ALL ${passed}/${passed} JS ENGINE TESTS PASSED`);
