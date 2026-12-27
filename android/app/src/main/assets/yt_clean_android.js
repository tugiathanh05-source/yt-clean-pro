// YT Clean Pro — Android In-Page Engine (Layer 2 + Layer 3 + Background + Rider Audio)
// Trusted Types CSP-safe (zero innerHTML), supports m.youtube.com, music.youtube.com, www.youtube.com
(function (globalScope) {
  "use strict";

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
    if (!node || typeof node !== "object" || depth > 9) return 0;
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
        k === "singleColumnBrowseResultsRenderer" ||
        k === "twoColumnBrowseResultsRenderer" ||
        k === "singleColumnWatchNextResults" ||
        k === "twoColumnWatchNextResults" ||
        k === "secondaryResults"
      ) {
        removed += pruneFeedAds(node[k], depth + 1);
      }
    }
    return removed;
  }

  function prunePlayerPayload(obj, enabled) {
    if (!enabled || !obj || typeof obj !== "object") return { obj, removed: 0 };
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
      removed += prunePlayerPayload(obj.playerResponse, enabled).removed;
    }

    if (obj.contents && typeof obj.contents === "object") {
      removed += pruneFeedAds(obj.contents, 0);
    }

    return { obj, removed };
  }

  function shouldSkipAB(currentTime, loopA, loopB) {
    if (typeof loopA !== "number" || typeof loopB !== "number") return false;
    if (loopB <= loopA + 0.5) return false;
    return currentTime >= loopB;
  }

  function findSponsorSkipTarget(currentTime, segments) {
    if (!Array.isArray(segments) || segments.length === 0) return null;
    for (let i = 0; i < segments.length; i++) {
      const s = segments[i];
      if (currentTime >= s.start && currentTime < s.end - 0.35) {
        return s;
      }
    }
    return null;
  }

  function extractVideoId(urlStr) {
    if (!urlStr || typeof urlStr !== "string") return "";
    try {
      const u = new URL(urlStr);
      if (u.hostname === "youtu.be") {
        return u.pathname.replace(/^\/+/, "").split("/")[0] || "";
      }
      const v = u.searchParams.get("v");
      if (v) return v;
      const m = u.pathname.match(/\/(?:shorts|embed|live)\/([a-zA-Z0-9_-]{6,})/);
      if (m) return m[1];
    } catch (_) {}
    return "";
  }

  function isCorsAudioSafe(src, pageOrigin) {
    if (!src || typeof src !== "string") return false;
    if (src.startsWith("blob:") || src.startsWith("data:")) return true;
    try {
      const u = new URL(src, pageOrigin || "https://m.youtube.com");
      return u.origin === (pageOrigin || "https://m.youtube.com");
    } catch (_) {
      return false;
    }
  }

  function shouldAutoUnmute(isVideoMuted, isAdPlaying, volumeScale, userMuted) {
    if (isAdPlaying || !isVideoMuted || userMuted) return false;
    return Number(volumeScale) > 0.02;
  }

  function pickNextVideoHref(candidateHrefs, currentVideoId) {
    if (!Array.isArray(candidateHrefs) || candidateHrefs.length === 0) return "";
    const cur = (currentVideoId || "").trim();
    for (let i = 0; i < candidateHrefs.length; i++) {
      const href = candidateHrefs[i];
      if (!href || typeof href !== "string") continue;
      if (href.indexOf("/watch") === -1) continue;
      const candidateVid = extractVideoId(href.startsWith("http") ? href : "https://m.youtube.com" + href);
      if (candidateVid && candidateVid !== cur) {
        return href;
      }
    }
    return "";
  }

  // Export pure helpers for Node.js Layer-1 unit testing
  if (typeof module !== "undefined" && module.exports) {
    module.exports = {
      pruneFeedAds,
      prunePlayerPayload,
      shouldSkipAB,
      findSponsorSkipTarget,
      extractVideoId,
      isCorsAudioSafe,
      shouldAutoUnmute,
      pickNextVideoHref
    };
  }

  // Browser / Android WebView runtime only below
  if (typeof window === "undefined" || typeof document === "undefined") return;
  if (window.__YT_CLEAN_ANDROID_LOADED__) return;
  window.__YT_CLEAN_ANDROID_LOADED__ = true;

  const host = (window.location && window.location.hostname || "").toLowerCase();
  const isYouTube =
    host === "youtube.com" ||
    host.endsWith(".youtube.com") ||
    host === "youtu.be";
  if (!isYouTube) return;

  const state = {
    adBlock: true,
    sponsorBlock: true,
    backgroundPlay: true,
    autoNext: true,
    amoledBlack: true,
    hideShorts: false,
    hideComments: false,
    hideEndCards: false,
    audioOnly: false,
    monoMix: false,
    continueWatching: true,
    ambientMode: true,
    playbackRate: 1.0,
    preferredQuality: "hd720",
    volumeScale: 1.0,
    lastQualityVid: "",
    loopA: null,
    loopB: null,
    blockedKeywords: [],
    segments: [],
    lastVideoId: "",
    lastResumedVid: "",
    lastProgressSaveAt: 0,
    videoChangedAt: 0,
    observedPlaybackForVid: "",
    lastPlaying: false,
    lastTitle: "",
    lastChannel: "",
    userPaused: false,
    userMuted: false,
    externalInterrupted: false,
    lastUnexpectedPauseAt: 0,
    lastUserTapMs: 0,
    explicitPauseUntil: 0,
    adMutedByUs: false,
    lastAutoNextAt: 0,
    autoResumeTimes: [],
    guardedVideos: typeof WeakSet !== "undefined" ? new WeakSet() : null,
    audioCtx: null,
    mediaSource: null,
    monoGain: null,
    connectedVideo: null
  };

  function bridge() {
    return window.YTCleanBridge || null;
  }

  function notifyBlocked(delta) {
    if (!delta || delta <= 0) return;
    try {
      const b = bridge();
      if (b && typeof b.onAdBlocked === "function") b.onAdBlocked(delta);
    } catch (_) {}
  }

  // -------------------------------------------------------------------------
  // 1. Background Playback Visibility Spoof (keeps audio alive on screen-off)
  // -------------------------------------------------------------------------
  try {
    const origHiddenDesc = Object.getOwnPropertyDescriptor(Document.prototype, "hidden");
    const origVisDesc = Object.getOwnPropertyDescriptor(Document.prototype, "visibilityState");
    Object.defineProperty(document, "hidden", {
      configurable: true,
      get() {
        if (state.backgroundPlay) return false;
        return origHiddenDesc && origHiddenDesc.get ? Boolean(origHiddenDesc.get.call(this)) : false;
      }
    });
    Object.defineProperty(document, "visibilityState", {
      configurable: true,
      get() {
        if (state.backgroundPlay) return "visible";
        return origVisDesc && origVisDesc.get ? origVisDesc.get.call(this) : "visible";
      }
    });
    const origAddDoc = document.addEventListener.bind(document);
    document.addEventListener = function (type, listener, options) {
      if (state.backgroundPlay && (type === "visibilitychange" || type === "webkitvisibilitychange" || type === "freeze")) {
        return;
      }
      return origAddDoc(type, listener, options);
    };
    const origHasFocus = document.hasFocus ? document.hasFocus.bind(document) : null;
    document.hasFocus = function () {
      if (state.backgroundPlay) return true;
      return origHasFocus ? origHasFocus() : true;
    };
    try {
      Object.defineProperty(document, "onvisibilitychange", {
        configurable: true,
        get() { return null; },
        set() {}
      });
    } catch (_) {}
    // Track genuine user play/pause or mute taps inside player without misclassifying random HUD/fullscreen taps as pause!
    origAddDoc("pointerdown", function (ev) {
      const t = ev && ev.target;
      if (t && t.closest) {
        if (t.closest(".ytp-mute-button, [aria-label*='Mute'], [aria-label*='Tắt tiếng']")) {
          state.userMuted = true;
        } else if (t.closest(".ytm-unmute-button, .ytp-unmute, [aria-label*='Unmute'], [aria-label*='Bật tiếng']")) {
          state.userMuted = false;
        }
        if (
          t.closest(
            ".ytp-play-button, .ytm-play-button, .player-control-play-pause-icon, " +
            "ytmusic-player-bar #play-pause-button, button[aria-label*='Pause'], button[aria-label*='Tạm dừng'], " +
            "button[aria-label*='Play'], button[aria-label*='Phát']"
          )
        ) {
          state.lastUserTapMs = Date.now();
          state.explicitPauseUntil = Date.now() + 800;
        }
      }
    }, true);
    const origAddWin = window.addEventListener.bind(window);
    window.addEventListener = function (type, listener, options) {
      if (state.backgroundPlay && (type === "pagehide" || type === "blur" || type === "visibilitychange" || type === "webkitvisibilitychange")) {
        return;
      }
      return origAddWin(type, listener, options);
    };
    // Intercept involuntary .pause() triggered by Chromium background throttling / visibility transitions
    if (typeof HTMLMediaElement !== "undefined" && HTMLMediaElement.prototype && HTMLMediaElement.prototype.pause) {
      const origMediaPause = HTMLMediaElement.prototype.pause;
      HTMLMediaElement.prototype.pause = function () {
        const now = Date.now();
        const allowed =
          !state.backgroundPlay ||
          state.userPaused ||
          now < (state.explicitPauseUntil || 0) ||
          now - (state.lastUserTapMs || 0) < 600 ||
          isShortsPage() ||
          this.ended;
        const player = document.querySelector(".html5-video-player");
        const inAd = Boolean(player && (player.classList.contains("ad-showing") || player.classList.contains("ad-interrupting")));
        if (allowed || inAd) {
          return origMediaPause.apply(this, arguments);
        }
        // Ignore involuntary blur/visibility pauses so AudioFocus never thrashes in background
        return undefined;
      };
    }
  } catch (_) {}

  // -------------------------------------------------------------------------
  // 2. Layer-2 JSON / InitialData / Fetch Ad Pruner
  // -------------------------------------------------------------------------
  let cachedPlayerResp = undefined;
  try {
    Object.defineProperty(window, "ytInitialPlayerResponse", {
      configurable: true,
      get() { return cachedPlayerResp; },
      set(val) {
        const res = prunePlayerPayload(val, state.adBlock);
        cachedPlayerResp = res.obj;
        if (res.removed > 0) notifyBlocked(res.removed);
      }
    });
  } catch (_) {}

  let cachedInitialData = undefined;
  try {
    Object.defineProperty(window, "ytInitialData", {
      configurable: true,
      get() { return cachedInitialData; },
      set(val) {
        const res = prunePlayerPayload(val, state.adBlock);
        cachedInitialData = res.obj;
        if (res.removed > 0) notifyBlocked(res.removed);
      }
    });
  } catch (_) {}

  const origParse = JSON.parse;
  JSON.parse = function (text, reviver) {
    const parsed = origParse.call(this, text, reviver);
    if (
      state.adBlock &&
      parsed &&
      typeof parsed === "object" &&
      ("adPlacements" in parsed ||
        "playerAds" in parsed ||
        "adSlots" in parsed ||
        "playerResponse" in parsed ||
        "contents" in parsed)
    ) {
      const res = prunePlayerPayload(parsed, true);
      if (res.removed > 0) notifyBlocked(res.removed);
      return res.obj;
    }
    return parsed;
  };

  if (typeof Response !== "undefined" && Response.prototype && Response.prototype.json) {
    const origJson = Response.prototype.json;
    Response.prototype.json = function () {
      return origJson.call(this).then((data) => {
        if (
          state.adBlock &&
          data &&
          typeof data === "object" &&
          ("adPlacements" in data ||
            "playerAds" in data ||
            "adSlots" in data ||
            "playerResponse" in data ||
            "contents" in data)
        ) {
          const res = prunePlayerPayload(data, true);
          if (res.removed > 0) notifyBlocked(res.removed);
          return res.obj;
        }
        return data;
      });
    };
  }

  // -------------------------------------------------------------------------
  // 3. Layer-3 Cosmetic CSS + Clean UI + AMOLED Black + Audio-Only
  // -------------------------------------------------------------------------
  const BASE_CSS = `
    ytm-promoted-sparkles-web-renderer,
    ytm-promoted-video-renderer,
    ytm-companion-ad-renderer,
    ytm-ad-slot-renderer,
    ytd-ad-slot-renderer,
    ytd-in-feed-ad-layout-renderer,
    ytd-banner-promo-renderer,
    ytd-display-ad-renderer,
    ytd-enforcement-message-view-model,
    ad-slot-renderer,
    .ad-showing .ytp-ad-player-overlay,
    .ytp-ad-overlay-container,
    .ytp-ad-text-overlay,
    #player-ads,
    #masthead-ad {
      display: none !important;
    }
    html.ytc-amoled, html.ytc-amoled body,
    html.ytc-amoled ytm-app, html.ytc-amoled ytd-app,
    html.ytc-amoled ytm-mobile-topbar-renderer,
    html.ytc-amoled ytm-pivot-bar-renderer,
    html.ytc-amoled ytm-watch,
    html.ytc-amoled ytm-single-column-watch-next-results-renderer,
    html.ytc-amoled ytm-item-section-renderer {
      color-scheme: dark !important;
      background-color: #000000 !important;
      color: #f1f1f1 !important;
      --yt-spec-base-background: #000000 !important;
      --yt-spec-raised-background: #0f0f0f !important;
      --yt-spec-menu-background: #1a1a1a !important;
      --yt-spec-text-primary: #f1f1f1 !important;
      --yt-spec-text-secondary: #aaaaaa !important;
      --yt-spec-icon-active-other: #f1f1f1 !important;
      --yt-spec-icon-inactive: #aaaaaa !important;
      --yt-spec-brand-icon-inactive: #cccccc !important;
      --yt-spec-outline: #2e2e2e !important;
    }
    html.ytc-amoled .slim-video-information-title,
    html.ytc-amoled .slim-video-information-title *,
    html.ytc-amoled .slim-owner-channel-name,
    html.ytc-amoled .slim-owner-channel-name *,
    html.ytc-amoled .media-item-headline,
    html.ytc-amoled .media-item-headline *,
    html.ytc-amoled .comment-text,
    html.ytc-amoled .yt-core-attributed-string,
    html.ytc-amoled h1, html.ytc-amoled h2, html.ytc-amoled h3, html.ytc-amoled h4 {
      color: #f1f1f1 !important;
    }
    html.ytc-amoled .slim-video-information-subtitle,
    html.ytc-amoled .slim-video-information-subtitle *,
    html.ytc-amoled .subhead,
    html.ytc-amoled .ytm-badge-and-byline-renderer,
    html.ytc-amoled .ytm-badge-and-byline-renderer * {
      color: #aaaaaa !important;
    }
    html.ytc-amoled .yt-spec-button-shape-next--mono.yt-spec-button-shape-next--tonal,
    html.ytc-amoled .yt-spec-button-shape-next--mono.yt-spec-button-shape-next--outline,
    html.ytc-amoled ytm-comments-entry-point-header-renderer {
      background-color: #1a1a1a !important;
      color: #f1f1f1 !important;
    }
    html.ytc-amoled c3-icon,
    html.ytc-amoled .yt-icon-shape svg {
      fill: #e2e8f0 !important;
      color: #e2e8f0 !important;
    }
    html.ytc-hide-shorts ytm-reel-shelf-renderer,
    html.ytc-hide-shorts ytd-reel-shelf-renderer,
    html.ytc-hide-shorts ytm-pivot-bar-item-renderer:has(.pivot-shorts),
    html.ytc-hide-shorts a[href^="/shorts"] {
      display: none !important;
    }
    html.ytc-hide-comments ytm-comments-entry-point-header-renderer,
    html.ytc-hide-comments ytm-comment-section-renderer,
    html.ytc-hide-comments #comments {
      display: none !important;
    }
    html.ytc-hide-endcards .ytp-ce-element,
    html.ytc-hide-endcards .ytp-cards-teaser {
      display: none !important;
    }
    html.ytc-audio-only video.html5-main-video {
      opacity: 0.02 !important;
      filter: brightness(0) !important;
    }
    html.ytc-ambient #player-container-id,
    html.ytc-ambient .player-container {
      box-shadow: 0 8px 42px rgba(255, 0, 51, 0.14), 0 0 64px rgba(255, 255, 255, 0.06) !important;
    }
    ytd-popup-container:has(yt-mealbar-promo-renderer),
    ytm-mealbar-promo-renderer {
      display: none !important;
    }
    html.ytc-native-shell ytm-mobile-topbar-renderer,
    html.ytc-native-shell ytm-pivot-bar-renderer,
    ytmusic-mealbar-promo-renderer,
    ytmusic-app-install-banner-renderer,
    .ytmusic-upsell-dialog-renderer,
    tp-yt-paper-dialog:has(ytmusic-mealbar-promo-renderer) {
      display: none !important;
    }
    html.ytc-native-shell .page-container {
      padding-top: 0 !important;
      padding-bottom: 0 !important;
    }
    ytm-shorts-player,
    #shorts-container,
    .reel-video-in-sequence,
    .reel-video-in-sequence-new,
    ytm-reel-video-renderer {
      touch-action: pan-y !important;
    }
  `;

  function applyClassesAndStyle() {
    const root = document.documentElement;
    if (!root) return;
    root.classList.toggle("ytc-amoled", !!state.amoledBlack);
    root.classList.toggle("ytc-hide-shorts", !!state.hideShorts);
    root.classList.toggle("ytc-hide-comments", !!state.hideComments);
    root.classList.toggle("ytc-hide-endcards", !!state.hideEndCards);
    root.classList.toggle("ytc-audio-only", !!state.audioOnly);
    root.classList.toggle("ytc-ambient", !!state.ambientMode);
    root.classList.toggle("ytc-native-shell", host === "m.youtube.com");

    if (!document.getElementById("ytclean-android-css")) {
      const style = document.createElement("style");
      style.id = "ytclean-android-css";
      style.textContent = BASE_CSS;
      (document.head || root).appendChild(style);
    }
  }

  function applyMonoAudio(video) {
    if (!video) return;
    try {
      if (!state.monoMix) {
        if (state.monoGain) {
          state.monoGain.channelCount = 2;
          state.monoGain.channelInterpretation = "speakers";
        }
        return;
      }
      // CRITICAL AUDIO FIX: Never attach createMediaElementSource() to a cross-origin
      // progressive googlevideo.com <video> element without CORS, or Chromium WebAudio outputs zeroes (complete silence)!
      if (!isCorsAudioSafe(video.currentSrc || video.src, window.location.origin)) {
        return;
      }
      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      if (!state.audioCtx) state.audioCtx = new AC();
      const connectGraph = () => {
        if (!state.monoMix || state.audioCtx.state !== "running") return;
        if (state.connectedVideo !== video) {
          state.mediaSource = state.audioCtx.createMediaElementSource(video);
          state.monoGain = state.audioCtx.createGain();
          state.mediaSource.connect(state.monoGain);
          state.monoGain.connect(state.audioCtx.destination);
          state.connectedVideo = video;
        }
        if (state.monoGain) {
          state.monoGain.channelCountMode = "explicit";
          state.monoGain.channelCount = 1;
          state.monoGain.channelInterpretation = "speakers";
        }
      };
      if (state.audioCtx.state === "running") {
        connectGraph();
      } else {
        state.audioCtx.resume().then(connectGraph).catch(() => {});
      }
    } catch (_) {}
  }

  function isShortsPage() {
    return /\/shorts\//i.test(window.location.pathname || "");
  }

  function getActiveVideo() {
    const all = document.querySelectorAll("video");
    if (!all || all.length === 0) return null;
    if (all.length === 1) return all[0];

    const vh = window.innerHeight || 800;
    const centerY = vh * 0.5;
    let best = null;
    let bestScore = -1e9;
    for (let i = 0; i < all.length; i++) {
      const v = all[i];
      const rect = v.getBoundingClientRect();
      if (rect.width < 20 || rect.height < 20) continue;
      const inView = rect.bottom > 0 && rect.top < vh;
      const dist = Math.abs((rect.top + rect.bottom) * 0.5 - centerY);
      const score = (inView ? 10000 : 0) + (!v.paused && v.readyState > 0 ? 5000 : 0) - dist;
      if (score > bestScore) {
        bestScore = score;
        best = v;
      }
    }
    return best || document.querySelector("video.html5-main-video") || all[0];
  }

  function installAntiPauseGuard(video) {
    if (!video || !state.guardedVideos || state.guardedVideos.has(video)) return;
    state.guardedVideos.add(video);

    video.addEventListener("playing", function () {
      state.userPaused = false;
      state.externalInterrupted = false;
    });

    video.addEventListener("ended", function () {
      if (video.loop) return;
      const player = document.querySelector(".html5-video-player");
      const inAd = player && player.classList.contains("ad-showing");
      const vid = extractVideoId(window.location.href) || state.lastVideoId;
      if (
        !inAd &&
        state.autoNext &&
        !isShortsPage() &&
        vid &&
        state.observedPlaybackForVid === vid &&
        Date.now() - (state.videoChangedAt || 0) > 2000 &&
        window.__YTCleanPro
      ) {
        window.setTimeout(function () {
          if (video.ended && state.observedPlaybackForVid === vid) {
            window.__YTCleanPro.nextTrack();
          }
        }, 1200);
      }
    });

    video.addEventListener("pause", function () {
      const now = Date.now();
      // Only treat pause as intentional user action if an explicit play/pause tap occurred within 450ms
      if (now - state.lastUserTapMs < 450) {
        state.userPaused = true;
        return;
      }
      // On Shorts, swiping away pauses the old off-screen reel — do not resume off-screen reels
      if (isShortsPage()) return;
      if (!state.backgroundPlay || state.userPaused || state.externalInterrupted || video.ended || video.readyState < 1) return;

      // Respect native Android AudioFocus / Phone Call / External Media arbitration
      try {
        const b = bridge();
        if (b && typeof b.shouldAllowAutoResume === "function" && !b.shouldAllowAutoResume()) {
          state.externalInterrupted = true;
          if (typeof b.onUnexpectedSystemPause === "function") b.onUnexpectedSystemPause();
          return;
        }
      } catch (_) {}

      // Wait cleanly (650ms) so Android AudioPlaybackCallback / OS AudioFocus arbitration settles before evaluating resume
      state.lastUnexpectedPauseAt = now;
      state.autoResumeTimes = state.autoResumeTimes.filter((t) => now - t < 4000);
      if (state.autoResumeTimes.length >= 2) return;
      state.autoResumeTimes.push(now);

      window.setTimeout(function () {
        if (state.externalInterrupted || state.userPaused || !video.paused || video.ended || getActiveVideo() !== video) return;
        try {
          const b = bridge();
          if (b && typeof b.shouldAllowAutoResume === "function" && !b.shouldAllowAutoResume()) {
            state.externalInterrupted = true;
            if (typeof b.onUnexpectedSystemPause === "function") b.onUnexpectedSystemPause();
            return;
          }
        } catch (_) {}
        video.play().catch(() => {});
      }, 650);
    });
  }

  function readMetadata() {
    let title = "";
    let channel = "";
    const h1 =
      document.querySelector("ytmusic-player-bar .title, ytmusic-player-bar yt-formatted-string.title") ||
      document.querySelector(".slim-video-information-title .yt-core-attributed-string") ||
      document.querySelector("h2.slim-video-information-title") ||
      document.querySelector("h1.ytd-watch-metadata");
    if (h1 && h1.textContent) title = h1.textContent.trim();
    if (!title) title = (document.title || "YT Clean Pro").replace(/\s*[-\|]\s*YouTube(\s+Music)?.*$/i, "").trim();

    const ch =
      document.querySelector("ytmusic-player-bar .byline, ytmusic-player-bar .subtitle yt-formatted-string") ||
      document.querySelector(".slim-owner-channel-name .yt-core-attributed-string") ||
      document.querySelector("#channel-name a");
    if (ch && ch.textContent) channel = ch.textContent.trim().split("•")[0].trim();
    return { title: title || "YT Clean Pro", channel: channel || "YouTube" };
  }

  function filterBlockedItems() {
    if (!state.blockedKeywords || state.blockedKeywords.length === 0) return;
    const cards = document.querySelectorAll("ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer");
    for (let i = 0; i < cards.length; i++) {
      const card = cards[i];
      if (card.dataset.ytcChecked === "1") continue;
      card.dataset.ytcChecked = "1";
      const txt = (card.textContent || "").toLowerCase();
      for (let j = 0; j < state.blockedKeywords.length; j++) {
        const kw = state.blockedKeywords[j];
        if (kw && txt.indexOf(kw) >= 0) {
          card.style.display = "none";
          break;
        }
      }
    }
  }

  // Periodic lightweight player guard (450ms)
  function tickGuard() {
    applyClassesAndStyle();
    const video = getActiveVideo();
    const vid = extractVideoId(window.location.href);

    if (vid && vid !== state.lastVideoId) {
      state.lastVideoId = vid;
      state.videoChangedAt = Date.now();
      state.observedPlaybackForVid = "";
      state.lastQualityVid = "";
      state.segments = [];
      state.loopA = null;
      state.loopB = null;
      try {
        const b = bridge();
        if (b && typeof b.onVideoChanged === "function") {
          b.onVideoChanged(vid, window.location.href);
        }
      } catch (_) {}
    }

    // Set ceiling quality gently WITHOUT locking min == max (prevents DASH audio buffer starvation after 10-30s!)
    if (
      vid &&
      !isShortsPage() &&
      video &&
      video.readyState >= 2 &&
      state.lastQualityVid !== vid &&
      state.preferredQuality &&
      state.preferredQuality !== "auto"
    ) {
      try {
        const mp = document.getElementById("movie_player");
        if (mp && typeof mp.setPlaybackQualityRange === "function") {
          const wasPlaying = !video.paused;
          mp.setPlaybackQualityRange("tiny", state.preferredQuality);
          if (typeof mp.setPlaybackQuality === "function") {
            mp.setPlaybackQuality(state.preferredQuality);
          }
          state.lastQualityVid = vid;
          if (wasPlaying && video.paused) video.play().catch(() => {});
        }
      } catch (_) {}
    }

    if (video) {
      installAntiPauseGuard(video);
      const mp = document.querySelector(".html5-video-player");
      const inAdNow = Boolean(mp && (mp.classList.contains("ad-showing") || mp.classList.contains("ad-interrupting")));
      if (!inAdNow && vid && !video.ended && video.readyState >= 2 && isFinite(video.duration) && video.duration > 4 && video.currentTime < video.duration - 1.5) {
        state.observedPlaybackForVid = vid;
        // YouTube Premium: Continue Watching auto-resume & local timestamp save
        if (state.continueWatching !== false && video.duration > 60 && !isShortsPage()) {
          if (state.lastResumedVid !== vid) {
            state.lastResumedVid = vid;
            try {
              const hasExplicitT = /[?&](?:t|time_continue)=/.test(window.location.search || "");
              if (!hasExplicitT && video.currentTime < 6) {
                const map = JSON.parse(window.localStorage.getItem("__ytclean_progress_v1") || "{}");
                const saved = map && map[vid];
                if (saved && saved.t > 12 && saved.t < video.duration - 15) {
                  video.currentTime = saved.t;
                }
              }
            } catch (_) {}
          }
          const nowSave = Date.now();
          if (!video.paused && nowSave - (state.lastProgressSaveAt || 0) >= 3500) {
            state.lastProgressSaveAt = nowSave;
            try {
              const map = JSON.parse(window.localStorage.getItem("__ytclean_progress_v1") || "{}");
              map[vid] = { t: Math.floor(video.currentTime), u: nowSave };
              const keys = Object.keys(map);
              if (keys.length > 40) {
                keys.sort((a, b) => (map[a].u || 0) - (map[b].u || 0));
                delete map[keys[0]];
              }
              window.localStorage.setItem("__ytclean_progress_v1", JSON.stringify(map));
            } catch (_) {}
          }
        }
      }
      // Layer-3 SSAI ad skipper fallback (require actual ad overlay/skip marker so real videos are never skipped)
      const player = document.querySelector(".html5-video-player");
      const hasAdOverlay = !!document.querySelector(
        ".ytp-ad-player-overlay, .ytp-ad-player-overlay-layout, .ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-text"
      );
      if (state.adBlock && player && player.classList.contains("ad-showing") && hasAdOverlay) {
        const skipBtn = document.querySelector(".ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern");
        if (skipBtn) skipBtn.click();
        if (isFinite(video.duration) && video.duration > 0 && video.duration < 180) {
          video.currentTime = video.duration;
        }
        video.muted = true;
        state.adMutedByUs = true;
        notifyBlocked(1);
      } else {
        // CRITICAL AUDIO FIX: Unmute BOTH ad-skips AND mobile autoplay muted starts + click overlay unmute button!
        if (state.adMutedByUs || shouldAutoUnmute(video.muted, false, state.volumeScale, state.userMuted)) {
          video.muted = false;
          state.adMutedByUs = false;
        }
        const unmuteBtn = document.querySelector('.ytm-unmute-button, .ytp-unmute, button[aria-label*="Unmute"], button[aria-label*="Bật tiếng"]');
        if (unmuteBtn && unmuteBtn.offsetParent !== null && !state.userMuted) {
          unmuteBtn.click();
        }
        if (Math.abs(video.playbackRate - state.playbackRate) > 0.01) {
          video.playbackRate = state.playbackRate;
        }
        if (Math.abs(video.volume - state.volumeScale) > 0.02) {
          video.volume = Math.max(0, Math.min(1, state.volumeScale));
        }
        // Recover cleanly ONLY if no phone call, no external media app, and unexpected-pause cooldown settled
        if (
          state.backgroundPlay &&
          !state.userPaused &&
          !state.externalInterrupted &&
          !isShortsPage() &&
          video.paused &&
          !video.ended &&
          vid &&
          state.observedPlaybackForVid === vid &&
          Date.now() - (state.lastUnexpectedPauseAt || 0) > 1100 &&
          Date.now() - (state.lastUserTapMs || 0) > 1200
        ) {
          let allowResume = true;
          try {
            const b = bridge();
            if (b && typeof b.shouldAllowAutoResume === "function" && !b.shouldAllowAutoResume()) {
              allowResume = false;
              state.externalInterrupted = true;
            }
          } catch (_) {}
          if (allowResume) video.play().catch(() => {});
        }
      }

      // SponsorBlock auto-skip (and advance cleanly when outro reaches end of video)
      if (state.sponsorBlock && state.segments.length > 0 && !video.paused) {
        const seg = findSponsorSkipTarget(video.currentTime, state.segments);
        if (seg) {
          try {
            const b = bridge();
            if (b && typeof b.onSponsorSkipped === "function") b.onSponsorSkipped(seg.category);
          } catch (_) {}
          if (isFinite(video.duration) && seg.end >= video.duration - 0.8 && state.autoNext && !video.loop && state.observedPlaybackForVid === vid && window.__YTCleanPro) {
            window.__YTCleanPro.nextTrack();
          } else {
            video.currentTime = seg.end;
          }
        }
      }

      // A-B Loop Repeat
      if (shouldSkipAB(video.currentTime, state.loopA, state.loopB)) {
        video.currentTime = state.loopA;
      }

      // Mono Mix for 1-ear motorbike safety (keep AudioContext running in background)
      if (state.monoMix) {
        if (state.audioCtx && state.audioCtx.state !== "running" && !video.paused) {
          state.audioCtx.resume().catch(() => {});
        }
        applyMonoAudio(video);
      }

      // Anti-pause "Video paused. Continue watching?" auto-confirm
      const confirmBtn = document.querySelector("yt-confirm-dialog-renderer #confirm-button button, .yt-confirm-dialog-renderer button");
      if (confirmBtn && /continue|tiếp tục/i.test(confirmBtn.textContent || "")) {
        confirmBtn.click();
      }

      // Sync playback state to Android MediaSession + ForegroundService (on state change or every 2s while playing)
      const meta = readMetadata();
      const playing = !video.paused && !video.ended;
      const nowMs = Date.now();
      const periodicSync = playing && (nowMs - (state.lastSyncMs || 0) >= 2000);
      if (playing !== state.lastPlaying || meta.title !== state.lastTitle || meta.channel !== state.lastChannel || periodicSync) {
        state.lastPlaying = playing;
        state.lastTitle = meta.title;
        state.lastChannel = meta.channel;
        state.lastSyncMs = nowMs;
        try {
          const b = bridge();
          if (b && typeof b.onPlaybackState === "function") {
            b.onPlaybackState(
              playing,
              meta.title,
              meta.channel,
              Math.floor((video.currentTime || 0) * 1000),
              Math.floor((isFinite(video.duration) ? video.duration : 0) * 1000),
              vid
            );
          }
        } catch (_) {}
      }
    }

    filterBlockedItems();
  }

  window.setInterval(tickGuard, 450);

  // Public API invoked by Kotlin
  window.__YTCleanPro = {
    setConfig(cfg) {
      if (!cfg || typeof cfg !== "object") return;
      Object.assign(state, cfg);
      if (typeof cfg.blockedKeywords === "string") {
        state.blockedKeywords = cfg.blockedKeywords
          .split(",")
          .map((s) => s.trim().toLowerCase())
          .filter(Boolean);
      }
      applyClassesAndStyle();
      const v = getActiveVideo();
      if (v) {
        if (typeof cfg.playbackRate === "number") v.playbackRate = cfg.playbackRate;
        if (typeof cfg.monoMix === "boolean") applyMonoAudio(v);
      }
    },
    setSponsorSegments(segments) {
      state.segments = Array.isArray(segments) ? segments : [];
    },
    setDislikeText(formatted) {
      if (!formatted) return;
      const btn = document.querySelector('button[aria-label*="Dislike"], button[aria-label*="Không thích"]');
      if (!btn) return;
      let badge = document.getElementById("ytc-ryd-count");
      if (!badge) {
        badge = document.createElement("span");
        badge.id = "ytc-ryd-count";
        badge.style.marginLeft = "4px";
        badge.style.fontSize = "12px";
        badge.style.fontWeight = "600";
        btn.appendChild(badge);
      }
      badge.textContent = String(formatted);
    },
    setPlaybackRate(rate) {
      state.playbackRate = Math.max(0.25, Math.min(3.0, Number(rate) || 1.0));
      const v = getActiveVideo();
      if (v) v.playbackRate = state.playbackRate;
    },
    setQuality(q) {
      state.preferredQuality = String(q || "hd720");
      state.lastQualityVid = "";
      try {
        const mp = document.getElementById("movie_player");
        if (mp && state.preferredQuality !== "auto") {
          if (typeof mp.setPlaybackQualityRange === "function") {
            mp.setPlaybackQualityRange("tiny", state.preferredQuality);
          }
          if (typeof mp.setPlaybackQuality === "function") {
            mp.setPlaybackQuality(state.preferredQuality);
          }
        }
      } catch (_) {}
    },
    toggleCaptions() {
      try {
        const mp = document.getElementById("movie_player");
        if (mp && typeof mp.toggleSubtitles === "function") {
          mp.toggleSubtitles();
          return true;
        }
        const ccBtn = document.querySelector(".ytp-subtitles-button, button[aria-label*='Captions'], button[aria-label*='Phụ đề']");
        if (ccBtn) {
          ccBtn.click();
          return true;
        }
      } catch (_) {}
      return false;
    },
    setVolumeScale(scale) {
      state.volumeScale = Math.max(0, Math.min(1, Number(scale)));
      const v = getActiveVideo();
      if (v) v.volume = state.volumeScale;
    },
    setLoopPointA() {
      const v = getActiveVideo();
      if (!v) return -1;
      state.loopA = v.currentTime;
      if (state.loopB !== null && state.loopB <= state.loopA) state.loopB = null;
      return state.loopA;
    },
    setLoopPointB() {
      const v = getActiveVideo();
      if (!v) return -1;
      state.loopB = v.currentTime;
      return state.loopB;
    },
    clearLoop() {
      state.loopA = null;
      state.loopB = null;
    },
    play() {
      state.userPaused = false;
      state.externalInterrupted = false;
      const v = getActiveVideo();
      if (v) v.play().catch(() => {});
    },
    pause() {
      state.userPaused = true;
      state.explicitPauseUntil = Date.now() + 1200;
      const v = getActiveVideo();
      if (v) v.pause();
    },
    setExternalInterrupt(active, resumeOnClear) {
      state.externalInterrupted = !!active;
      const v = getActiveVideo();
      if (active) {
        state.explicitPauseUntil = Date.now() + 2500;
        if (v && !v.paused) {
          try { v.pause(); } catch (_) {}
        }
      } else if (resumeOnClear && !state.userPaused && v && v.paused && !v.ended) {
        v.play().catch(() => {});
      }
    },
    togglePlayPause() {
      const v = getActiveVideo();
      if (!v) return false;
      if (v.paused) {
        state.userPaused = false;
        state.externalInterrupted = false;
        v.play().catch(() => {});
        return true;
      } else {
        state.userPaused = true;
        state.explicitPauseUntil = Date.now() + 1200;
        v.pause();
        return false;
      }
    },
    jumpAhead() {
      const v = getActiveVideo();
      if (!v || !isFinite(v.duration) || v.duration <= 0) return false;
      const cur = v.currentTime || 0;
      const poi = (state.segments || []).find((s) => s.category === "poi_highlight" && s.start > cur + 1);
      if (poi) {
        v.currentTime = poi.start;
        return true;
      }
      // Fallback: inspect YouTube heatmap peak or skip +15s highlight
      const target = Math.min(v.duration - 2, cur + 15);
      v.currentTime = target;
      return true;
    },
    seekBy(deltaSec) {
      const v = getActiveVideo();
      if (!v) return;
      v.currentTime = Math.max(0, (v.currentTime || 0) + Number(deltaSec || 0));
    },
    seekTo(sec) {
      const v = getActiveVideo();
      if (!v || !isFinite(Number(sec))) return;
      v.currentTime = Math.max(0, Number(sec));
    },
    setLoopOne(enabled) {
      const v = getActiveVideo();
      if (v) v.loop = !!enabled;
    },
    nextTrack() {
      const now = Date.now();
      if (now - (state.lastAutoNextAt || 0) < 1200) return false;
      state.lastAutoNextAt = now;

      const isVisible = (el) => Boolean(el && (el.offsetParent !== null || el.closest && el.closest("ytmusic-player-bar")));
      const curVid = extractVideoId(window.location.href) || state.lastVideoId;

      if (isShortsPage()) {
        const nextShort = document.querySelector('#navigation-button-down button, button[aria-label*="Next video"], button[aria-label*="Video tiếp theo"]');
        if (nextShort) {
          nextShort.click();
          return true;
        }
        window.scrollBy({ top: window.innerHeight || 700, behavior: "smooth" });
        return true;
      }

      const priorityBtns = [
        document.querySelector(".ytp-autonav-endscreen-upnext-play-button"),
        document.querySelector("a.ytp-autonav-endscreen-upnext-button"),
        document.querySelector("ytmusic-player-bar tp-yt-paper-icon-button.next-button"),
        document.querySelector("ytmusic-player-bar .next-button"),
        document.querySelector('tp-yt-paper-icon-button.next-button'),
        document.querySelector('.ytp-next-button:not([aria-disabled="true"])')
      ];
      for (let i = 0; i < priorityBtns.length; i++) {
        const btn = priorityBtns[i];
        if (btn && isVisible(btn) && btn.getAttribute("aria-disabled") !== "true") {
          btn.click();
          return true;
        }
      }

      // Collect next recommended / playlist track on Mobile YouTube (NEVER seek 15s on track-skip!)
      const linkNodes = document.querySelectorAll(
        'ytm-compact-autoplay-renderer a[href*="/watch?v="], ' +
        'ytm-playlist-panel-video-renderer[selected] + ytm-playlist-panel-video-renderer a[href*="/watch?v="], ' +
        'ytm-video-with-context-renderer a[href*="/watch?v="], ' +
        'ytm-compact-video-renderer a[href*="/watch?v="], ' +
        'yt-lockup-view-model a[href*="/watch?v="], ' +
        'a[href^="/watch?v="]'
      );
      const hrefs = [];
      for (let i = 0; i < linkNodes.length; i++) {
        const h = linkNodes[i].getAttribute("href") || linkNodes[i].href;
        if (h) hrefs.push(h);
      }
      const nextHref = pickNextVideoHref(hrefs, curVid);
      if (nextHref) {
        for (let i = 0; i < linkNodes.length; i++) {
          const h = linkNodes[i].getAttribute("href") || linkNodes[i].href;
          if (h === nextHref) {
            linkNodes[i].click();
            return true;
          }
        }
        window.location.href = nextHref;
        return true;
      }

      const mp = document.getElementById("movie_player") || document.querySelector(".html5-video-player");
      if (mp && typeof mp.nextVideo === "function") {
        try {
          mp.nextVideo();
          return true;
        } catch (_) {}
      }
      return false;
    },
    prevTrack() {
      if (isShortsPage()) {
        const prevShort = document.querySelector('#navigation-button-up button, button[aria-label*="Previous video"]');
        if (prevShort) {
          prevShort.click();
          return true;
        }
        window.scrollBy({ top: -(window.innerHeight || 700), behavior: "smooth" });
        return true;
      }
      const prevBtn =
        document.querySelector("ytmusic-player-bar tp-yt-paper-icon-button.previous-button") ||
        document.querySelector("ytmusic-player-bar .previous-button") ||
        document.querySelector('tp-yt-paper-icon-button.previous-button') ||
        document.querySelector('.ytp-prev-button:not([aria-disabled="true"])');
      if (prevBtn && prevBtn.getAttribute("aria-disabled") !== "true") {
        prevBtn.click();
        return true;
      }
      const mp = document.getElementById("movie_player") || document.querySelector(".html5-video-player");
      if (mp && typeof mp.previousVideo === "function") {
        try {
          mp.previousVideo();
          return true;
        } catch (_) {}
      }
      if (window.history && window.history.length > 1) {
        window.history.back();
        return true;
      }
      return false;
    },
    captureFrameDataUrl() {
      const v = getActiveVideo();
      if (!v || !v.videoWidth || !v.videoHeight) return "";
      try {
        const c = document.createElement("canvas");
        c.width = v.videoWidth;
        c.height = v.videoHeight;
        const ctx = c.getContext("2d");
        ctx.drawImage(v, 0, 0, c.width, c.height);
        return c.toDataURL("image/png");
      } catch (_) {
        return "";
      }
    },
    getCurrentState() {
      const v = getActiveVideo();
      const meta = readMetadata();
      return JSON.stringify({
        videoId: extractVideoId(window.location.href),
        url: window.location.href,
        title: meta.title,
        channel: meta.channel,
        currentSec: v ? Math.floor(v.currentTime || 0) : 0,
        playing: v ? (!v.paused && !v.ended) : false
      });
    }
  };
})(typeof globalThis !== "undefined" ? globalThis : this);
