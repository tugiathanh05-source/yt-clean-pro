// YT Clean Pro — Hardened 3-Layer In-Page Engine + Floating Bubble Menu + Full YouTube Premium Web UI
// Injected via Native Rust CDP before byte 0 (zero innerHTML, strict Trusted Types CSP compliant)
(function () {
  "use strict";
  if (window.__YT_CLEAN_PRO_LOADED__) return;
  window.__YT_CLEAN_PRO_LOADED__ = true;

  // Only run on YouTube domains (never touch accounts.google.com login flow!)
  const host = ((window.location && window.location.hostname) || "").toLowerCase();
  const isYouTube =
    host === "youtube.com" ||
    host.endsWith(".youtube.com") ||
    host === "youtu.be";
  if (!isYouTube) return;

  const STORAGE_KEY = "__yt_clean_pro_settings_v2";
  const LEGACY_KEY = "__yt_clean_pro_settings_v1";
  const PROGRESS_KEY = "__yt_clean_pro_progress_v1";
  const QUEUE_KEY = "__yt_clean_pro_queue_v1";
  const BUBBLE_POS_KEY = "__yt_clean_pro_bubble_pos_v1";

  const DEFAULT_SETTINGS = {
    enabled: true,
    autoNext: true,
    sponsorBlock: true,
    antiPause: true,
    loopVideo: false,
    hideShorts: false,
    hideComments: false,
    focusMode: false,
    ambientMode: true,
    continueWatching: true,
    premiumUi: true,
    audioOnly: false,
    stableVolume: false,
    volumeBoost: 100,
    preferredQuality: "auto",
    speed: 1.0,
    blockedCount: 0
  };

  function safeLsGet(key) {
    try {
      return window.localStorage ? window.localStorage.getItem(key) : null;
    } catch (_) {
      return null;
    }
  }

  function safeLsSet(key, val) {
    try {
      if (window.localStorage) window.localStorage.setItem(key, val);
    } catch (_) {}
  }

  function loadSettings() {
    try {
      const raw = safeLsGet(STORAGE_KEY) || safeLsGet(LEGACY_KEY);
      if (!raw) return { ...DEFAULT_SETTINGS };
      return { ...DEFAULT_SETTINGS, ...JSON.parse(raw) };
    } catch (_) {
      return { ...DEFAULT_SETTINGS };
    }
  }

  function loadQueue() {
    try {
      const raw = safeLsGet(QUEUE_KEY);
      const parsed = raw ? JSON.parse(raw) : [];
      return Array.isArray(parsed) ? parsed : [];
    } catch (_) {
      return [];
    }
  }

  function saveQueue(list) {
    safeLsSet(QUEUE_KEY, JSON.stringify(Array.isArray(list) ? list : []));
  }

  function loadProgressMap() {
    try {
      const raw = safeLsGet(PROGRESS_KEY);
      const parsed = raw ? JSON.parse(raw) : {};
      return parsed && typeof parsed === "object" ? parsed : {};
    } catch (_) {
      return {};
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
      safeLsSet(STORAGE_KEY, JSON.stringify(settings));
      return;
    }
    if (!saveTimer) {
      saveTimer = window.setTimeout(() => {
        saveTimer = null;
        safeLsSet(STORAGE_KEY, JSON.stringify(settings));
      }, 2000);
    }
  }

  function formatCompactCount(n) {
    const v = Number(n || 0);
    if (v >= 1000000) return `${(v / 1000000).toFixed(1).replace(/\.0$/, "")}M`;
    if (v >= 10000) return `${Math.floor(v / 1000)}k`;
    return String(v);
  }

  function incrementBlocked(delta) {
    if (!delta || delta <= 0) return;
    settings.blockedCount = (settings.blockedCount || 0) + delta;
    saveSettings(false);
    const val = String(settings.blockedCount);
    const badgeEl = document.getElementById("ytclean-badge-count");
    if (badgeEl) badgeEl.textContent = formatCompactCount(settings.blockedCount);
    const hdrBadge = document.getElementById("ytclean-hdr-blocked");
    if (hdrBadge) hdrBadge.textContent = `${val} chặn`;
  }

  // Keep page active in background windows so YouTube Up-Next countdown & timers never freeze
  try {
    if (typeof document !== "undefined" && document.addEventListener) {
      const visProto =
        typeof Document !== "undefined" && Document.prototype ? Document.prototype : document;
      const origHiddenDesc = Object.getOwnPropertyDescriptor(visProto, "hidden");
      const origVisDesc = Object.getOwnPropertyDescriptor(visProto, "visibilityState");
      Object.defineProperty(visProto, "hidden", {
        configurable: true,
        get() {
          if (settings.antiPause || settings.autoNext) return false;
          return origHiddenDesc && origHiddenDesc.get ? origHiddenDesc.get.call(this) : false;
        }
      });
      Object.defineProperty(visProto, "visibilityState", {
        configurable: true,
        get() {
          if (settings.antiPause || settings.autoNext) return "visible";
          return origVisDesc && origVisDesc.get ? origVisDesc.get.call(this) : "visible";
        }
      });
      document.addEventListener(
        "visibilitychange",
        (ev) => {
          if (settings.antiPause || settings.autoNext) {
            ev.stopImmediatePropagation();
          }
        },
        true
      );
    }
  } catch (_) {}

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
    "statementBannerRenderer",
    "promotedVideoRenderer",
    "compactPromotedVideoRenderer"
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
  // LAYER 3: Full YouTube Premium OLED Web Theme + Draggable Floating Bubble UI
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
    yt-upsell-dialog-renderer,
    ytmusic-mealbar-promo-renderer,
    ytmusic-app-install-banner-renderer,
    ytd-popup-container tp-yt-paper-dialog:has(ytd-mealbar-promo-renderer),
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

    html.ytclean-hide-comments ytd-comments,
    html.ytclean-hide-comments #comments {
      display: none !important;
    }

    html.ytclean-focus-mode #secondary,
    html.ytclean-focus-mode #related,
    html.ytclean-focus-mode ytd-live-chat-frame {
      opacity: 0.14 !important;
      transition: opacity 0.25s ease;
    }
    html.ytclean-focus-mode #secondary:hover,
    html.ytclean-focus-mode #related:hover {
      opacity: 1 !important;
    }

    html.ytclean-audio-only ytd-watch-flexy video.html5-main-video,
    html.ytclean-audio-only #movie_player video {
      opacity: 0.03 !important;
      filter: brightness(0.15) !important;
    }

    /* YouTube Premium OLED Web Theme Redesign */
    html.ytclean-premium-ui {
      --ytc-bg: #08080a;
      --ytc-surface: rgba(20, 20, 24, 0.96);
      --ytc-card: rgba(30, 30, 36, 0.88);
      --ytc-border: rgba(255, 255, 255, 0.11);
      --ytc-crimson: #ff0033;
      --ytc-coral: #ff4e45;
      --yt-spec-base-background: #0a0a0c !important;
      --yt-spec-raised-background: #141418 !important;
    }
    html.ytclean-premium-ui[dark] body,
    html.ytclean-premium-ui[dark] ytd-app,
    html.ytclean-premium-ui[dark] ytd-watch-flexy {
      background-color: #08080a !important;
    }
    html.ytclean-premium-ui[dark] #masthead-container ytd-masthead {
      background: rgba(10, 10, 12, 0.86) !important;
      backdrop-filter: blur(24px) saturate(160%) !important;
      border-bottom: 1px solid rgba(255, 255, 255, 0.06) !important;
    }
    html.ytclean-premium-ui:not([dark]) #masthead-container ytd-masthead {
      background: rgba(255, 255, 255, 0.88) !important;
      backdrop-filter: blur(20px) saturate(160%) !important;
      border-bottom: 1px solid rgba(0, 0, 0, 0.07) !important;
    }
    html.ytclean-premium-ui::-webkit-scrollbar,
    html.ytclean-premium-ui body::-webkit-scrollbar {
      width: 8px;
      height: 8px;
    }
    html.ytclean-premium-ui::-webkit-scrollbar-thumb,
    html.ytclean-premium-ui body::-webkit-scrollbar-thumb {
      background: rgba(255, 255, 255, 0.22);
      border-radius: 999px;
    }
    html.ytclean-premium-ui ytd-watch-flexy #movie_player,
    html.ytclean-premium-ui #player-container-inner {
      border-radius: 14px !important;
      overflow: hidden !important;
    }
    html.ytclean-premium-ui ytd-rich-item-renderer #thumbnail,
    html.ytclean-premium-ui ytd-compact-video-renderer #thumbnail {
      border-radius: 12px !important;
      overflow: hidden !important;
      transition: transform 0.18s ease, box-shadow 0.18s ease;
    }
    html.ytclean-premium-ui ytd-rich-item-renderer:hover #thumbnail {
      transform: translateY(-2px);
      box-shadow: 0 10px 28px rgba(0, 0, 0, 0.55);
    }
    html.ytclean-ambient-mode ytd-watch-flexy #player-container-inner {
      box-shadow: 0 0 92px 12px rgba(255, 0, 51, 0.16), 0 18px 50px rgba(0, 0, 0, 0.78) !important;
      transition: box-shadow 0.45s ease;
    }
    html.ytclean-fullscreen #ytclean-floating-root {
      display: none !important;
    }

    /* Clean Masthead Back/Forward/Reload Buttons for --app windows */
    #ytclean-masthead-nav {
      display: inline-flex;
      align-items: center;
      gap: 5px;
      margin-left: 8px;
      margin-right: 6px;
    }
    .ytclean-hdr-navbtn {
      width: 32px;
      height: 32px;
      border-radius: 999px;
      border: 1px solid rgba(0, 0, 0, 0.16);
      background: rgba(0, 0, 0, 0.06);
      color: #0f0f0f;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      cursor: pointer;
      font-size: 14px;
      font-weight: 800;
      transition: background 0.15s ease, border-color 0.15s ease, transform 0.12s ease;
    }
    html[dark] .ytclean-hdr-navbtn {
      border-color: rgba(255, 255, 255, 0.16);
      background: rgba(255, 255, 255, 0.09);
      color: #f1f1f1;
    }
    .ytclean-hdr-navbtn:hover {
      background: rgba(255, 0, 51, 0.14);
      border-color: rgba(255, 0, 51, 0.65);
      transform: translateY(-1px);
    }
    html[dark] .ytclean-hdr-navbtn:hover {
      background: rgba(255, 255, 255, 0.2);
      border-color: rgba(255, 0, 51, 0.65);
    }

    /* Floating Draggable Bubble Launcher + Expandable Full Premium Dashboard */
    #ytclean-floating-root {
      position: fixed;
      right: 22px;
      bottom: 24px;
      z-index: 2147483642;
      font-family: "YouTube Sans", "Roboto", "Segoe UI", system-ui, -apple-system, sans-serif;
      color: #f1f1f1;
      user-select: none;
    }
    #ytclean-bubble {
      width: 56px;
      height: 56px;
      border-radius: 999px;
      border: 1.5px solid rgba(255, 255, 255, 0.24);
      background: radial-gradient(circle at 30% 25%, #ff2a55, #b80025 70%, #141418 100%);
      box-shadow: 0 10px 30px rgba(255, 0, 51, 0.36), 0 6px 18px rgba(0, 0, 0, 0.72);
      cursor: grab;
      display: flex;
      align-items: center;
      justify-content: center;
      position: relative;
      transition: transform 0.16s ease, box-shadow 0.2s ease, border-color 0.18s ease;
    }
    #ytclean-bubble:hover {
      transform: scale(1.06);
      border-color: rgba(255, 255, 255, 0.55);
      box-shadow: 0 14px 36px rgba(255, 0, 51, 0.52), 0 8px 22px rgba(0, 0, 0, 0.8);
    }
    #ytclean-bubble:active {
      cursor: grabbing;
      transform: scale(0.97);
    }
    #ytclean-bubble.open {
      background: linear-gradient(135deg, #27272e, #121216);
      border-color: rgba(255, 0, 51, 0.75);
      box-shadow: 0 10px 28px rgba(0, 0, 0, 0.85);
    }
    #ytclean-badge-count {
      position: absolute;
      top: -5px;
      right: -5px;
      min-width: 22px;
      height: 19px;
      padding: 0 5px;
      border-radius: 999px;
      background: #16a34a;
      color: #ffffff;
      border: 2px solid #0a0a0c;
      font-size: 10px;
      font-weight: 800;
      display: flex;
      align-items: center;
      justify-content: center;
      box-shadow: 0 2px 8px rgba(0, 0, 0, 0.65);
      pointer-events: none;
    }

    /* Full Web Dashboard Panel (expands cleanly next to the bubble) */
    #ytclean-panel {
      display: none;
      position: fixed;
      width: 386px;
      max-width: calc(100vw - 24px);
      max-height: 78vh;
      overflow: hidden;
      flex-direction: column;
      background: rgba(15, 15, 19, 0.96);
      border: 1px solid rgba(255, 255, 255, 0.14);
      border-radius: 20px;
      box-shadow: 0 24px 64px rgba(0, 0, 0, 0.86), 0 0 0 1px rgba(255, 0, 51, 0.14);
      backdrop-filter: blur(26px) saturate(180%);
      z-index: 2147483641;
    }
    #ytclean-panel.open {
      display: flex;
    }
    .ytc-panel-top {
      padding: 12px 14px 10px;
      background: linear-gradient(180deg, rgba(255, 0, 51, 0.14), rgba(20, 20, 24, 0));
      border-bottom: 1px solid rgba(255, 255, 255, 0.08);
    }
    .ytc-hdr-row {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      margin-bottom: 9px;
    }
    .ytc-brand-wrap {
      display: flex;
      align-items: center;
      gap: 8px;
    }
    .ytc-brand-pill {
      background: linear-gradient(135deg, #ff0033, #ff4e45);
      border-radius: 7px;
      width: 26px;
      height: 19px;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      box-shadow: 0 2px 10px rgba(255, 0, 51, 0.45);
    }
    .ytc-brand-name {
      font-size: 13.5px;
      font-weight: 800;
      color: #ffffff;
      letter-spacing: -0.2px;
    }
    .ytc-hdr-actions {
      display: flex;
      align-items: center;
      gap: 6px;
    }
    #ytclean-hdr-blocked {
      font-size: 10.5px;
      font-weight: 800;
      color: #4ade80;
      background: rgba(22, 163, 74, 0.18);
      border: 1px solid rgba(74, 222, 128, 0.35);
      padding: 2px 8px;
      border-radius: 999px;
    }
    .ytc-close-btn {
      width: 26px;
      height: 26px;
      border-radius: 999px;
      border: 1px solid rgba(255, 255, 255, 0.14);
      background: rgba(255, 255, 255, 0.08);
      color: #f1f1f1;
      font-size: 12px;
      font-weight: 700;
      cursor: pointer;
    }
    .ytc-close-btn:hover { background: rgba(255, 0, 51, 0.35); }

    .ytc-nav-strip {
      display: flex;
      align-items: center;
      gap: 5px;
      margin-bottom: 9px;
    }
    .ytc-nav-btn {
      flex: 1;
      height: 28px;
      border-radius: 999px;
      border: 1px solid rgba(255, 255, 255, 0.1);
      background: rgba(255, 255, 255, 0.06);
      color: #f1f1f1;
      font-size: 11.5px;
      font-weight: 700;
      cursor: pointer;
    }
    .ytc-nav-btn:hover {
      background: rgba(255, 255, 255, 0.14);
      border-color: rgba(255, 0, 51, 0.55);
    }

    /* 4-Tab Bar inside Dashboard */
    .ytc-tabs {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 5px;
      background: rgba(0, 0, 0, 0.36);
      padding: 4px;
      border-radius: 12px;
      border: 1px solid rgba(255, 255, 255, 0.07);
    }
    .ytc-tab-btn {
      border: none;
      background: transparent;
      color: #9ca3af;
      font-size: 11px;
      font-weight: 700;
      padding: 6px 4px;
      border-radius: 8px;
      cursor: pointer;
      transition: background 0.15s ease, color 0.15s ease;
    }
    .ytc-tab-btn.active {
      background: #27272f;
      color: #ffffff;
      box-shadow: 0 2px 8px rgba(0, 0, 0, 0.45);
    }

    .ytc-panel-body {
      padding: 12px 14px 14px;
      overflow-y: auto;
      max-height: calc(78vh - 135px);
    }
    .ytc-panel-body::-webkit-scrollbar { width: 5px; }
    .ytc-panel-body::-webkit-scrollbar-thumb {
      background: rgba(255, 255, 255, 0.18);
      border-radius: 999px;
    }
    .ytc-tab-pane { display: none; }
    .ytc-tab-pane.active { display: block; }

    /* Now Playing Card */
    .ytc-np-card {
      background: #1a1a20;
      border: 1px solid rgba(255, 255, 255, 0.09);
      border-radius: 14px;
      padding: 10px;
      margin-bottom: 10px;
    }
    .ytc-np-row {
      display: flex;
      align-items: center;
      gap: 10px;
      margin-bottom: 8px;
    }
    .ytc-np-thumb {
      width: 56px;
      height: 42px;
      border-radius: 8px;
      object-fit: cover;
      background: #0f0f12;
      flex-shrink: 0;
    }
    .ytc-np-meta { min-width: 0; flex: 1; }
    .ytc-np-title {
      font-size: 12.5px;
      font-weight: 800;
      color: #ffffff;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .ytc-np-sub {
      font-size: 11px;
      color: #a1a1aa;
      margin-top: 2px;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .ytc-np-prog-track {
      height: 3px;
      width: 100%;
      border-radius: 999px;
      background: rgba(255, 255, 255, 0.12);
      overflow: hidden;
      margin-bottom: 8px;
    }
    .ytc-np-prog-fill {
      height: 100%;
      width: 0%;
      background: linear-gradient(90deg, #ff0033, #ff4e45);
      transition: width 0.35s linear;
    }

    .ytc-grid-4 {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 6px;
      margin-bottom: 8px;
    }
    .ytc-qbtn {
      background: #222229;
      border: 1px solid rgba(255, 255, 255, 0.09);
      color: #f1f1f1;
      border-radius: 10px;
      padding: 7px 4px;
      font-size: 11px;
      font-weight: 700;
      cursor: pointer;
      text-align: center;
      transition: background 0.14s ease, border-color 0.14s ease;
    }
    .ytc-qbtn:hover { background: #2e2e38; }
    .ytc-qbtn.active {
      background: rgba(255, 0, 51, 0.22);
      border-color: #ff4e45;
      color: #ffffff;
    }

    .ytc-sec-lbl {
      font-size: 10.5px;
      font-weight: 800;
      color: #a1a1aa;
      text-transform: uppercase;
      letter-spacing: 0.6px;
      margin: 8px 0 5px;
    }
    .ytc-pills {
      display: flex;
      gap: 5px;
      margin-bottom: 8px;
    }
    .ytc-pill-btn {
      flex: 1;
      background: #1a1a20;
      border: 1px solid rgba(255, 255, 255, 0.08);
      color: #a1a1aa;
      border-radius: 8px;
      padding: 5px 0;
      font-size: 11px;
      font-weight: 700;
      cursor: pointer;
    }
    .ytc-pill-btn.active {
      background: #f1f1f1;
      color: #09090b;
      border-color: #ffffff;
    }

    .ytc-slider-row {
      display: flex;
      align-items: center;
      gap: 10px;
      background: #1a1a20;
      border: 1px solid rgba(255, 255, 255, 0.07);
      border-radius: 10px;
      padding: 7px 10px;
      margin-bottom: 8px;
      font-size: 11.5px;
    }
    .ytc-slider-row input[type="range"] {
      flex: 1;
      accent-color: #ff0033;
      cursor: pointer;
    }

    .ytclean-row {
      display: flex;
      align-items: center;
      justify-content: space-between;
      padding: 8px 10px;
      margin-bottom: 6px;
      border-radius: 10px;
      background: #1b1b21;
      border: 1px solid rgba(255, 255, 255, 0.06);
      cursor: pointer;
      font-size: 12px;
      color: #e5e5e5;
    }
    .ytclean-row:hover { background: #24242c; }
    .ytclean-row input {
      accent-color: #ff0033;
      width: 15px;
      height: 15px;
      cursor: pointer;
    }

    .ytc-list-item {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      background: #1b1b21;
      border: 1px solid rgba(255, 255, 255, 0.07);
      border-radius: 10px;
      padding: 8px 10px;
      margin-bottom: 6px;
    }
    .ytc-list-item-main {
      min-width: 0;
      flex: 1;
      cursor: pointer;
    }
    .ytc-list-item-title {
      font-size: 12px;
      font-weight: 700;
      color: #f4f4f5;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .ytc-list-item-sub {
      font-size: 10.5px;
      color: #a1a1aa;
      margin-top: 2px;
    }
    .ytc-mini-icon-btn {
      width: 24px;
      height: 24px;
      border-radius: 7px;
      border: 1px solid rgba(255, 255, 255, 0.1);
      background: #272730;
      color: #f1f1f1;
      font-size: 11px;
      font-weight: 700;
      cursor: pointer;
      flex-shrink: 0;
    }
    .ytc-mini-icon-btn:hover { background: #ff0033; border-color: #ff4e45; }

    .ytc-lyric-line {
      font-size: 12.5px;
      color: #9ca3af;
      padding: 5px 8px;
      border-radius: 8px;
      cursor: pointer;
      transition: background 0.15s ease, color 0.15s ease;
    }
    .ytc-lyric-line:hover { background: rgba(255, 255, 255, 0.06); }
    .ytc-lyric-line.active {
      color: #ffffff;
      font-weight: 800;
      font-size: 13.5px;
      background: rgba(255, 0, 51, 0.18);
      border-left: 3px solid #ff0033;
    }

    #ytclean-toast {
      position: fixed;
      top: 20px;
      right: 20px;
      z-index: 2147483645;
      background: rgba(15, 15, 19, 0.95);
      border: 1px solid rgba(255, 0, 51, 0.6);
      color: #ffffff;
      padding: 9px 15px;
      border-radius: 999px;
      font-family: "YouTube Sans", "Roboto", "Segoe UI", system-ui, sans-serif;
      font-size: 12px;
      font-weight: 700;
      box-shadow: 0 10px 28px rgba(0, 0, 0, 0.72);
      opacity: 0;
      pointer-events: none;
      transition: opacity 0.2s ease;
    }
    #ytclean-toast.show { opacity: 1; }
  `;

  let toastTimer = null;
  function showToast(msg) {
    if (!document.body) return;
    let toast = document.getElementById("ytclean-toast");
    if (!toast) {
      toast = document.createElement("div");
      toast.id = "ytclean-toast";
      document.body.appendChild(toast);
    }
    toast.textContent = msg;
    toast.classList.add("show");
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = window.setTimeout(() => {
      toast.classList.remove("show");
    }, 2400);
  }

  function createPlaySvg(size) {
    try {
      const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
      svg.setAttribute("viewBox", "0 0 24 24");
      svg.setAttribute("width", String(size));
      svg.setAttribute("height", String(size));
      const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
      path.setAttribute("fill", "#ffffff");
      path.setAttribute("d", "M8 5v14l11-7z");
      svg.appendChild(path);
      return svg;
    } catch (_) {
      const fallback = document.createElement("span");
      fallback.textContent = "▶";
      return fallback;
    }
  }

  function getPlayerElement() {
    return (
      document.getElementById("movie_player") ||
      (document.querySelector && document.querySelector("#movie_player, .html5-video-player"))
    );
  }

  function getVideoElement() {
    const mp = getPlayerElement();
    return (
      (document.querySelector && document.querySelector("video.html5-main-video")) ||
      (mp && mp.querySelector ? mp.querySelector("video") : null) ||
      (document.querySelector && document.querySelector("video"))
    );
  }

  function applyRootClasses() {
    if (!document.documentElement || !document.documentElement.classList) return;
    document.documentElement.classList.toggle("ytclean-hide-shorts", Boolean(settings.hideShorts));
    document.documentElement.classList.toggle("ytclean-hide-comments", Boolean(settings.hideComments));
    document.documentElement.classList.toggle("ytclean-focus-mode", Boolean(settings.focusMode));
    document.documentElement.classList.toggle("ytclean-ambient-mode", Boolean(settings.ambientMode));
    document.documentElement.classList.toggle("ytclean-premium-ui", Boolean(settings.premiumUi));
    document.documentElement.classList.toggle("ytclean-audio-only", Boolean(settings.audioOnly));
    document.documentElement.classList.toggle("ytclean-fullscreen", Boolean(document.fullscreenElement));
  }

  function goBackSafe() {
    if (window.history && window.history.length > 1) {
      window.history.back();
    } else {
      window.location.href = host === "music.youtube.com" ? "https://music.youtube.com/" : "https://www.youtube.com/";
    }
  }

  function ensureMastheadNav() {
    if (!document.querySelector || document.getElementById("ytclean-masthead-nav")) return;
    const anchorTarget =
      document.querySelector("ytd-masthead #start") ||
      document.querySelector("ytmusic-nav-bar .left-content");
    if (!anchorTarget || !anchorTarget.parentNode) return;

    const nav = document.createElement("div");
    nav.id = "ytclean-masthead-nav";

    const addBtn = (text, title, handler) => {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "ytclean-hdr-navbtn";
      b.textContent = text;
      b.title = title;
      b.addEventListener("click", handler);
      nav.appendChild(b);
    };

    addBtn("←", "Quay lại trang trước (Alt+←)", goBackSafe);
    addBtn("→", "Đi tới trang sau (Alt+→)", () => window.history && window.history.forward());
    addBtn("↻", "Tải lại trang", () => window.location.reload());
    addBtn("♫", "Mở YouTube Music", () => { window.location.href = "https://music.youtube.com/"; });

    if (anchorTarget.nextSibling) {
      anchorTarget.parentNode.insertBefore(nav, anchorTarget.nextSibling);
    } else {
      anchorTarget.parentNode.appendChild(nav);
    }
  }

  function readWatchMetadata() {
    let title = "";
    let channel = "";
    if (document.querySelector) {
      const h1 =
        document.querySelector("ytmusic-player-bar .title") ||
        document.querySelector("h1.ytd-watch-metadata yt-formatted-string") ||
        document.querySelector("h1.ytd-watch-metadata");
      if (h1 && h1.textContent) title = h1.textContent.trim();
      const ch =
        document.querySelector("ytmusic-player-bar .byline") ||
        document.querySelector("ytd-watch-metadata #channel-name a") ||
        document.querySelector("#channel-name a");
      if (ch && ch.textContent) channel = ch.textContent.trim().split("•")[0].trim();
    }
    if (!title) {
      title = (document.title || "YT Clean Pro").replace(/\s*[-\|]\s*YouTube(\s+Music)?.*$/i, "").trim();
    }
    return { title: title || "YT Clean Pro", channel: channel || "YouTube" };
  }

  function formatSec(sec) {
    if (!Number.isFinite(sec) || sec <= 0) return "00:00";
    const m = Math.floor(sec / 60);
    const s = Math.floor(sec % 60);
    return `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
  }

  let loopA = null;
  let loopB = null;
  let sleepEndAt = 0;

  // WebAudio Gain + Stable Volume Limiter (strictly CORS-safe on blob:/same-origin streams)
  let webAudioCtx = null;
  let webAudioSrc = null;
  let webAudioGain = null;
  let webAudioComp = null;
  let webAudioEl = null;

  function isCorsSafeForWebAudio(video) {
    if (!video) return false;
    const src = video.currentSrc || video.src || "";
    if (!src) return false;
    if (src.startsWith("blob:") || src.startsWith("data:")) return true;
    try {
      return new URL(src, window.location.origin).origin === window.location.origin;
    } catch (_) {
      return false;
    }
  }

  function applyAudioEnhancement(video) {
    if (!video) return;
    const boostPct = Number(settings.volumeBoost || 100);
    const needsGraph = settings.stableVolume || boostPct > 102;
    if (!needsGraph && !webAudioGain) return;
    if (!isCorsSafeForWebAudio(video)) return;

    try {
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      if (!webAudioCtx) webAudioCtx = new AC();
      if (webAudioCtx.state === "suspended") webAudioCtx.resume().catch(() => {});
      if (webAudioEl !== video) {
        webAudioSrc = webAudioCtx.createMediaElementSource(video);
        webAudioGain = webAudioCtx.createGain();
        webAudioComp = webAudioCtx.createDynamicsCompressor();
        webAudioSrc.connect(webAudioGain);
        webAudioGain.connect(webAudioComp);
        webAudioComp.connect(webAudioCtx.destination);
        webAudioEl = video;
      }
      if (webAudioGain) {
        webAudioGain.gain.value = Math.max(0.5, Math.min(2.0, boostPct / 100));
      }
      if (webAudioComp) {
        if (settings.stableVolume) {
          webAudioComp.threshold.value = -20;
          webAudioComp.knee.value = 18;
          webAudioComp.ratio.value = 6;
          webAudioComp.attack.value = 0.005;
          webAudioComp.release.value = 0.18;
        } else {
          webAudioComp.threshold.value = 0;
          webAudioComp.ratio.value = 1;
        }
      }
    } catch (_) {}
  }

  // Synced LRC Lyrics state for Web Dashboard
  let lrcVideoId = "";
  let lrcLines = [];
  let lrcPlain = "";
  let lrcStatusMsg = "Mở một bài hát hoặc video để xem lời đồng bộ.";
  let lrcLastActiveIdx = -1;

  function cleanTitleForLrc(raw) {
    return String(raw || "")
      .replace(/\([^)]*(Official|Video|Audio|MV|Lyric|4K|HD|Remaster|Remix)[^)]*\)/gi, "")
      .replace(/\[[^\]]*(Official|Video|Audio|MV|Lyric|4K|HD)[^\]]*\]/gi, "")
      .replace(/\s*[|•]\s*.*$/g, "")
      .trim();
  }

  function parseLrc(lrcText) {
    const out = [];
    const rx = /\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]\s*(.*)/;
    for (const line of String(lrcText || "").split(/\r?\n/)) {
      const m = line.match(rx);
      if (!m) continue;
      const sec = Number(m[1]) * 60 + Number(m[2]) + (m[3] ? Number(m[3].padEnd(3, "0")) / 1000 : 0);
      const txt = (m[4] || "").trim();
      if (txt) out.push({ sec, txt });
    }
    out.sort((a, b) => a.sec - b.sec);
    return out;
  }

  async function fetchWebLyrics(vid) {
    if (!vid || lrcVideoId === vid) return;
    lrcVideoId = vid;
    lrcLines = [];
    lrcPlain = "";
    lrcLastActiveIdx = -1;
    lrcStatusMsg = "Đang tìm lời bài hát đồng bộ (lrclib.net)...";
    renderLyricsTab();

    const meta = readWatchMetadata();
    const tName = cleanTitleForLrc(meta.title);
    const aName = cleanTitleForLrc(meta.channel);
    if (!tName || typeof fetch !== "function") {
      lrcStatusMsg = "Chưa sẵn sàng tải lời bài hát.";
      renderLyricsTab();
      return;
    }

    try {
      const url = `https://lrclib.net/api/get?track_name=${encodeURIComponent(tName)}&artist_name=${encodeURIComponent(aName)}`;
      const res = await fetch(url);
      if (lrcVideoId !== vid) return;
      if (!res.ok) {
        lrcStatusMsg = "Bài này chưa có bản LRC trên lrclib.net — bạn có thể mở tìm kiếm bên dưới.";
      } else {
        const data = await res.json();
        if (data && data.syncedLyrics) lrcLines = parseLrc(data.syncedLyrics);
        if (data && data.plainLyrics) lrcPlain = String(data.plainLyrics);
        if (lrcLines.length === 0 && !lrcPlain) {
          lrcStatusMsg = "Chưa tìm thấy lời khớp chính xác cho video này.";
        }
      }
    } catch (_) {
      lrcStatusMsg = "Trình duyệt chặn tải API ngoài hoặc mất mạng — dùng nút tìm kiếm bên dưới.";
    }
    renderLyricsTab();
  }

  let activeTabName = "controls";

  function clearNode(node) {
    while (node && node.firstChild) node.removeChild(node.firstChild);
  }

  function renderQueueTab() {
    const pane = document.getElementById("ytc-pane-queue");
    if (!pane) return;
    clearNode(pane);

    const addBtn = document.createElement("button");
    addBtn.type = "button";
    addBtn.className = "ytc-qbtn active";
    addBtn.style.width = "100%";
    addBtn.style.padding = "9px";
    addBtn.style.marginBottom = "10px";
    addBtn.textContent = "+ Thêm video đang phát vào Hàng chờ";
    addBtn.addEventListener("click", () => {
      const vid = getCurrentVideoId();
      if (!vid) {
        showToast("Hãy mở một video để thêm vào hàng chờ");
        return;
      }
      const meta = readWatchMetadata();
      const q = loadQueue();
      q.push({ vid, title: meta.title, channel: meta.channel, url: `https://www.youtube.com/watch?v=${vid}` });
      saveQueue(q);
      renderQueueTab();
      showToast(`Đã thêm vào Hàng chờ (${q.length} bài)`);
    });
    pane.appendChild(addBtn);

    const lblQ = document.createElement("div");
    lblQ.className = "ytc-sec-lbl";
    const queue = loadQueue();
    lblQ.textContent = `Hàng chờ phát tiếp (${queue.length})`;
    pane.appendChild(lblQ);

    if (queue.length === 0) {
      const empty = document.createElement("div");
      empty.className = "ytc-list-item";
      empty.textContent = "Hàng chờ trống — khi có danh sách, Auto-Next sẽ phát theo thứ tự ưu tiên.";
      empty.style.fontSize = "11.5px";
      empty.style.color = "#9ca3af";
      pane.appendChild(empty);
    } else {
      queue.forEach((item, idx) => {
        const row = document.createElement("div");
        row.className = "ytc-list-item";

        const main = document.createElement("div");
        main.className = "ytc-list-item-main";
        const t = document.createElement("div");
        t.className = "ytc-list-item-title";
        t.textContent = `${idx + 1}. ${item.title || item.vid}`;
        const sub = document.createElement("div");
        sub.className = "ytc-list-item-sub";
        sub.textContent = item.channel || "YouTube";
        main.appendChild(t);
        main.appendChild(sub);
        main.addEventListener("click", () => {
          window.location.href = item.url;
        });
        row.appendChild(main);

        if (idx > 0) {
          const up = document.createElement("button");
          up.type = "button";
          up.className = "ytc-mini-icon-btn";
          up.textContent = "↑";
          up.addEventListener("click", () => {
            const arr = loadQueue();
            const tmp = arr[idx];
            arr[idx] = arr[idx - 1];
            arr[idx - 1] = tmp;
            saveQueue(arr);
            renderQueueTab();
          });
          row.appendChild(up);
        }

        const del = document.createElement("button");
        del.type = "button";
        del.className = "ytc-mini-icon-btn";
        del.textContent = "✕";
        del.addEventListener("click", () => {
          const arr = loadQueue();
          arr.splice(idx, 1);
          saveQueue(arr);
          renderQueueTab();
        });
        row.appendChild(del);
        pane.appendChild(row);
      });
    }

    const lblHist = document.createElement("div");
    lblHist.className = "ytc-sec-lbl";
    lblHist.textContent = "Đã xem gần đây (Continue Watching)";
    pane.appendChild(lblHist);

    const progMap = loadProgressMap();
    const recent = Object.entries(progMap)
      .sort((a, b) => ((b[1] && b[1].u) || 0) - ((a[1] && a[1].u) || 0))
      .slice(0, 8);
    if (recent.length === 0) {
      const emptyH = document.createElement("div");
      emptyH.className = "ytc-list-item";
      emptyH.textContent = "Chưa có video nào được lưu mốc xem dở (> 60 giây).";
      emptyH.style.fontSize = "11.5px";
      emptyH.style.color = "#9ca3af";
      pane.appendChild(emptyH);
    } else {
      for (const [vid, info] of recent) {
        const row = document.createElement("div");
        row.className = "ytc-list-item";
        const main = document.createElement("div");
        main.className = "ytc-list-item-main";
        const t = document.createElement("div");
        t.className = "ytc-list-item-title";
        t.textContent = (info && info.title) || `Video ${vid}`;
        const sub = document.createElement("div");
        sub.className = "ytc-list-item-sub";
        sub.textContent = `Tiếp tục từ ${formatSec(info && info.t ? info.t : 0)}`;
        main.appendChild(t);
        main.appendChild(sub);
        main.addEventListener("click", () => {
          window.location.href = `https://www.youtube.com/watch?v=${vid}&t=${Math.floor(info.t || 0)}s`;
        });
        row.appendChild(main);
        pane.appendChild(row);
      }
    }
  }

  function renderLyricsTab() {
    const pane = document.getElementById("ytc-pane-lyrics");
    if (!pane) return;
    clearNode(pane);

    const curVid = getCurrentVideoId();
    if (curVid && lrcVideoId !== curVid) {
      void fetchWebLyrics(curVid);
    }

    const meta = readWatchMetadata();
    const hdr = document.createElement("div");
    hdr.className = "ytc-np-card";
    const t = document.createElement("div");
    t.className = "ytc-np-title";
    t.textContent = meta.title;
    const s = document.createElement("div");
    s.className = "ytc-np-sub";
    s.textContent = `Nghệ sĩ / Kênh: ${meta.channel}`;
    hdr.appendChild(t);
    hdr.appendChild(s);
    pane.appendChild(hdr);

    if (lrcLines.length > 0) {
      const box = document.createElement("div");
      box.id = "ytc-lyrics-lines";
      lrcLines.forEach((line, idx) => {
        const div = document.createElement("div");
        div.className = "ytc-lyric-line";
        div.dataset.idx = String(idx);
        div.textContent = line.txt;
        div.addEventListener("click", () => {
          const v = getVideoElement();
          if (v) v.currentTime = line.sec;
        });
        box.appendChild(div);
      });
      pane.appendChild(box);
      updateLyricHighlight();
    } else if (lrcPlain) {
      const pre = document.createElement("div");
      pre.style.fontSize = "12px";
      pre.style.lineHeight = "1.55";
      pre.style.whiteSpace = "pre-wrap";
      pre.style.color = "#e5e5e5";
      pre.textContent = lrcPlain;
      pane.appendChild(pre);
    } else {
      const msg = document.createElement("div");
      msg.className = "ytc-list-item";
      msg.style.fontSize = "12px";
      msg.style.color = "#a1a1aa";
      msg.textContent = lrcStatusMsg;
      pane.appendChild(msg);
    }

    const searchBtn = document.createElement("button");
    searchBtn.type = "button";
    searchBtn.className = "ytc-qbtn";
    searchBtn.style.width = "100%";
    searchBtn.style.marginTop = "8px";
    searchBtn.textContent = "Tìm kiếm Lyrics trên YouTube";
    searchBtn.addEventListener("click", () => {
      window.location.href = `https://www.youtube.com/results?search_query=${encodeURIComponent(meta.title + " lyrics")}`;
    });
    pane.appendChild(searchBtn);
  }

  function updateLyricHighlight() {
    if (activeTabName !== "lyrics" || lrcLines.length === 0) return;
    const v = getVideoElement();
    if (!v) return;
    const cur = (v.currentTime || 0) + 0.25;
    let activeIdx = -1;
    for (let i = 0; i < lrcLines.length; i++) {
      if (lrcLines[i].sec <= cur) activeIdx = i;
      else break;
    }
    if (activeIdx === lrcLastActiveIdx) return;
    lrcLastActiveIdx = activeIdx;
    const box = document.getElementById("ytc-lyrics-lines");
    if (!box || !box.children) return;
    for (let i = 0; i < box.children.length; i++) {
      box.children[i].classList.toggle("active", i === activeIdx);
    }
  }

  function positionPanelNearBubble(bubble, panel) {
    if (!bubble || !panel) return;
    const rect = bubble.getBoundingClientRect();
    const vw = window.innerWidth || 1280;
    const vh = window.innerHeight || 720;
    const panelW = Math.min(386, vw - 24);
    const panelH = Math.min(Math.floor(vh * 0.78), 580);

    let left = rect.right - panelW;
    if (left < 12) left = Math.min(rect.left, vw - panelW - 12);
    left = Math.max(12, Math.min(vw - panelW - 12, left));

    let top = rect.top - panelH - 12;
    if (top < 12) {
      top = Math.min(vh - panelH - 12, rect.bottom + 12);
    }
    top = Math.max(12, top);

    panel.style.left = `${Math.round(left)}px`;
    panel.style.top = `${Math.round(top)}px`;
  }

  function updateNowPlayingCard() {
    const titleEl = document.getElementById("ytc-np-title");
    const subEl = document.getElementById("ytc-np-sub");
    const thumbEl = document.getElementById("ytc-np-thumb");
    const fillEl = document.getElementById("ytc-np-prog-fill");
    const ppBtn = document.getElementById("ytc-np-pp");
    if (!titleEl) return;

    const meta = readWatchMetadata();
    const vid = getCurrentVideoId();
    const v = getVideoElement();

    titleEl.textContent = meta.title;
    const curStr = v ? formatSec(v.currentTime) : "00:00";
    const durStr = v && Number.isFinite(v.duration) ? formatSec(v.duration) : "00:00";
    subEl.textContent = `${meta.channel} · ${curStr} / ${durStr}`;

    if (thumbEl && vid && thumbEl.dataset.vid !== vid) {
      thumbEl.dataset.vid = vid;
      thumbEl.src = `https://i.ytimg.com/vi/${vid}/mqdefault.jpg`;
    }
    if (fillEl && v && Number.isFinite(v.duration) && v.duration > 0) {
      const pct = Math.max(0, Math.min(100, (v.currentTime / v.duration) * 100));
      fillEl.style.width = `${pct.toFixed(1)}%`;
    }
    if (ppBtn && v) {
      ppBtn.textContent = v.paused ? "▶ Phát" : "⏸ Dừng";
    }
  }

  function makeBubbleDraggable(root, bubble, panel) {
    try {
      const saved = JSON.parse(safeLsGet(BUBBLE_POS_KEY) || "null");
      if (saved && typeof saved.right === "number" && typeof saved.bottom === "number") {
        root.style.right = `${Math.max(12, Math.min((window.innerWidth || 1200) - 70, saved.right))}px`;
        root.style.bottom = `${Math.max(12, Math.min((window.innerHeight || 700) - 70, saved.bottom))}px`;
      }
    } catch (_) {}

    let dragging = false;
    let moved = false;
    let startX = 0;
    let startY = 0;
    let startRight = 22;
    let startBottom = 24;

    bubble.addEventListener("pointerdown", (ev) => {
      if (ev.button !== 0 && ev.pointerType === "mouse") return;
      dragging = true;
      moved = false;
      startX = ev.clientX;
      startY = ev.clientY;
      const rect = root.getBoundingClientRect();
      startRight = (window.innerWidth || 1280) - rect.right;
      startBottom = (window.innerHeight || 720) - rect.bottom;
      if (bubble.setPointerCapture) {
        try { bubble.setPointerCapture(ev.pointerId); } catch (_) {}
      }
    });

    window.addEventListener("pointermove", (ev) => {
      if (!dragging) return;
      const dx = ev.clientX - startX;
      const dy = ev.clientY - startY;
      if (Math.abs(dx) > 5 || Math.abs(dy) > 5) moved = true;
      if (!moved) return;
      const vw = window.innerWidth || 1280;
      const vh = window.innerHeight || 720;
      const newRight = Math.max(10, Math.min(vw - 66, startRight - dx));
      const newBottom = Math.max(10, Math.min(vh - 66, startBottom - dy));
      root.style.right = `${Math.round(newRight)}px`;
      root.style.bottom = `${Math.round(newBottom)}px`;
      if (panel.classList.contains("open")) {
        positionPanelNearBubble(bubble, panel);
      }
    });

    window.addEventListener("pointerup", () => {
      if (!dragging) return;
      dragging = false;
      if (moved) {
        // Snap horizontally to nearest edge for clean floating orb UX
        const rect = root.getBoundingClientRect();
        const vw = window.innerWidth || 1280;
        const centerX = rect.left + rect.width / 2;
        const snappedRight = centerX > vw / 2 ? 20 : vw - rect.width - 20;
        root.style.right = `${Math.max(12, Math.round(snappedRight))}px`;
        const finalRight = parseFloat(root.style.right) || 20;
        const finalBottom = parseFloat(root.style.bottom) || 24;
        safeLsSet(BUBBLE_POS_KEY, JSON.stringify({ right: finalRight, bottom: finalBottom }));
        if (panel.classList.contains("open")) positionPanelNearBubble(bubble, panel);
      } else {
        const willOpen = !panel.classList.contains("open");
        panel.classList.toggle("open", willOpen);
        bubble.classList.toggle("open", willOpen);
        if (willOpen) {
          positionPanelNearBubble(bubble, panel);
          updateNowPlayingCard();
          if (activeTabName === "queue") renderQueueTab();
          if (activeTabName === "lyrics") renderLyricsTab();
        }
      }
    });
  }

  function ensureStyleAndUi() {
    if (!document.documentElement) return;
    applyRootClasses();

    if (!document.getElementById("ytclean-cosmetic-style") && document.createElement) {
      const style = document.createElement("style");
      style.id = "ytclean-cosmetic-style";
      style.textContent = COSMETIC_CSS;
      (document.head || document.documentElement).appendChild(style);
    }

    ensureMastheadNav();

    if (document.body && !document.getElementById("ytclean-floating-root")) {
      const root = document.createElement("div");
      root.id = "ytclean-floating-root";

      // 1. Expandable Full Web Dashboard Panel (hidden until Bubble tapped)
      const panel = document.createElement("div");
      panel.id = "ytclean-panel";

      const panelTop = document.createElement("div");
      panelTop.className = "ytc-panel-top";

      const hdrRow = document.createElement("div");
      hdrRow.className = "ytc-hdr-row";
      const brandWrap = document.createElement("div");
      brandWrap.className = "ytc-brand-wrap";
      const brandPill = document.createElement("span");
      brandPill.className = "ytc-brand-pill";
      brandPill.appendChild(createPlaySvg(11));
      const brandName = document.createElement("span");
      brandName.className = "ytc-brand-name";
      brandName.textContent = "YT Clean Premium";
      brandWrap.appendChild(brandPill);
      brandWrap.appendChild(brandName);

      const hdrActions = document.createElement("div");
      hdrActions.className = "ytc-hdr-actions";
      const hdrBlocked = document.createElement("span");
      hdrBlocked.id = "ytclean-hdr-blocked";
      hdrBlocked.textContent = `${settings.blockedCount || 0} chặn`;
      const closeBtn = document.createElement("button");
      closeBtn.type = "button";
      closeBtn.className = "ytc-close-btn";
      closeBtn.textContent = "✕";
      closeBtn.addEventListener("click", () => {
        panel.classList.remove("open");
        bubble.classList.remove("open");
      });
      hdrActions.appendChild(hdrBlocked);
      hdrActions.appendChild(closeBtn);
      hdrRow.appendChild(brandWrap);
      hdrRow.appendChild(hdrActions);
      panelTop.appendChild(hdrRow);

      // Quick Navigation Strip (for Chrome --app windows)
      const navStrip = document.createElement("div");
      navStrip.className = "ytc-nav-strip";
      const addStripNav = (label, onClick) => {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "ytc-nav-btn";
        b.textContent = label;
        b.addEventListener("click", onClick);
        navStrip.appendChild(b);
      };
      addStripNav("← Lùi", goBackSafe);
      addStripNav("→ Tiến", () => window.history && window.history.forward());
      addStripNav("↻ Tải lại", () => window.location.reload());
      addStripNav("⌂ Home", () => { window.location.href = "https://www.youtube.com/"; });
      addStripNav("♫ Music", () => { window.location.href = "https://music.youtube.com/"; });
      panelTop.appendChild(navStrip);

      // 4-Tab Segmented Switcher
      const tabsBar = document.createElement("div");
      tabsBar.className = "ytc-tabs";
      const tabDefs = [
        ["controls", "Điều khiển"],
        ["queue", "Hàng chờ"],
        ["lyrics", "Lời bài hát"],
        ["settings", "Cài đặt"]
      ];
      const tabButtons = {};
      const tabPanes = {};

      const panelBody = document.createElement("div");
      panelBody.className = "ytc-panel-body";

      const switchPanelTab = (name) => {
        activeTabName = name;
        for (const [k] of tabDefs) {
          tabButtons[k].classList.toggle("active", k === name);
          tabPanes[k].classList.toggle("active", k === name);
        }
        if (name === "queue") renderQueueTab();
        if (name === "lyrics") renderLyricsTab();
      };

      for (const [key, label] of tabDefs) {
        const tb = document.createElement("button");
        tb.type = "button";
        tb.className = "ytc-tab-btn" + (key === "controls" ? " active" : "");
        tb.textContent = label;
        tb.addEventListener("click", () => switchPanelTab(key));
        tabButtons[key] = tb;
        tabsBar.appendChild(tb);

        const pane = document.createElement("div");
        pane.id = `ytc-pane-${key}`;
        pane.className = "ytc-tab-pane" + (key === "controls" ? " active" : "");
        tabPanes[key] = pane;
        panelBody.appendChild(pane);
      }

      panelTop.appendChild(tabsBar);
      panel.appendChild(panelTop);
      panel.appendChild(panelBody);

      // --- PANE 1: CONTROLS STUDIO ---
      const ctrlPane = tabPanes.controls;
      const npCard = document.createElement("div");
      npCard.className = "ytc-np-card";

      const npRow = document.createElement("div");
      npRow.className = "ytc-np-row";
      const npThumb = document.createElement("img");
      npThumb.id = "ytc-np-thumb";
      npThumb.className = "ytc-np-thumb";
      npThumb.alt = "";
      const npMeta = document.createElement("div");
      npMeta.className = "ytc-np-meta";
      const npTitle = document.createElement("div");
      npTitle.id = "ytc-np-title";
      npTitle.className = "ytc-np-title";
      npTitle.textContent = "YT Clean Premium";
      const npSub = document.createElement("div");
      npSub.id = "ytc-np-sub";
      npSub.className = "ytc-np-sub";
      npSub.textContent = "Sẵn sàng phát";
      npMeta.appendChild(npTitle);
      npMeta.appendChild(npSub);
      npRow.appendChild(npThumb);
      npRow.appendChild(npMeta);
      npCard.appendChild(npRow);

      const progTrack = document.createElement("div");
      progTrack.className = "ytc-np-prog-track";
      const progFill = document.createElement("div");
      progFill.id = "ytc-np-prog-fill";
      progFill.className = "ytc-np-prog-fill";
      progTrack.appendChild(progFill);
      npCard.appendChild(progTrack);

      const npGrid = document.createElement("div");
      npGrid.className = "ytc-grid-4";
      npGrid.style.marginBottom = "0";
      const addCtrlBtn = (id, label, onClick) => {
        const b = document.createElement("button");
        b.type = "button";
        if (id) b.id = id;
        b.className = "ytc-qbtn";
        b.textContent = label;
        b.addEventListener("click", onClick);
        npGrid.appendChild(b);
        return b;
      };
      addCtrlBtn(null, "|◀ Trước", () => {
        const pb = document.querySelector && (document.querySelector("ytmusic-player-bar .previous-button") || document.querySelector(".ytp-prev-button"));
        const mp = getPlayerElement();
        if (pb && pb.getAttribute("aria-disabled") !== "true") pb.click();
        else if (mp && typeof mp.previousVideo === "function") { try { mp.previousVideo(); } catch (_) {} }
        else if (window.history && window.history.length > 1) window.history.back();
      });
      addCtrlBtn("ytc-np-pp", "▶ Phát", () => {
        const v = getVideoElement();
        if (v) {
          if (v.paused) v.play().catch(() => {});
          else v.pause();
        }
      });
      addCtrlBtn(null, "Video khác", () => {
        const cur = getCurrentVideoId() || "";
        const nodes = document.querySelectorAll ? document.querySelectorAll('ytd-compact-video-renderer a[href*="/watch?v="], ytm-compact-video-renderer a[href*="/watch?v="], ytd-rich-item-renderer a[href*="/watch?v="], a[href*="/watch?v="]') : [];
        for (let i = 0; i < nodes.length; i++) {
          const href = nodes[i].getAttribute && (nodes[i].getAttribute("href") || nodes[i].href);
          if (href && href.includes("/watch?v=") && (!cur || !href.includes("v=" + cur))) {
            nodes[i].click();
            return;
          }
        }
        advanceToNextVideo(true);
      });
      addCtrlBtn(null, "Tiếp ▶|", () => advanceToNextVideo(true));
      npCard.appendChild(npGrid);
      ctrlPane.appendChild(npCard);

      // Action Grid 1 (Jump Ahead, PiP, Theater, Audio-Only)
      const g1 = document.createElement("div");
      g1.className = "ytc-grid-4";
      const makeGridBtn = (grid, label, activeInit, onClick) => {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "ytc-qbtn" + (activeInit ? " active" : "");
        b.textContent = label;
        b.addEventListener("click", () => onClick(b));
        grid.appendChild(b);
        return b;
      };
      makeGridBtn(g1, "⚡ Điểm hay", false, () => jumpAheadNow());
      makeGridBtn(g1, "PiP nổi", false, async () => {
        const v = getVideoElement();
        if (!v) return;
        try {
          if (document.pictureInPictureElement) await document.exitPictureInPicture();
          else if (v.requestPictureInPicture) await v.requestPictureInPicture();
        } catch (_) {}
      });
      makeGridBtn(g1, "Rạp phim", false, () => {
        const sizeBtn = document.querySelector(".ytp-size-button");
        if (sizeBtn) sizeBtn.click();
      });
      makeGridBtn(g1, "Chỉ Audio", Boolean(settings.audioOnly), (b) => {
        settings.audioOnly = !settings.audioOnly;
        b.classList.toggle("active", settings.audioOnly);
        saveSettings(true);
        applyRootClasses();
        showToast(settings.audioOnly ? "Đã ẩn hình (Chỉ nghe Audio)" : "Đã bật lại Video");
      });
      ctrlPane.appendChild(g1);

      // Action Grid 2 (A-B Loop, Sleep Timer, Copy Link @sec, Snapshot PNG)
      const g2 = document.createElement("div");
      g2.className = "ytc-grid-4";
      makeGridBtn(g2, "Lặp A–B", false, (btnAB) => {
        const v = getVideoElement();
        if (!v) return;
        if (loopA === null) {
          loopA = v.currentTime;
          loopB = null;
          btnAB.classList.add("active");
          btnAB.textContent = "Đặt B";
          showToast(`Đã đặt điểm A (${Math.floor(loopA)}s)`);
        } else if (loopB === null) {
          if (v.currentTime > loopA + 0.5) {
            loopB = v.currentTime;
            btnAB.textContent = "Xóa A-B";
            showToast(`Đang lặp A–B (${Math.floor(loopA)}s–${Math.floor(loopB)}s)`);
          } else {
            showToast("Điểm B phải lớn hơn điểm A");
          }
        } else {
          loopA = null;
          loopB = null;
          btnAB.classList.remove("active");
          btnAB.textContent = "Lặp A–B";
          showToast("Đã tắt Lặp A–B");
        }
      });
      makeGridBtn(g2, "Hẹn 30p", false, (btnSleep) => {
        if (sleepEndAt === 0) {
          sleepEndAt = Date.now() + 30 * 60 * 1000;
          btnSleep.classList.add("active");
          btnSleep.textContent = "Hủy hẹn";
          showToast("Hẹn giờ: tự dừng sau 30 phút");
        } else {
          sleepEndAt = 0;
          btnSleep.classList.remove("active");
          btnSleep.textContent = "Hẹn 30p";
          showToast("Đã tắt hẹn giờ");
        }
      });
      makeGridBtn(g2, "Copy Link", false, async () => {
        const v = getVideoElement();
        const vid = getCurrentVideoId();
        const sec = v ? Math.floor(v.currentTime || 0) : 0;
        const shareUrl = vid ? `https://youtu.be/${vid}?t=${sec}` : window.location.href;
        try {
          if (navigator.clipboard && navigator.clipboard.writeText) {
            await navigator.clipboard.writeText(shareUrl);
            showToast(`Đã sao chép link tại ${sec}s`);
          }
        } catch (_) {}
      });
      makeGridBtn(g2, "Chụp ảnh", false, () => {
        const v = getVideoElement();
        if (!v || !v.videoWidth || !v.videoHeight) return;
        try {
          const c = document.createElement("canvas");
          c.width = v.videoWidth;
          c.height = v.videoHeight;
          c.getContext("2d").drawImage(v, 0, 0, c.width, c.height);
          const a = document.createElement("a");
          a.href = c.toDataURL("image/png");
          a.download = `ytclean-${getCurrentVideoId() || "frame"}.png`;
          a.click();
          showToast("Đã tải ảnh khung hình sạch (PNG)");
        } catch (_) {
          showToast("Không thể chụp khung hình video này");
        }
      });
      ctrlPane.appendChild(g2);

      // Speed Selector
      const spLbl = document.createElement("div");
      spLbl.className = "ytc-sec-lbl";
      spLbl.textContent = "Tốc độ phát";
      ctrlPane.appendChild(spLbl);

      const speedBar = document.createElement("div");
      speedBar.className = "ytc-pills";
      const speeds = [0.75, 1.0, 1.25, 1.5, 2.0, 2.5];
      const speedButtons = [];
      for (const sp of speeds) {
        const sb = document.createElement("button");
        sb.type = "button";
        sb.className = "ytc-pill-btn" + (Math.abs((settings.speed || 1) - sp) < 0.01 ? " active" : "");
        sb.textContent = `${sp}x`;
        sb.addEventListener("click", () => {
          settings.speed = sp;
          saveSettings(true);
          for (const item of speedButtons) item.classList.toggle("active", item === sb);
          const v = getVideoElement();
          if (v && !isPlayerAdActive(getPlayerElement())) {
            try { v.playbackRate = sp; } catch (_) {}
          }
        });
        speedButtons.push(sb);
        speedBar.appendChild(sb);
      }
      ctrlPane.appendChild(speedBar);

      // Quality Selector
      const qLbl = document.createElement("div");
      qLbl.className = "ytc-sec-lbl";
      qLbl.textContent = "Chất lượng ưu tiên";
      ctrlPane.appendChild(qLbl);

      const qBar = document.createElement("div");
      qBar.className = "ytc-pills";
      const quals = [
        ["auto", "Tự động"],
        ["hd1080", "1080p"],
        ["hd720", "720p"],
        ["large", "480p"]
      ];
      const qButtons = [];
      for (const [qCode, qLabel] of quals) {
        const qb = document.createElement("button");
        qb.type = "button";
        qb.className = "ytc-pill-btn" + ((settings.preferredQuality || "auto") === qCode ? " active" : "");
        qb.textContent = qLabel;
        qb.addEventListener("click", () => {
          settings.preferredQuality = qCode;
          saveSettings(true);
          for (const item of qButtons) item.classList.toggle("active", item === qb);
          applyPreferredQuality();
          showToast(`Chất lượng ưu tiên: ${qLabel}`);
        });
        qButtons.push(qb);
        qBar.appendChild(qb);
      }
      ctrlPane.appendChild(qBar);

      // Audio Boost + Stable Volume Slider
      const volRow = document.createElement("div");
      volRow.className = "ytc-slider-row";
      const volLbl = document.createElement("span");
      volLbl.textContent = `Âm lượng ${settings.volumeBoost || 100}%`;
      volLbl.style.minWidth = "86px";
      volLbl.style.fontWeight = "700";
      const volRange = document.createElement("input");
      volRange.type = "range";
      volRange.min = "50";
      volRange.max = "200";
      volRange.step = "10";
      volRange.value = String(settings.volumeBoost || 100);
      volRange.addEventListener("input", () => {
        settings.volumeBoost = Number(volRange.value) || 100;
        volLbl.textContent = `Âm lượng ${settings.volumeBoost}%`;
        applyAudioEnhancement(getVideoElement());
      });
      volRange.addEventListener("change", () => saveSettings(true));
      volRow.appendChild(volLbl);
      volRow.appendChild(volRange);
      ctrlPane.appendChild(volRow);

      // --- PANE 4: SETTINGS ---
      const setPane = tabPanes.settings;
      const rows = [
        ["ytc-autonext", "autoNext", "Tự chuyển video khi phát hết"],
        ["ytc-enabled", "enabled", "Chặn quảng cáo 3 lớp"],
        ["ytc-sb", "sponsorBlock", "Bỏ qua nhà tài trợ (SponsorBlock)"],
        ["ytc-ap", "antiPause", "Chống tự dừng (Anti-Pause)"],
        ["ytc-stable", "stableVolume", "Cân bằng âm lượng (Stable Volume)"],
        ["ytc-loop", "loopVideo", "Lặp lại video hiện tại"],
        ["ytc-shorts", "hideShorts", "Ẩn YouTube Shorts"],
        ["ytc-comments", "hideComments", "Ẩn khu vực Bình luận"],
        ["ytc-focus", "focusMode", "Chế độ Rạp tập trung"],
        ["ytc-ambient", "ambientMode", "Ánh sáng xung quanh (Ambient Mode)"],
        ["ytc-resume", "continueWatching", "Tự nhớ mốc xem tiếp"],
        ["ytc-pui", "premiumUi", "Giao diện Premium OLED"]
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
          if (key === "loopVideo") {
            const v = getVideoElement();
            if (v) v.loop = inp.checked;
          }
          if (key === "stableVolume") {
            applyAudioEnhancement(getVideoElement());
          }
          saveSettings(true);
          applyRootClasses();
        });
        lbl.appendChild(span);
        lbl.appendChild(inp);
        setPane.appendChild(lbl);
      }

      const resetBtn = document.createElement("button");
      resetBtn.type = "button";
      resetBtn.className = "ytc-qbtn";
      resetBtn.style.width = "100%";
      resetBtn.style.marginTop = "4px";
      resetBtn.textContent = "Đặt lại bộ đếm quảng cáo";
      resetBtn.addEventListener("click", () => {
        settings.blockedCount = 0;
        saveSettings(true);
        const badgeEl = document.getElementById("ytclean-badge-count");
        if (badgeEl) badgeEl.textContent = "0";
        hdrBlocked.textContent = "0 chặn";
        showToast("Đã đặt lại bộ đếm");
      });
      setPane.appendChild(resetBtn);

      // 2. Draggable Floating Bubble Orb
      const bubble = document.createElement("button");
      bubble.id = "ytclean-bubble";
      bubble.type = "button";
      bubble.title = "Bấm để mở YT Clean Premium (Kéo để di chuyển)";
      bubble.appendChild(createPlaySvg(22));

      const badge = document.createElement("span");
      badge.id = "ytclean-badge-count";
      badge.textContent = formatCompactCount(settings.blockedCount || 0);
      bubble.appendChild(badge);

      root.appendChild(panel);
      root.appendChild(bubble);
      document.body.appendChild(root);

      makeBubbleDraggable(root, bubble, panel);
    }
  }

  let activeVideoId = null;
  let videoChangedAt = 0;
  let observedPlaybackForVid = null;
  let lastResumedVideoId = null;
  let lastProgressSaveAt = 0;
  let sponsorSegments = [];
  let lastSkippedSegmentKey = null;
  let wasMutedBeforeAd = null;
  let prevPlaybackRate = 1;
  let lastAdvanceAt = 0;
  let lastAdvancedVideoId = null;
  let endedDetectedAt = 0;
  let appliedQualityForVid = null;

  function jumpAheadNow() {
    const v = getVideoElement();
    if (!v || !Number.isFinite(v.duration) || v.duration <= 0) return false;
    const hl = sponsorSegments.find((s) => s.category === "poi_highlight");
    let targetSec = hl && Number.isFinite(hl.start) ? hl.start : null;
    if (targetSec === null && document.querySelector) {
      const pathEl = document.querySelector(".ytp-heat-map-path");
      const dAttr = pathEl ? pathEl.getAttribute("d") : "";
      const nums = dAttr ? dAttr.match(/-?\d+(?:\.\d+)?/g) : null;
      if (nums && nums.length >= 4) {
        let bestX = 0;
        let bestY = 1e9;
        for (let i = 0; i + 1 < nums.length; i += 2) {
          const x = Number(nums[i]);
          const y = Number(nums[i + 1]);
          if (y < bestY && x >= 0 && x <= 1000) {
            bestY = y;
            bestX = x;
          }
        }
        if (bestX > 0) targetSec = (bestX / 1000) * v.duration;
      }
    }
    if (targetSec === null) targetSec = Math.min(v.duration - 2, (v.currentTime || 0) + 15);
    v.currentTime = Math.max(0, Math.min(v.duration - 1, targetSec));
    showToast(`⚡ Điểm hay → ${formatSec(v.currentTime)}`);
    return true;
  }

  function isPlayerAdActive(player) {
    return Boolean(
      (player &&
        player.classList &&
        (player.classList.contains("ad-showing") ||
          player.classList.contains("ad-interrupting"))) ||
        (document.querySelector &&
          document.querySelector(".ytp-ad-player-overlay, .ytp-ad-player-overlay-layout"))
    );
  }

  function isVisibleElement(el) {
    if (!el) return false;
    try {
      if (el.offsetParent !== null) return true;
      if (typeof window.getComputedStyle === "function") {
        const cs = window.getComputedStyle(el);
        return cs.display !== "none" && cs.visibility !== "hidden" && Number(cs.opacity || 1) > 0;
      }
    } catch (_) {}
    return false;
  }

  function getCurrentVideoId() {
    try {
      const mp = getPlayerElement();
      if (mp && typeof mp.getVideoData === "function") {
        const vd = mp.getVideoData();
        if (vd && vd.video_id) return String(vd.video_id);
      }
      const url = new URL(window.location.href);
      if (url.pathname === "/watch") return url.searchParams.get("v");
      const m = url.pathname.match(/^\/(?:shorts|live|embed)\/([A-Za-z0-9_-]{11})/);
      return m ? m[1] : null;
    } catch (_) {
      return null;
    }
  }

  function applyPreferredQuality() {
    const q = settings.preferredQuality;
    if (!q || q === "auto") return;
    const mp = getPlayerElement();
    if (mp && typeof mp.setPlaybackQualityRange === "function") {
      try {
        mp.setPlaybackQualityRange("tiny", q);
        if (typeof mp.setPlaybackQuality === "function") mp.setPlaybackQuality(q);
      } catch (_) {}
    }
  }

  function ensureNativeAutoplayEnabled() {
    if (!settings.autoNext || settings.loopVideo) return;
    try {
      const path = (window.location && window.location.pathname) || "";
      if (path.startsWith("/shorts/")) return;
      const mp = getPlayerElement();
      if (mp && typeof mp.setAutonav === "function") {
        mp.setAutonav(true);
      }
      if (document.querySelector) {
        const toggle = document.querySelector('.ytp-autonav-toggle-button[aria-checked="false"]');
        if (isVisibleElement(toggle)) {
          toggle.click();
        }
      }
    } catch (_) {}
  }

  function advanceToNextVideo(forceManual) {
    if (!forceManual && (!settings.autoNext || settings.loopVideo)) return false;
    const now = Date.now();
    const vid = getCurrentVideoId() || activeVideoId || "unknown";
    if (!forceManual) {
      if (observedPlaybackForVid !== vid) return false;
      if (now - lastAdvanceAt < 4000) return false;
      if (lastAdvancedVideoId === vid && now - lastAdvanceAt < 15000) return false;
    }

    // Check Local Queue first if user queued multiple tracks
    const queue = loadQueue();
    if (queue.length > 0) {
      const qIdx = queue.findIndex((it) => it && it.vid === vid);
      if (qIdx >= 0 && qIdx + 1 < queue.length) {
        const nextItem = queue[qIdx + 1];
        if (nextItem && nextItem.url) {
          lastAdvanceAt = now;
          lastAdvancedVideoId = vid;
          endedDetectedAt = 0;
          showToast(`Hàng chờ tiếp: ${nextItem.title || nextItem.vid}`);
          window.location.href = nextItem.url;
          return true;
        }
      }
    }

    const mp = getPlayerElement();
    const upSelectors = [
      ".ytp-autonav-endscreen-upnext-play-button",
      "a.ytp-autonav-endscreen-upnext-button"
    ];
    for (const sel of upSelectors) {
      const upBtn = document.querySelector && document.querySelector(sel);
      if (isVisibleElement(upBtn)) {
        lastAdvanceAt = now;
        lastAdvancedVideoId = vid;
        endedDetectedAt = 0;
        showToast("Đang chuyển video tiếp theo...");
        upBtn.click();
        return true;
      }
    }

    if (mp && typeof mp.nextVideo === "function") {
      try {
        lastAdvanceAt = now;
        lastAdvancedVideoId = vid;
        endedDetectedAt = 0;
        showToast("Đang chuyển video tiếp theo...");
        mp.nextVideo();
        return true;
      } catch (_) {}
    }

    const nextSelectors = [
      "ytmusic-player-bar .next-button",
      "tp-yt-paper-icon-button.next-button",
      'a.ytp-next-button:not([aria-disabled="true"])',
      ".ytp-next-button"
    ];
    for (const sel of nextSelectors) {
      const btn = document.querySelector && document.querySelector(sel);
      if (btn && btn.getAttribute("aria-disabled") !== "true") {
        lastAdvanceAt = now;
        lastAdvancedVideoId = vid;
        endedDetectedAt = 0;
        showToast("Đang chuyển video tiếp theo...");
        btn.click();
        return true;
      }
    }

    if (document.querySelector) {
      const nextLink =
        document.querySelector('ytd-playlist-panel-video-renderer[selected] + ytd-playlist-panel-video-renderer a#thumbnail[href*="/watch?v="]') ||
        document.querySelector('ytd-compact-video-renderer a#thumbnail[href*="/watch?v="]') ||
        document.querySelector('yt-lockup-view-model a[href*="/watch?v="]');
      if (nextLink && typeof nextLink.click === "function") {
        lastAdvanceAt = now;
        lastAdvancedVideoId = vid;
        endedDetectedAt = 0;
        showToast("Đang chuyển video tiếp theo...");
        nextLink.click();
        return true;
      }
    }

    return false;
  }

  function bindVideoEvents(video) {
    if (!video || video.__ytcBound) return;
    video.__ytcBound = true;
    try {
      video.addEventListener("ended", () => {
        if (settings.loopVideo) {
          video.currentTime = 0;
          video.play().catch(() => {});
          return;
        }
        const vid = getCurrentVideoId() || activeVideoId;
        const mp = getPlayerElement();
        if (
          !isPlayerAdActive(mp) &&
          settings.autoNext &&
          vid &&
          observedPlaybackForVid === vid &&
          Date.now() - videoChangedAt > 2000
        ) {
          endedDetectedAt = Date.now();
          window.setTimeout(() => {
            if (getCurrentVideoId() === vid && video.ended) {
              advanceToNextVideo(false);
            }
          }, 1200);
        }
      });
    } catch (_) {}
  }

  async function fetchSponsorSegments(videoId) {
    sponsorSegments = [];
    lastSkippedSegmentKey = null;
    if (!videoId || !settings.sponsorBlock || typeof fetch !== "function") return;
    try {
      const cats = encodeURIComponent(
        JSON.stringify(["sponsor", "selfpromo", "interaction", "intro", "outro", "poi_highlight"])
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

  function handleSponsorSegments(video, isAdShowing) {
    if (!video || isAdShowing || !settings.sponsorBlock || sponsorSegments.length === 0) return false;
    if (video.paused || video.ended) return false;
    const t = video.currentTime;
    const dur = Number.isFinite(video.duration) ? video.duration : 0;
    for (const seg of sponsorSegments) {
      if (seg.category === "poi_highlight") continue;
      if (t >= seg.start && t < seg.end - 0.35) {
        const key = `${activeVideoId}:${seg.start.toFixed(1)}`;
        if (lastSkippedSegmentKey !== key) {
          lastSkippedSegmentKey = key;
          incrementBlocked(1);
          if (dur > 4 && seg.end >= dur - 0.8 && settings.autoNext && !settings.loopVideo && observedPlaybackForVid === activeVideoId) {
            return advanceToNextVideo(false);
          }
          video.currentTime = Math.min(dur > 0 ? Math.max(0, dur - 0.05) : seg.end, seg.end);
          return true;
        }
        break;
      }
    }
    return false;
  }

  function tick() {
    if (!document.getElementById("ytclean-floating-root") || !document.getElementById("ytclean-masthead-nav")) {
      ensureStyleAndUi();
    }

    const vid = getCurrentVideoId();
    if (vid && vid !== activeVideoId) {
      activeVideoId = vid;
      videoChangedAt = Date.now();
      observedPlaybackForVid = null;
      wasMutedBeforeAd = null;
      endedDetectedAt = 0;
      loopA = null;
      loopB = null;
      appliedQualityForVid = null;
      void fetchSponsorSegments(vid);
      if (activeTabName === "lyrics") void fetchWebLyrics(vid);
      ensureNativeAutoplayEnabled();
    } else if (!vid) {
      activeVideoId = null;
      observedPlaybackForVid = null;
      sponsorSegments = [];
      endedDetectedAt = 0;
    }

    const player = getPlayerElement();
    const video = getVideoElement();
    bindVideoEvents(video);

    const panel = document.getElementById && document.getElementById("ytclean-panel");
    if (panel && panel.classList && panel.classList.contains("open")) {
      updateNowPlayingCard();
      updateLyricHighlight();
    }

    const isAdShowing = isPlayerAdActive(player);

    if (
      video &&
      !isAdShowing &&
      vid &&
      vid === activeVideoId &&
      !video.ended &&
      video.readyState >= 2 &&
      Number.isFinite(video.duration) &&
      video.duration > 4 &&
      video.currentTime < video.duration - 1.5
    ) {
      observedPlaybackForVid = vid;
      if (appliedQualityForVid !== vid && settings.preferredQuality !== "auto") {
        appliedQualityForVid = vid;
        applyPreferredQuality();
      }
      applyAudioEnhancement(video);

      if (settings.continueWatching && video.duration > 60) {
        if (lastResumedVideoId !== vid) {
          lastResumedVideoId = vid;
          try {
            const hasExplicitT = /[?&](?:t|time_continue)=/.test((window.location && window.location.search) || "");
            if (!hasExplicitT && video.currentTime < 6) {
              const map = loadProgressMap();
              const saved = map && map[vid];
              if (saved && saved.t > 12 && saved.t < video.duration - 15) {
                video.currentTime = saved.t;
                showToast(`Tiếp tục xem từ ${formatSec(saved.t)} (Premium)`);
              }
            }
          } catch (_) {}
        }
        const nowSave = Date.now();
        if (!video.paused && nowSave - lastProgressSaveAt >= 3500) {
          lastProgressSaveAt = nowSave;
          try {
            const map = loadProgressMap();
            const meta = readWatchMetadata();
            map[vid] = { t: Math.floor(video.currentTime), dur: Math.floor(video.duration), title: meta.title, u: nowSave };
            const keys = Object.keys(map);
            if (keys.length > 50) {
              keys.sort((a, b) => ((map[a] && map[a].u) || 0) - ((map[b] && map[b].u) || 0));
              delete map[keys[0]];
            }
            safeLsSet(PROGRESS_KEY, JSON.stringify(map));
          } catch (_) {}
        }
      }
    }

    if (sleepEndAt > 0 && Date.now() >= sleepEndAt) {
      sleepEndAt = 0;
      if (video && !video.paused) video.pause();
      showToast("Đã hết hẹn giờ — tự động tạm dừng");
    }

    if (video && !isAdShowing && loopA !== null && loopB !== null && loopB > loopA + 0.5) {
      if (video.currentTime >= loopB) {
        video.currentTime = loopA;
      }
    }

    if (document.hidden && !isAdShowing && !settings.antiPause && !settings.autoNext) {
      return;
    }

    if (video && settings.enabled && isAdShowing) {
      if (wasMutedBeforeAd === null) {
        wasMutedBeforeAd = video.muted;
        prevPlaybackRate = settings.speed || video.playbackRate || 1;
      }
      video.muted = true;
      try { video.playbackRate = 16; } catch (_) {}
      if (Number.isFinite(video.duration) && video.duration > 0.3 && video.currentTime < video.duration - 0.15) {
        try { video.currentTime = Math.max(0, video.duration - 0.08); } catch (_) {}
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
        if (isVisibleElement(btn)) {
          btn.click();
          incrementBlocked(1);
          break;
        }
      }
    } else if (video && wasMutedBeforeAd !== null) {
      video.muted = wasMutedBeforeAd;
      try { video.playbackRate = settings.speed || prevPlaybackRate || 1; } catch (_) {}
      wasMutedBeforeAd = null;
    } else if (video && !isAdShowing && settings.speed && Math.abs(video.playbackRate - settings.speed) > 0.05) {
      try { video.playbackRate = settings.speed; } catch (_) {}
    }

    if (settings.enabled && document.querySelector) {
      const enforcement = document.querySelector("ytd-enforcement-message-view-model");
      if (enforcement) {
        const dialog = enforcement.closest("tp-yt-paper-dialog");
        if (dialog) dialog.remove();
        const backdrop = document.querySelector("tp-yt-iron-overlay-backdrop");
        if (backdrop) backdrop.remove();
        if (video && video.paused) video.play().catch(() => {});
      }
    }

    handleSponsorSegments(video, isAdShowing);

    if (settings.antiPause && document.querySelector) {
      const confirmDialog = document.querySelector(
        "yt-confirm-dialog-renderer tp-yt-paper-button#confirm-button, yt-confirm-dialog-renderer yt-button-renderer#confirm-button button"
      );
      if (isVisibleElement(confirmDialog)) {
        confirmDialog.click();
        if (video && video.paused) video.play().catch(() => {});
      }
    }

    if (video && !isAdShowing) {
      if (settings.loopVideo && video.ended) {
        video.currentTime = 0;
        video.play().catch(() => {});
      } else if (settings.autoNext && vid && observedPlaybackForVid === vid && Date.now() - videoChangedAt > 2500) {
        const path = (window.location && window.location.pathname) || "";
        const isWatchOrMusic = path === "/watch" || host === "music.youtube.com";
        const overlay =
          document.querySelector &&
          document.querySelector(".ytp-autonav-endscreen-countdown-overlay");
        const overlayActuallyVisible = Boolean(
          overlay &&
            isVisibleElement(overlay) &&
            typeof overlay.getBoundingClientRect === "function" &&
            overlay.getBoundingClientRect().height > 10
        );
        const genuinelyEnded = Boolean(
          video.ended &&
            Number.isFinite(video.duration) &&
            video.duration > 4 &&
            video.currentTime >= video.duration - 0.5
        );

        if (isWatchOrMusic && (genuinelyEnded || overlayActuallyVisible)) {
          if (!endedDetectedAt) endedDetectedAt = Date.now();
          if (Date.now() - endedDetectedAt >= 1800) {
            advanceToNextVideo(false);
          }
        } else {
          endedDetectedAt = 0;
        }
      }
    }
  }

  window.addEventListener("DOMContentLoaded", ensureStyleAndUi);
  window.addEventListener("fullscreenchange", applyRootClasses);
  window.addEventListener("yt-navigate-finish", () => {
    endedDetectedAt = 0;
    ensureMastheadNav();
    tick();
  });

  if (document.addEventListener) {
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
  }

  window.__YT_CLEAN_PRO_API__ = {
    getSettings: () => ({ ...settings }),
    setSettings: (patch) => {
      settings = { ...settings, ...(patch || {}) };
      saveSettings(true);
    },
    setActiveVideoId: (vid) => {
      activeVideoId = vid;
      observedPlaybackForVid = null;
      lastSkippedSegmentKey = null;
      videoChangedAt = Date.now() - 5000;
    },
    markObservedPlayback: (vid) => {
      observedPlaybackForVid = vid;
    },
    setSponsorSegments: (segs) => {
      sponsorSegments = Array.isArray(segs) ? segs : [];
    },
    ensureStyleAndUi,
    jumpAheadNow,
    handleSponsorSegments,
    advanceToNextVideo,
    tick
  };

  window.setInterval(tick, 450);
})();
