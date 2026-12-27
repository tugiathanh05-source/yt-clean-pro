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

test("isCorsAudioSafe blocks cross-origin googlevideo WebAudio hijack while allowing same-origin and MSE blob", () => {
  assert.strictEqual(
    engine.isCorsAudioSafe("https://rr1---sn.googlevideo.com/videoplayback?id=abc", "https://m.youtube.com"),
    false
  );
  assert.strictEqual(
    engine.isCorsAudioSafe("blob:https://m.youtube.com/12345-6789", "https://m.youtube.com"),
    true
  );
  assert.strictEqual(
    engine.isCorsAudioSafe("", "https://m.youtube.com"),
    false
  );
});

test("shouldAutoUnmute fixes muted autoplay start unless user muted or ad is playing", () => {
  assert.strictEqual(engine.shouldAutoUnmute(true, false, 1.0, false), true);
  assert.strictEqual(engine.shouldAutoUnmute(true, true, 1.0, false), false);
  assert.strictEqual(engine.shouldAutoUnmute(true, false, 1.0, true), false);
  assert.strictEqual(engine.shouldAutoUnmute(false, false, 1.0, false), false);
  assert.strictEqual(engine.shouldAutoUnmute(true, false, 0.0, false), false);
});

test("pickNextVideoHref selects next distinct video instead of seeking current track", () => {
  const candidates = [
    "/watch?v=dQw4w9WgXcQ",
    "https://m.youtube.com/watch?v=nextSong999&list=RD",
    "/watch?v=other222222"
  ];
  assert.strictEqual(
    engine.pickNextVideoHref(candidates, "dQw4w9WgXcQ"),
    "https://m.youtube.com/watch?v=nextSong999&list=RD"
  );
  assert.strictEqual(engine.pickNextVideoHref(["/watch?v=dQw4w9WgXcQ"], "dQw4w9WgXcQ"), "");
});

test("background pause interception, external interrupt, and jumpAhead hooks are present", () => {
  assert.strictEqual(engineSource.includes("HTMLMediaElement.prototype.pause"), true);
  assert.strictEqual(engineSource.includes("setExternalInterrupt("), true);
  assert.strictEqual(engineSource.includes("shouldAllowAutoResume"), true);
  assert.strictEqual(engineSource.includes("jumpAhead()"), true);
  assert.strictEqual(engineSource.includes("setPlaybackQualityRange(\"tiny\""), true);
});

console.log(`ALL ${passed}/${passed} JS ENGINE TESTS PASSED`);
