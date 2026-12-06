// YT Clean Pro — Hardened 3-Layer In-Page Engine (Injected via Native Rust CDP before byte 0)
// Works on Chrome 137..158+, Edge, Brave — zero dependence on --load-extension!
(function () {
  "use strict";
  if (window.__YT_CLEAN_PRO_LOADED__) return;
  window.__YT_CLEAN_PRO_LOADED__ = true;

  // Only run on YouTube domains (never touch accounts.google.com login flow!)
  const host = (window.location && window.location.hostname || "").toLowerCase();
  const isYouTube =
    host === "youtube.com" ||
    host.endsWith(".youtube.com") ||
    host === "youtu.be";
  if (!isYouTube) return;

  const STORAGE_KEY = "__yt_clean_pro_settings_v1";
  const DEFAULT_SETTINGS = {
    enabled: true,
    sponsorBlock: true,
    antiPause: true,
    hideShorts: false,
    blockedCount: 0
  };

  function loadSettings() {
    try {
      const raw = window.localStorage.getItem(STORAGE_KEY);
      if (!raw) return { ...DEFAULT_SETTINGS };
      return { ...DEFAULT_SETTINGS, ...JSON.parse(raw) };
    } catch (_) {
      return { ...DEFAULT_SETTINGS };
    }
  }

  let settings = loadSettings();
  let saveTimer = null;
  function saveSettings(immediate) {
    if (immediate) {
      if (saveTimer) {
        clearTimeout(saveTimer);
        saveTimer = null;
      }
      try {
        window.localStorage.setItem(STORAGE_KEY, JSON.stringify(settings));
      } catch (_) {}
      return;
    }
    if (!saveTimer) {
      saveTimer = window.setTimeout(() => {
        saveTimer = null;
        try {
          window.localStorage.setItem(STORAGE_KEY, JSON.stringify(settings));
        } catch (_) {}
      }, 3000);
    }
  }

  function incrementBlocked(delta) {
    if (!delta || delta <= 0) return;
    settings.blockedCount = (settings.blockedCount || 0) + delta;
    saveSettings(false);
    const badgeEl = document.getElementById("ytclean-badge-count");
    if (badgeEl) badgeEl.textContent = String(settings.blockedCount);
  }

  // -------------------------------------------------------------------------
  // LAYER 2: Deep JSON / Player / InitialData Ad Pruner (runs at document_start)
  // -------------------------------------------------------------------------
  const AD_KEYS = [
    "adPlacements",
    "playerAds",
    "adSlots",
    "adBreakHeartbeatParams",
    "adSafetyReason"
  ];

  const FEED_AD_RENDERERS = new Set([
    "adSlotRenderer",
    "promotedSparklesWebRenderer",
    "promotedSparklesTextSearchRenderer",
    "inFeedAdLayoutRenderer",
    "displayAdRenderer",
    "bannerPromoRenderer",
    "mealbarPromoRenderer",
    "statementBannerRenderer"
  ]);

  function pruneFeedAds(node, depth) {
    if (!node || typeof node !== "object" || depth > 8) return 0;
    let removed = 0;
    if (Array.isArray(node)) {
      for (let i = node.length - 1; i >= 0; i--) {
        const item = node[i];
        if (item && typeof item === "object") {
          const keys = Object.keys(item);
          if (keys.some((k) => FEED_AD_RENDERERS.has(k))) {
            node.splice(i, 1);
            removed += 1;
            continue;
          }
          if (item.richItemRenderer && item.richItemRenderer.content) {
            const cKeys = Object.keys(item.richItemRenderer.content);
            if (cKeys.some((k) => FEED_AD_RENDERERS.has(k))) {
              node.splice(i, 1);
              removed += 1;
              continue;
            }
          }
          removed += pruneFeedAds(item, depth + 1);
        }
      }
      return removed;
    }

    for (const k of Object.keys(node)) {
      if (FEED_AD_RENDERERS.has(k)) {
        delete node[k];
        removed += 1;
      } else if (
        k === "contents" ||
        k === "items" ||
        k === "tabs" ||
        k === "tabRenderer" ||
        k === "content" ||
        k === "richGridRenderer" ||
        k === "sectionListRenderer" ||
        k === "itemSectionRenderer" ||
        k === "twoColumnBrowseResultsRenderer" ||
        k === "twoColumnWatchNextResults" ||
        k === "secondaryResults"
      ) {
        removed += pruneFeedAds(node[k], depth + 1);
      }
    }
    return removed;
  }

  function prunePlayerPayload(obj) {
    if (!settings.enabled || !obj || typeof obj !== "object") return obj;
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

    // Strip anti-adblock enforcement modal payloads if present
    if (
      obj.auxiliaryUi &&
      obj.auxiliaryUi.messageRenderers &&
      obj.auxiliaryUi.messageRenderers.enforcementMessageViewModel
    ) {
      delete obj.auxiliaryUi.messageRenderers.enforcementMessageViewModel;
      removed += 1;
    }

    if (obj.playerResponse && typeof obj.playerResponse === "object") {
      prunePlayerPayload(obj.playerResponse);
    }

    if (obj.contents && typeof obj.contents === "object") {
      removed += pruneFeedAds(obj.contents, 0);
    }

    if (removed > 0) incrementBlocked(removed);
    return obj;
  }

  // Hook ytInitialPlayerResponse
  let cachedPlayerResp = undefined;
  try {
    Object.defineProperty(window, "ytInitialPlayerResponse", {
      configurable: true,
      get() {
        return cachedPlayerResp;
      },
      set(val) {
        cachedPlayerResp = prunePlayerPayload(val);
      }
    });
  } catch (_) {}

  // Hook ytInitialData
  let cachedInitialData = undefined;
  try {
    Object.defineProperty(window, "ytInitialData", {
      configurable: true,
      get() {
        return cachedInitialData;
      },
      set(val) {
        cachedInitialData = prunePlayerPayload(val);
      }
    });
  } catch (_) {}

  // Hook JSON.parse
  const origParse = JSON.parse;
  JSON.parse = function (text, reviver) {
    const parsed = origParse.call(this, text, reviver);
    if (
      settings.enabled &&
      parsed &&
      typeof parsed === "object" &&
      ("adPlacements" in parsed ||
        "playerAds" in parsed ||
        "adSlots" in parsed ||
        "playerResponse" in parsed ||
        "contents" in parsed)
    ) {
      return prunePlayerPayload(parsed);
    }
    return parsed;
  };

  // Hook Response.prototype.json
  if (typeof Response !== "undefined" && Response.prototype && Response.prototype.json) {
    const origJson = Response.prototype.json;
    Response.prototype.json = function () {
      return origJson.call(this).then((data) => {
        if (
          settings.enabled &&
          data &&
          typeof data === "object" &&
          ("adPlacements" in data ||
            "playerAds" in data ||
            "adSlots" in data ||
            "playerResponse" in data ||
            "contents" in data)
        ) {
          return prunePlayerPayload(data);
        }
        return data;
      });
    };
  }

  // -------------------------------------------------------------------------
  // LAYER 3: Cosmetic CSS + SSAI Skipper + SponsorBlock + Anti-Pause + Floating UI
  // -------------------------------------------------------------------------
  const COSMETIC_CSS = `
    ytd-ad-slot-renderer,
    ytd-in-feed-ad-layout-renderer,
    ytd-banner-promo-renderer,
    ytd-promoted-sparkles-web-renderer,
    ytd-promoted-sparkles-text-search-renderer,
    ytd-display-ad-renderer,
    ytd-companion-slot-renderer,
    ytd-action-companion-ad-renderer,
    ytd-statement-banner-renderer,
    ytd-brand-video-singleton-renderer,
    ytd-primetime-promo-renderer,
    ytd-mealbar-promo-renderer,
    #player-ads,
    #masthead-ad,
    .ytp-ad-overlay-container,
    .ytp-ad-text-overlay,
    .ytp-ad-module .ytp-ad-image-overlay,
    .ytd-merch-shelf-renderer,
    ytd-enforcement-message-view-model {
      display: none !important;
    }
    html.ytclean-hide-shorts ytd-reel-shelf-renderer,
    html.ytclean-hide-shorts ytd-rich-section-renderer:has(ytd-rich-shelf-renderer[is-shorts]),
    html.ytclean-hide-shorts ytd-mini-guide-entry-renderer[aria-label="Shorts"],
    html.ytclean-hide-shorts ytd-guide-entry-renderer a[title="Shorts"] {
      display: none !important;
    }
    #ytclean-pill {
      position: fixed;
      left: 14px;
      bottom: 14px;
      z-index: 2147483640;
      font-family: "Segoe UI", system-ui, sans-serif;
      font-size: 12px;
      color: #f8fafc;
      user-select: none;
    }
    #ytclean-pill-btn {
      background: rgba(15, 23, 42, 0.88);
      border: 1px solid rgba(56, 189, 248, 0.55);
      color: #f8fafc;
      border-radius: 999px;
      padding: 6px 11px;
      cursor: pointer;
      font-weight: 700;
      font-size: 12px;
      display: inline-flex;
      align-items: center;
      gap: 6px;
      box-shadow: 0 4px 14px rgba(0,0,0,0.35);
      backdrop-filter: blur(6px);
    }
    #ytclean-pill-btn:hover { background: rgba(15, 23, 42, 0.98); }
    #ytclean-badge-count {
      background: #10b981;
      color: #052e16;
      border-radius: 999px;
      padding: 1px 7px;
      font-weight: 900;
      font-size: 11px;
    }
    #ytclean-panel {
      display: none;
      margin-bottom: 8px;
      width: 248px;
      background: #0f172a;
      border: 1px solid #334155;
      border-radius: 12px;
      padding: 12px;
      box-shadow: 0 10px 30px rgba(0,0,0,0.5);
    }
    #ytclean-panel.open { display: block; }
    .ytclean-row {
      display: flex;
      align-items: center;
      justify-content: space-between;
      padding: 6px 8px;
      margin-bottom: 6px;
      border-radius: 8px;
      background: #1e293b;
      cursor: pointer;
      font-size: 12px;
    }
    .ytclean-row input { accent-color: #10b981; width: 15px; height: 15px; cursor: pointer; }
  `;

  function ensureStyleAndUi() {
    if (!document.documentElement) return;
    document.documentElement.classList.toggle("ytclean-hide-shorts", Boolean(settings.hideShorts));

    if (!document.getElementById("ytclean-cosmetic-style")) {
      const style = document.createElement("style");
      style.id = "ytclean-cosmetic-style";
      style.textContent = COSMETIC_CSS;
      (document.head || document.documentElement).appendChild(style);
    }

    if (document.body && !document.getElementById("ytclean-pill")) {
      const wrap = document.createElement("div");
      wrap.id = "ytclean-pill";

      const panel = document.createElement("div");
      panel.id = "ytclean-panel";

      const heading = document.createElement("div");
      heading.style.cssText = "font-weight:800;color:#38bdf8;margin-bottom:8px;font-size:13px;";
      heading.textContent = "YT Clean Pro (Rust CDP)";
      panel.appendChild(heading);

      const rows = [
        ["ytc-enabled", "enabled", "Chặn quảng cáo 3 lớp"],
        ["ytc-sb", "sponsorBlock", "Bỏ qua nhà tài trợ"],
        ["ytc-ap", "antiPause", "Chống tự dừng nhạc"],
        ["ytc-shorts", "hideShorts", "Ẩn YouTube Shorts"]
      ];
      for (const [id, key, labelText] of rows) {
        const lbl = document.createElement("label");
        lbl.className = "ytclean-row";
        const span = document.createElement("span");
        span.textContent = labelText;
        const inp = document.createElement("input");
        inp.id = id;
        inp.type = "checkbox";
        inp.checked = Boolean(settings[key]);
        inp.addEventListener("change", () => {
          settings[key] = inp.checked;
          saveSettings(true);
          document.documentElement.classList.toggle("ytclean-hide-shorts", Boolean(settings.hideShorts));
        });
        lbl.appendChild(span);
        lbl.appendChild(inp);
        panel.appendChild(lbl);
      }

      const btn = document.createElement("button");
      btn.id = "ytclean-pill-btn";
      btn.type = "button";
      btn.title = "Cài đặt YT Clean Pro";

      const btnLabel = document.createElement("span");
      btnLabel.textContent = "YT Clean";
      const badge = document.createElement("span");
      badge.id = "ytclean-badge-count";
      badge.textContent = String(settings.blockedCount || 0);

      btn.appendChild(btnLabel);
      btn.appendChild(badge);
      btn.addEventListener("click", () => panel.classList.toggle("open"));

      wrap.appendChild(panel);
      wrap.appendChild(btn);
      document.body.appendChild(wrap);
    }
  }

  let activeVideoId = null;
  let sponsorSegments = [];
  let lastSkippedSegmentKey = null;
  let wasMutedBeforeAd = null;
  let prevPlaybackRate = 1;

  function getCurrentVideoId() {
    try {
      const url = new URL(window.location.href);
      if (url.pathname === "/watch") return url.searchParams.get("v");
      const m = url.pathname.match(/^\/shorts\/([A-Za-z0-9_-]{11})/);
      return m ? m[1] : null;
    } catch (_) {
      return null;
    }
  }

  async function fetchSponsorSegments(videoId) {
    sponsorSegments = [];
    lastSkippedSegmentKey = null;
    if (!videoId || !settings.sponsorBlock) return;
    try {
      const cats = encodeURIComponent(
        JSON.stringify(["sponsor", "selfpromo", "interaction", "intro", "outro"])
      );
      const res = await fetch(
        `https://sponsor.ajay.app/api/skipSegments?videoID=${encodeURIComponent(videoId)}&categories=${cats}`
      );
      if (!res.ok) return;
      const data = await res.json();
      if (Array.isArray(data)) {
        sponsorSegments = data
          .filter((s) => Array.isArray(s.segment) && s.segment.length === 2)
          .map((s) => ({
            start: Number(s.segment[0]),
            end: Number(s.segment[1]),
            category: s.category || "sponsor"
          }));
      }
    } catch (_) {}
  }

  function tick() {
    if (!document.getElementById("ytclean-pill")) {
      ensureStyleAndUi();
    }
    if (!settings.enabled) return;

    const vid = getCurrentVideoId();
    if (vid && vid !== activeVideoId) {
      activeVideoId = vid;
      void fetchSponsorSegments(vid);
    } else if (!vid) {
      activeVideoId = null;
      sponsorSegments = [];
    }

    const player = document.getElementById("movie_player");
    const video = document.querySelector("video.html5-main-video");

    const isAdShowing = Boolean(
      (player &&
        (player.classList.contains("ad-showing") ||
          player.classList.contains("ad-interrupting"))) ||
        document.querySelector(".ytp-ad-player-overlay, .ytp-ad-player-overlay-layout")
    );

    // Save CPU/RAM when window is hidden and no ad is playing
    if (document.hidden && !isAdShowing && !settings.antiPause) {
      return;
    }

    if (video && isAdShowing) {
      if (wasMutedBeforeAd === null) {
        wasMutedBeforeAd = video.muted;
        prevPlaybackRate = video.playbackRate || 1;
      }
      video.muted = true;
      try {
        video.playbackRate = 16;
      } catch (_) {}
      if (Number.isFinite(video.duration) && video.duration > 0.3 && video.currentTime < video.duration - 0.15) {
        try {
          video.currentTime = Math.max(0, video.duration - 0.08);
        } catch (_) {}
      }
      const skipSelectors = [
        ".ytp-skip-ad-button",
        ".ytp-ad-skip-button",
        ".ytp-ad-skip-button-modern",
        "button.ytp-ad-skip-button-modern",
        ".ytp-ad-skip-button-slot button"
      ];
      for (const sel of skipSelectors) {
        const btn = document.querySelector(sel);
        if (btn && btn.offsetParent !== null) {
          btn.click();
          incrementBlocked(1);
          break;
        }
      }
    } else if (video && wasMutedBeforeAd !== null) {
      video.muted = wasMutedBeforeAd;
      try {
        video.playbackRate = prevPlaybackRate || 1;
      } catch (_) {}
      wasMutedBeforeAd = null;
    }

    // Dismiss anti-adblock backdrop/dialog if any ever appears
    const enforcement = document.querySelector("ytd-enforcement-message-view-model");
    if (enforcement) {
      const dialog = enforcement.closest("tp-yt-paper-dialog");
      if (dialog) dialog.remove();
      const backdrop = document.querySelector("tp-yt-iron-overlay-backdrop");
      if (backdrop) backdrop.remove();
      if (video && video.paused) video.play().catch(() => {});
    }

    // SponsorBlock skip
    if (video && !isAdShowing && settings.sponsorBlock && sponsorSegments.length > 0) {
      const t = video.currentTime;
      for (const seg of sponsorSegments) {
        if (t >= seg.start && t < seg.end - 0.35) {
          const key = `${activeVideoId}:${seg.start.toFixed(1)}`;
          if (lastSkippedSegmentKey !== key) {
            lastSkippedSegmentKey = key;
            video.currentTime = seg.end;
            incrementBlocked(1);
          }
          break;
        }
      }
    }

    // Anti-Pause ("Continue watching?")
    if (settings.antiPause) {
      const confirmDialog = document.querySelector(
        "yt-confirm-dialog-renderer tp-yt-paper-button#confirm-button, yt-confirm-dialog-renderer yt-button-renderer#confirm-button button"
      );
      if (confirmDialog && confirmDialog.offsetParent !== null) {
        confirmDialog.click();
        if (video && video.paused) video.play().catch(() => {});
      }
    }
  }

  window.addEventListener("DOMContentLoaded", ensureStyleAndUi);
  window.addEventListener("yt-navigate-finish", tick);

  // Keep internal YouTube links inside the same App window (prevent spawning extra browser windows)
  document.addEventListener(
    "click",
    (ev) => {
      const a = ev.target && ev.target.closest ? ev.target.closest("a[href]") : null;
      if (!a) return;
      const href = a.getAttribute("href") || "";
      if (a.target === "_blank") {
        try {
          const u = new URL(href, window.location.origin);
          if (
            u.hostname === "www.youtube.com" ||
            u.hostname === "youtube.com" ||
            u.hostname === "m.youtube.com" ||
            u.hostname === "music.youtube.com"
          ) {
            a.removeAttribute("target");
          }
        } catch (_) {}
      }
    },
    true
  );

  window.setInterval(tick, 500);
})();
