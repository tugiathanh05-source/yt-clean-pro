// YT Clean Pro — iOS In-Page Engine (Layer 2 + Layer 3 + Background + WebAudio EQ + Rider)
// Trusted Types CSP-safe (pure DOM APIs only), supports m.youtube.com, music.youtube.com, www.youtube.com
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

  if (typeof window === "undefined" || typeof document === "undefined") return;
  if (window.__YT_CLEAN_IOS_LOADED__) return;
  window.__YT_CLEAN_IOS_LOADED__ = true;

  const host = (window.location && window.location.hostname || "").toLowerCase();
  const isYouTube = host === "youtube.com" || host.endsWith(".youtube.com") || host === "youtu.be";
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
    stableVolume: false,
    continueWatching: true,
    ambientMode: true,
    eqPreset: 0,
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
    lastSyncMs: 0,
    userPaused: false,
    userMuted: false,
    externalInterrupted: false,
    lastUnexpectedPauseAt: 0,
    lastUserTapMs: 0,
    explicitPauseUntil: 0,
    adMutedByUs: false,
    lastAutoNextAt: 0,
    recentSkippedVids: [],
    autoResumeTimes: [],
    guardedVideos: typeof WeakSet !== "undefined" ? new WeakSet() : null,
    audioCtx: null,
    mediaSource: null,
    compNode: null,
    eqNodes: [],
    gainNode: null,
    connectedVideo: null
  };

  function postToNative(event, payload) {
    try {
      const mh = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.ytClean;
      if (mh && typeof mh.postMessage === "function") {
        mh.postMessage(Object.assign({ event: event }, payload || {}));
      }
    } catch (_) {}
  }

  function notifyBlocked(delta) {
    if (!delta || delta <= 0) return;
    postToNative("adBlocked", { delta: delta });
  }

  // 1. Background Playback Visibility Spoof (only yields to explicit user pause or native AVAudioSession interruption)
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
    if (typeof HTMLMediaElement !== "undefined" && HTMLMediaElement.prototype && HTMLMediaElement.prototype.pause) {
      const origMediaPause = HTMLMediaElement.prototype.pause;
      HTMLMediaElement.prototype.pause = function () {
        const now = Date.now();
        const allowed =
          !state.backgroundPlay ||
          state.userPaused ||
          state.externalInterrupted ||
          now < (state.explicitPauseUntil || 0) ||
          now - (state.lastUserTapMs || 0) < 600 ||
          isShortsPage() ||
          this.ended;
        const player = document.querySelector(".html5-video-player");
        const inAd = Boolean(player && (player.classList.contains("ad-showing") || player.classList.contains("ad-interrupting")));
        if (allowed || inAd) {
          return origMediaPause.apply(this, arguments);
        }
        return undefined;
      };
    }
  } catch (_) {}

  // 2. Layer-2 JSON / InitialData / Fetch Ad Pruner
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
      ("adPlacements" in parsed || "playerAds" in parsed || "adSlots" in parsed || "playerResponse" in parsed || "contents" in parsed)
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
          ("adPlacements" in data || "playerAds" in data || "adSlots" in data || "playerResponse" in data || "contents" in data)
        ) {
          const res = prunePlayerPayload(data, true);
          if (res.removed > 0) notifyBlocked(res.removed);
          return res.obj;
        }
        return data;
      });
    };
  }

  // 3. Layer-3 Cosmetic CSS + AMOLED + Native Shell Sync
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
    #masthead-ad,
    ytd-popup-container:has(yt-mealbar-promo-renderer),
    ytm-mealbar-promo-renderer,
    ytmusic-mealbar-promo-renderer,
    ytmusic-app-install-banner-renderer,
    .ytmusic-upsell-dialog-renderer {
      display: none !important;
    }
    html.ytc-amoled, html.ytc-amoled body,
    html.ytc-amoled ytm-app, html.ytc-amoled ytd-app,
    html.ytc-amoled ytm-watch,
    html.ytc-amoled ytm-single-column-watch-next-results-renderer,
    html.ytc-amoled ytm-item-section-renderer {
      color-scheme: dark !important;
      background-color: #000000 !important;
      color: #f1f1f1 !important;
      --yt-spec-base-background: #000000 !important;
      --yt-spec-raised-background: #0f0f13 !important;
      --yt-spec-text-primary: #f1f1f1 !important;
      --yt-spec-text-secondary: #aaaaaa !important;
    }
    html.ytc-native-shell ytm-mobile-topbar-renderer,
    html.ytc-native-shell ytm-pivot-bar-renderer {
      display: none !important;
    }
    html.ytc-native-shell .page-container {
      padding-top: 0 !important;
      padding-bottom: 0 !important;
    }
    html.ytc-hide-shorts ytm-reel-shelf-renderer,
    html.ytc-hide-shorts ytd-reel-shelf-renderer,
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

    if (!document.getElementById("ytclean-ios-css")) {
      const style = document.createElement("style");
      style.id = "ytclean-ios-css";
      style.textContent = BASE_CSS;
      (document.head || root).appendChild(style);
    }
  }

  function applyAudioProcessing(video) {
    if (!video) return;
    try {
      const needsGraph = !!state.monoMix || !!state.stableVolume || Number(state.eqPreset || 0) !== 0;
      if (!needsGraph && !state.audioCtx) return;
      if (!isCorsAudioSafe(video.currentSrc || video.src, window.location.origin)) return;

      const AC = window.AudioContext || window.webkitAudioContext;
      if (!AC) return;
      if (!state.audioCtx) state.audioCtx = new AC();

      const updateGraph = () => {
        if (state.connectedVideo !== video) {
          if (state.mediaSource) {
            try { state.mediaSource.disconnect(); } catch (_) {}
          }
          state.mediaSource = state.audioCtx.createMediaElementSource(video);
          const f1 = state.audioCtx.createBiquadFilter();
          f1.type = "lowshelf";
          f1.frequency.value = 120;
          const f2 = state.audioCtx.createBiquadFilter();
          f2.type = "peaking";
          f2.frequency.value = 1600;
          const f3 = state.audioCtx.createBiquadFilter();
          f3.type = "highshelf";
          f3.frequency.value = 6000;
          state.eqNodes = [f1, f2, f3];

          state.compNode = state.audioCtx.createDynamicsCompressor();
          state.gainNode = state.audioCtx.createGain();

          state.mediaSource.connect(f1);
          f1.connect(f2);
          f2.connect(f3);
          f3.connect(state.compNode);
          state.compNode.connect(state.gainNode);
          state.gainNode.connect(state.audioCtx.destination);
          state.connectedVideo = video;
        }
        const gains = (function (p) {
          if (p === 1) return [-4, 5, 3];      // Wind Rider
          if (p === 2) return [-2, 6, 2];      // Vocal / Podcast
          if (p === 3) return [6, 0, 1];       // Bass Boost
          if (p === 4) return [2, 2, 3];       // Balanced
          return [0, 0, 0];
        })(Number(state.eqPreset || 0));

        if (state.eqNodes.length === 3) {
          state.eqNodes[0].gain.value = gains[0];
          state.eqNodes[1].gain.value = gains[1];
          state.eqNodes[2].gain.value = gains[2];
        }
        if (state.compNode) {
          state.compNode.threshold.value = state.stableVolume ? -20 : 0;
          state.compNode.ratio.value = state.stableVolume ? 5 : 1;
        }
        if (state.gainNode) {
          state.gainNode.channelCount = state.monoMix ? 1 : 2;
          state.gainNode.channelInterpretation = "speakers";
        }
      };

      if (state.audioCtx.state === "running") {
        updateGraph();
      } else if (!video.paused) {
        state.audioCtx.resume().then(updateGraph).catch(() => {});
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
      if (now - state.lastUserTapMs < 450) {
        state.userPaused = true;
        return;
      }
      if (isShortsPage()) return;
      if (!state.backgroundPlay || state.userPaused || state.externalInterrupted || video.ended || video.readyState < 1) return;

      state.lastUnexpectedPauseAt = now;
      state.autoResumeTimes = state.autoResumeTimes.filter((t) => now - t < 4000);
      if (state.autoResumeTimes.length >= 2) return;
      state.autoResumeTimes.push(now);

      window.setTimeout(function () {
        if (state.externalInterrupted || state.userPaused || !video.paused || video.ended || getActiveVideo() !== video) return;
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

  function tickGuard() {
    applyClassesAndStyle();
    const video = getActiveVideo();
    const vid = extractVideoId(window.location.href);

    if (vid && vid !== state.lastVideoId) {
      if (state.lastVideoId) {
        if (!state.recentSkippedVids) state.recentSkippedVids = [];
        state.recentSkippedVids.push(state.lastVideoId);
        if (state.recentSkippedVids.length > 6) state.recentSkippedVids.shift();
      }
      state.lastVideoId = vid;
      state.videoChangedAt = Date.now();
      state.observedPlaybackForVid = "";
      state.lastQualityVid = "";
      state.segments = [];
      state.loopA = null;
      state.loopB = null;
      state.externalInterrupted = false;
      postToNative("videoChanged", { videoId: vid, url: window.location.href });
    }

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
          video.play().catch(() => {});
        }
      }

      if (state.sponsorBlock && state.segments.length > 0 && !video.paused) {
        const seg = findSponsorSkipTarget(video.currentTime, state.segments);
        if (seg) {
          postToNative("sponsorSkipped", { category: seg.category });
          if (isFinite(video.duration) && seg.end >= video.duration - 0.8 && state.autoNext && !video.loop && state.observedPlaybackForVid === vid && window.__YTCleanPro) {
            window.__YTCleanPro.nextTrack();
          } else {
            video.currentTime = seg.end;
          }
        }
      }

      if (shouldSkipAB(video.currentTime, state.loopA, state.loopB)) {
        video.currentTime = state.loopA;
      }

      applyAudioProcessing(video);

      const confirmBtn = document.querySelector("yt-confirm-dialog-renderer #confirm-button button, .yt-confirm-dialog-renderer button");
      if (confirmBtn && /continue|tiếp tục/i.test(confirmBtn.textContent || "")) {
        confirmBtn.click();
      }

      const meta = readMetadata();
      const playing = !video.paused && !video.ended;
      const nowMs = Date.now();
      const periodicSync = playing && (nowMs - (state.lastSyncMs || 0) >= 2000);
      if (playing !== state.lastPlaying || meta.title !== state.lastTitle || meta.channel !== state.lastChannel || periodicSync) {
        state.lastPlaying = playing;
        state.lastTitle = meta.title;
        state.lastChannel = meta.channel;
        state.lastSyncMs = nowMs;
        postToNative("playbackState", {
          playing: playing,
          title: meta.title,
          channel: meta.channel,
          positionMs: Math.floor((video.currentTime || 0) * 1000),
          durationMs: Math.floor((isFinite(video.duration) ? video.duration : 0) * 1000),
          videoId: vid
        });
      }
    }

    filterBlockedItems();
  }

  window.setInterval(tickGuard, 450);

  window.__YTCleanPro = {
    setConfig(cfg) {
      if (!cfg || typeof cfg !== "object") return;
      Object.assign(state, cfg);
      if (typeof cfg.blockedKeywords === "string") {
        state.blockedKeywords = cfg.blockedKeywords.split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
      }
      applyClassesAndStyle();
      const v = getActiveVideo();
      if (v) {
        if (typeof cfg.playbackRate === "number") v.playbackRate = cfg.playbackRate;
        applyAudioProcessing(v);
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
          if (typeof mp.setPlaybackQualityRange === "function") mp.setPlaybackQualityRange("tiny", state.preferredQuality);
          if (typeof mp.setPlaybackQuality === "function") mp.setPlaybackQuality(state.preferredQuality);
        }
      } catch (_) {}
    },
    toggleCaptions() {
      try {
        const mp = document.getElementById("movie_player");
        if (mp && typeof mp.toggleSubtitles === "function") { mp.toggleSubtitles(); return true; }
        const ccBtn = document.querySelector(".ytp-subtitles-button, button[aria-label*='Captions'], button[aria-label*='Phụ đề']");
        if (ccBtn) { ccBtn.click(); return true; }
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
      if (poi) { v.currentTime = poi.start; return true; }
      v.currentTime = Math.min(v.duration - 2, cur + 15);
      return true;
    },
    seekBy(deltaSec) {
      const v = getActiveVideo();
      if (v) v.currentTime = Math.max(0, (v.currentTime || 0) + Number(deltaSec || 0));
    },
    seekTo(sec) {
      const v = getActiveVideo();
      if (v && isFinite(Number(sec))) v.currentTime = Math.max(0, Number(sec));
    },
    setLoopOne(enabled) {
      const v = getActiveVideo();
      if (v) v.loop = !!enabled;
    },
    nextTrack(forceUser) {
      const now = Date.now();
      if (!forceUser && now - (state.lastAutoNextAt || 0) < 1200) return false;
      state.lastAutoNextAt = now;
      const isVisible = (el) => Boolean(el && (el.offsetParent !== null || el.closest && el.closest("ytmusic-player-bar")));
      const curVid = extractVideoId(window.location.href) || state.lastVideoId;
      if (isShortsPage()) {
        const nextShort = document.querySelector('#navigation-button-down button, button[aria-label*="Next video"], button[aria-label*="Video tiếp theo"]');
        if (nextShort) { nextShort.click(); return true; }
        window.scrollBy({ top: window.innerHeight || 700, behavior: "smooth" });
        return true;
      }
      const linkNodes = document.querySelectorAll(
        'ytm-compact-autoplay-renderer a[href*="/watch?v="], ' +
        'ytm-playlist-panel-video-renderer[selected] + ytm-playlist-panel-video-renderer a[href*="/watch?v="], ' +
        'ytm-video-with-context-renderer a[href*="/watch?v="], ' +
        'ytm-compact-video-renderer a[href*="/watch?v="], ' +
        'yt-lockup-view-model a[href*="/watch?v="], a[href^="/watch?v="]'
      );
      if (forceUser) {
        const recent = new Set(state.recentSkippedVids || []);
        const freshHrefs = [];
        for (let i = 0; i < linkNodes.length; i++) {
          const h = linkNodes[i].getAttribute("href") || linkNodes[i].href;
          if (!h) continue;
          const v = extractVideoId(h.startsWith("http") ? h : "https://m.youtube.com" + h);
          if (v && v !== curVid && !recent.has(v)) freshHrefs.push(h);
        }
        const pickedFresh = pickNextVideoHref(freshHrefs, curVid);
        if (pickedFresh) {
          for (let i = 0; i < linkNodes.length; i++) {
            const h = linkNodes[i].getAttribute("href") || linkNodes[i].href;
            if (h === pickedFresh) { linkNodes[i].click(); return true; }
          }
          window.location.href = pickedFresh;
          return true;
        }
      }
      const priorityBtns = [
        document.querySelector(".ytp-autonav-endscreen-upnext-play-button"),
        document.querySelector("a.ytp-autonav-endscreen-upnext-button"),
        document.querySelector("ytmusic-player-bar tp-yt-paper-icon-button.next-button"),
        document.querySelector("ytmusic-player-bar .next-button"),
        document.querySelector("tp-yt-paper-icon-button.next-button"),
        document.querySelector('.ytp-next-button:not([aria-disabled="true"])')
      ];
      for (let i = 0; i < priorityBtns.length; i++) {
        const btn = priorityBtns[i];
        if (btn && isVisible(btn) && btn.getAttribute("aria-disabled") !== "true") {
          btn.click();
          return true;
        }
      }
      const hrefs = [];
      for (let i = 0; i < linkNodes.length; i++) {
        const h = linkNodes[i].getAttribute("href") || linkNodes[i].href;
        if (h) hrefs.push(h);
      }
      const nextHref = pickNextVideoHref(hrefs, curVid);
      if (nextHref) {
        for (let i = 0; i < linkNodes.length; i++) {
          const h = linkNodes[i].getAttribute("href") || linkNodes[i].href;
          if (h === nextHref) { linkNodes[i].click(); return true; }
        }
        window.location.href = nextHref;
        return true;
      }
      const mp = document.getElementById("movie_player") || document.querySelector(".html5-video-player");
      if (mp && typeof mp.nextVideo === "function") {
        try { mp.nextVideo(); return true; } catch (_) {}
      }
      return false;
    },
    switchAnotherVideo() {
      return this.nextTrack(true);
    },
    prevTrack() {
      if (isShortsPage()) {
        const prevShort = document.querySelector('#navigation-button-up button, button[aria-label*="Previous video"]');
        if (prevShort) { prevShort.click(); return true; }
        window.scrollBy({ top: -(window.innerHeight || 700), behavior: "smooth" });
        return true;
      }
      const prevBtn =
        document.querySelector("ytmusic-player-bar tp-yt-paper-icon-button.previous-button") ||
        document.querySelector("ytmusic-player-bar .previous-button") ||
        document.querySelector("tp-yt-paper-icon-button.previous-button") ||
        document.querySelector('.ytp-prev-button:not([aria-disabled="true"])');
      if (prevBtn && prevBtn.getAttribute("aria-disabled") !== "true") {
        prevBtn.click();
        return true;
      }
      const mp = document.getElementById("movie_player") || document.querySelector(".html5-video-player");
      if (mp && typeof mp.previousVideo === "function") {
        try { mp.previousVideo(); return true; } catch (_) {}
      }
      if (window.history && window.history.length > 1) {
        window.history.back();
        return true;
      }
      return false;
    },
    requestPiP() {
      const v = getActiveVideo();
      if (!v) return false;
      try {
        if (typeof v.webkitSetPresentationMode === "function") {
          v.webkitSetPresentationMode(v.webkitPresentationMode === "picture-in-picture" ? "inline" : "picture-in-picture");
          return true;
        }
        if (document.pictureInPictureElement) {
          document.exitPictureInPicture().catch(() => {});
          return true;
        }
        if (typeof v.requestPictureInPicture === "function") {
          v.requestPictureInPicture().catch(() => {});
          return true;
        }
      } catch (_) {}
      return false;
    },
    getCurrentState() {
      const v = getActiveVideo();
      const meta = readMetadata();
      return {
        videoId: extractVideoId(window.location.href),
        url: window.location.href,
        title: meta.title,
        channel: meta.channel,
        currentSec: v ? Math.floor(v.currentTime || 0) : 0,
        playing: v ? (!v.paused && !v.ended) : false
      };
    }
  };
})(typeof globalThis !== "undefined" ? globalThis : window);
