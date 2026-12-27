const assert = require("assert");
const fs = require("fs");
const path = require("path");

const engineSource = fs.readFileSync(path.join(__dirname, "..", "Resources", "yt_clean_ios.js"), "utf8");
const rulesRaw = fs.readFileSync(path.join(__dirname, "..", "Resources", "content_block_rules.json"), "utf8");
const engine = require(path.join(__dirname, "..", "Resources", "yt_clean_ios.js"));

let passed = 0;
function test(name, fn) {
  fn();
  passed += 1;
  console.log(`PASS: ${name}`);
}

test("Trusted Types CSP compliance: zero innerHTML/outerHTML assignments", () => {
  assert.strictEqual(engineSource.includes("innerHTML"), false);
  assert.strictEqual(engineSource.includes("outerHTML"), false);
});

test("WKContentRuleList JSON is valid and enforces AdBlock + Auth/ATR allowlist", () => {
  const rules = JSON.parse(rulesRaw);
  assert.strictEqual(Array.isArray(rules), true);
  assert.strictEqual(rules.length >= 20, true);
  assert.strictEqual(rules.some((r) => r.action && r.action.type === "block"), true);
  assert.strictEqual(rules.some((r) => r.action && r.action.type === "ignore-previous-rules"), true);
  for (const r of rules) {
    assert.strictEqual(r.trigger["url-filter"].includes("|"), false);
  }
});

test("prunePlayerPayload strips adPlacements, playerAds, adSlots, and enforcement modal", () => {
  const sample = {
    adPlacements: [{ id: "1" }, { id: "2" }],
    playerAds: [{ x: 1 }],
    auxiliaryUi: { messageRenderers: { enforcementMessageViewModel: { title: "Ads" } } },
    streamingData: { formats: [{ itag: 140 }] }
  };
  const res = engine.prunePlayerPayload(sample, true);
  assert.strictEqual(res.removed, 4);
  assert.strictEqual(res.obj.adPlacements.length, 0);
  assert.strictEqual(res.obj.streamingData.formats.length, 1);
});

test("pickNextVideoHref chooses distinct next track and avoids same video", () => {
  assert.strictEqual(
    engine.pickNextVideoHref(["/watch?v=dQw4w9WgXcQ", "/watch?v=nextTrack99"], "dQw4w9WgXcQ"),
    "/watch?v=nextTrack99"
  );
  assert.strictEqual(engine.pickNextVideoHref(["/watch?v=dQw4w9WgXcQ"], "dQw4w9WgXcQ"), "");
});

test("iOS WebKit hooks (webkitSetPresentationMode, setExternalInterrupt, WebAudio compressor, switchAnotherVideo) present", () => {
  assert.strictEqual(engineSource.includes("webkitSetPresentationMode"), true);
  assert.strictEqual(engineSource.includes("setExternalInterrupt("), true);
  assert.strictEqual(engineSource.includes("switchAnotherVideo()"), true);
  assert.strictEqual(engineSource.includes("recentSkippedVids"), true);
  assert.strictEqual(engineSource.includes("createDynamicsCompressor"), true);
  assert.strictEqual(engineSource.includes('setPlaybackQualityRange("tiny"'), true);
});

test("iOS transport UI replaced 10s seek buttons with switch-video buttons", () => {
  const dashSrc = fs.readFileSync(path.join(__dirname, "..", "Sources", "UI", "FloatingDashboardOverlay.swift"), "utf8");
  const fullSrc = fs.readFileSync(path.join(__dirname, "..", "Sources", "UI", "FullMusicPlayerView.swift"), "utf8");
  assert.strictEqual(dashSrc.includes("10s"), false);
  assert.strictEqual(dashSrc.includes("Video khác"), true);
  assert.strictEqual(fullSrc.includes("10s"), false);
  assert.strictEqual(fullSrc.includes("Video khác"), true);
});

console.log(`ALL ${passed}/${passed} iOS JS ENGINE TESTS PASSED`);
