// Layer 3: Smart Fallback Ad Skipper + SponsorBlock + Auto-Next + Anti-Pause + Stats Sync
(function () {
  "use strict";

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
    premiumUi: true,
    blockedCount: 0
  };

  let settings = { ...DEFAULT_SETTINGS };
  let activeVideoId = null;
  let videoChangedAt = 0;
  let observedPlaybackForVid = null;
  let sponsorSegments = [];
  let lastSkippedSegmentKey = null;
  let wasMutedBeforeAd = null;
  let prevPlaybackRate = 1;
  let endedDetectedAt = 0;
  let lastAdvanceAt = 0;
  let lastAdvancedVideoId = null;

  function syncSettingsToMainWorld() {
    window.dispatchEvent(
      new CustomEvent("ytclean:config", { detail: { enabled: settings.enabled } })
    );
    document.documentElement.classList.toggle("ytclean-hide-shorts", Boolean(settings.hideShorts));
    document.documentElement.classList.toggle("ytclean-hide-comments", Boolean(settings.hideComments));
    document.documentElement.classList.toggle("ytclean-focus-mode", Boolean(settings.focusMode));
    document.documentElement.classList.toggle("ytclean-ambient-mode", Boolean(settings.ambientMode));
    document.documentElement.classList.toggle("ytclean-premium-ui", Boolean(settings.premiumUi));
  }

  function incrementBlocked(delta = 1) {
    if (!delta || delta <= 0) return;
    settings.blockedCount = (settings.blockedCount || 0) + delta;
    try {
      chrome.storage.local.set({ blockedCount: settings.blockedCount });
    } catch (_) {}
  }

  window.addEventListener("ytclean:blocked", (ev) => {
    const n = ev && ev.detail && Number(ev.detail.count) ? Number(ev.detail.count) : 1;
    incrementBlocked(n);
  });

  try {
    chrome.storage.local.get(DEFAULT_SETTINGS, (res) => {
      settings = { ...DEFAULT_SETTINGS, ...(res || {}) };
      syncSettingsToMainWorld();
    });
    chrome.storage.onChanged.addListener((changes) => {
      for (const [k, v] of Object.entries(changes)) {
        settings[k] = v.newValue;
      }
      syncSettingsToMainWorld();
    });
  } catch (_) {
    syncSettingsToMainWorld();
  }

  function getPlayer() {
    return document.getElementById("movie_player") || document.querySelector("#movie_player, .html5-video-player");
  }

  function getVideo() {
    const mp = getPlayer();
    return (
      document.querySelector("video.html5-main-video") ||
      (mp ? mp.querySelector("video") : null) ||
      document.querySelector("video")
    );
  }

  function getCurrentVideoId() {
    try {
      const mp = getPlayer();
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

  function triggerAutoNext(vid) {
    const now = Date.now();
    if (!settings.autoNext || settings.loopVideo || now - lastAdvanceAt < 4000) return false;
    if (vid && observedPlaybackForVid !== vid) return false;
    if (vid && lastAdvancedVideoId === vid && now - lastAdvanceAt < 15000) return false;
    lastAdvanceAt = now;
    lastAdvancedVideoId = vid || activeVideoId;
    endedDetectedAt = 0;

    const upNextBtn = document.querySelector(
      ".ytp-autonav-endscreen-upnext-play-button, a.ytp-autonav-endscreen-upnext-button"
    );
    if (upNextBtn && upNextBtn.offsetParent !== null) {
      upNextBtn.click();
      return true;
    }
    const nextBtn = document.querySelector(
      'ytmusic-player-bar .next-button, tp-yt-paper-icon-button.next-button, a.ytp-next-button:not([aria-disabled="true"]), .ytp-next-button'
    );
    if (nextBtn && nextBtn.getAttribute("aria-disabled") !== "true") {
      nextBtn.click();
      return true;
    }
    return false;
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

  function handleAdFallbackAndSponsorBlock() {
    const player = getPlayer();
    const video = getVideo();

    const isAdShowing = Boolean(
      player &&
        (player.classList.contains("ad-showing") ||
          player.classList.contains("ad-interrupting"))
    );

    if (video && settings.enabled && isAdShowing) {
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
          video.currentTime = Math.max(0, video.duration - 0.1);
        } catch (_) {}
      }

      const skipSelectors = [
        ".ytp-skip-ad-button",
        ".ytp-ad-skip-button",
        ".ytp-ad-skip-button-modern",
        "button.ytp-ad-skip-button-modern"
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

    if (video && !isAdShowing && activeVideoId && !video.ended && video.readyState >= 2 && Number.isFinite(video.duration) && video.duration > 4 && video.currentTime < video.duration - 1.5) {
      observedPlaybackForVid = activeVideoId;
    }

    if (video && !isAdShowing && settings.sponsorBlock && sponsorSegments.length > 0 && !video.paused) {
      const t = video.currentTime;
      const dur = Number.isFinite(video.duration) ? video.duration : 0;
      for (const seg of sponsorSegments) {
        if (t >= seg.start && t < seg.end - 0.35) {
          const key = `${activeVideoId}:${seg.start.toFixed(1)}`;
          if (lastSkippedSegmentKey !== key) {
            lastSkippedSegmentKey = key;
            incrementBlocked(1);
            if (dur > 4 && seg.end >= dur - 0.8 && settings.autoNext && !settings.loopVideo && observedPlaybackForVid === activeVideoId) {
              triggerAutoNext(activeVideoId);
            } else {
              video.currentTime = seg.end;
            }
          }
          break;
        }
      }
    }

    if (settings.antiPause) {
      const confirmDialog = document.querySelector(
        "yt-confirm-dialog-renderer tp-yt-paper-button#confirm-button, yt-confirm-dialog-renderer yt-button-renderer#confirm-button button"
      );
      if (confirmDialog && confirmDialog.offsetParent !== null) {
        confirmDialog.click();
        if (video && video.paused) video.play().catch(() => {});
      }
    }

    if (video && !isAdShowing) {
      if (settings.loopVideo && video.ended) {
        video.currentTime = 0;
        video.play().catch(() => {});
      } else if (settings.autoNext && activeVideoId && observedPlaybackForVid === activeVideoId && Date.now() - videoChangedAt > 2500) {
        const toggle = document.querySelector('.ytp-autonav-toggle-button[aria-checked="false"]');
        if (toggle && toggle.offsetParent !== null) toggle.click();

        const path = window.location.pathname || "";
        const isWatchOrMusic = path === "/watch" || window.location.hostname === "music.youtube.com";
        const genuinelyEnded = Boolean(
          video.ended &&
            Number.isFinite(video.duration) &&
            video.duration > 4 &&
            video.currentTime >= video.duration - 0.5
        );
        if (isWatchOrMusic && genuinelyEnded) {
          if (!endedDetectedAt) endedDetectedAt = Date.now();
          if (Date.now() - endedDetectedAt >= 1800) {
            triggerAutoNext(activeVideoId);
          }
        } else {
          endedDetectedAt = 0;
        }
      }
    }
  }

  function checkNavigationChange() {
    const vid = getCurrentVideoId();
    if (vid && vid !== activeVideoId) {
      activeVideoId = vid;
      videoChangedAt = Date.now();
      observedPlaybackForVid = null;
      wasMutedBeforeAd = null;
      endedDetectedAt = 0;
      void fetchSponsorSegments(vid);
    } else if (!vid) {
      activeVideoId = null;
      observedPlaybackForVid = null;
      sponsorSegments = [];
      endedDetectedAt = 0;
    }
  }

  window.addEventListener("yt-navigate-finish", checkNavigationChange);
  window.addEventListener("popstate", checkNavigationChange);

  window.setInterval(() => {
    checkNavigationChange();
    handleAdFallbackAndSponsorBlock();
  }, 350);
})();
