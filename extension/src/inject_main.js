// Layer 2: Main-World JSON / Player Response Ad Pruner (document_start, world: "MAIN")
// Strips adPlacements, playerAds, adSlots, and adBreakHeartbeatParams before the player renders ads.
(function () {
  "use strict";

  const AD_KEYS = [
    "adPlacements",
    "playerAds",
    "adSlots",
    "adBreakHeartbeatParams"
  ];

  let enabled = true;
  window.addEventListener("ytclean:config", (ev) => {
    if (ev && ev.detail && typeof ev.detail.enabled === "boolean") {
      enabled = ev.detail.enabled;
    }
  });

  function emitBlocked(count) {
    if (count > 0) {
      try {
        window.dispatchEvent(new CustomEvent("ytclean:blocked", { detail: { count } }));
      } catch (_) {}
    }
  }

  function pruneAdFields(obj) {
    if (!enabled || !obj || typeof obj !== "object") return obj;
    let removed = 0;

    for (const key of AD_KEYS) {
      if (key in obj) {
        const val = obj[key];
        if (Array.isArray(val) && val.length > 0) {
          removed += val.length;
          obj[key] = [];
        } else if (val && typeof val === "object") {
          removed += 1;
          delete obj[key];
        }
      }
    }

    if (obj.playerResponse && typeof obj.playerResponse === "object") {
      pruneAdFields(obj.playerResponse);
    }

    if (removed > 0) emitBlocked(removed);
    return obj;
  }

  // 1. Intercept ytInitialPlayerResponse assignment cleanly
  let cachedPlayerResp = undefined;
  try {
    Object.defineProperty(window, "ytInitialPlayerResponse", {
      configurable: true,
      get() {
        return cachedPlayerResp;
      },
      set(val) {
        cachedPlayerResp = pruneAdFields(val);
      }
    });
  } catch (_) {}

  // 2. Wrap JSON.parse so player/next/browse API responses are pruned transparently
  const origParse = JSON.parse;
  JSON.parse = function (text, reviver) {
    const parsed = origParse.call(this, text, reviver);
    if (
      enabled &&
      parsed &&
      typeof parsed === "object" &&
      ("adPlacements" in parsed || "playerAds" in parsed || "adSlots" in parsed || "playerResponse" in parsed)
    ) {
      return pruneAdFields(parsed);
    }
    return parsed;
  };

  // 3. Wrap Response.prototype.json for modern fetch() calls
  if (typeof Response !== "undefined" && Response.prototype && Response.prototype.json) {
    const origJson = Response.prototype.json;
    Response.prototype.json = function () {
      return origJson.call(this).then((data) => {
        if (
          enabled &&
          data &&
          typeof data === "object" &&
          ("adPlacements" in data || "playerAds" in data || "adSlots" in data || "playerResponse" in data)
        ) {
          return pruneAdFields(data);
        }
        return data;
      });
    };
  }
})();
