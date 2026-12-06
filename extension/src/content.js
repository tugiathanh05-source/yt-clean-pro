// Layer 3: Smart Fallback Ad Skipper + SponsorBlock + Anti-Pause + Stats Sync
(function () {
  "use strict";

  const DEFAULT_SETTINGS = {
    enabled: true,
    sponsorBlock: true,
    antiPause: true,
    hideShorts: false,
    blockedCount: 0
  };

  let settings = { ...DEFAULT_SETTINGS };
  let activeVideoId = null;
  let sponsorSegments = [];
  let lastSkippedSegmentKey = null;
  let wasMutedBeforeAd = null;
  let prevPlaybackRate = 1;

  function syncSettingsToMainWorld() {
    window.dispatchEvent(
      new CustomEvent("ytclean:config", { detail: { enabled: settings.enabled } })
    );
    document.documentElement.classList.toggle("ytclean-hide-shorts", Boolean(settings.hideShorts));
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

  // Load persisted settings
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
    } catch (_) {
      // Offline or no segments for this video
    }
  }

  function handleAdFallbackAndSponsorBlock() {
    if (!settings.enabled) return;

    const player = document.getElementById("movie_player");
    const video = document.querySelector("video.html5-main-video");

    // 1. Detect SSAI / fallback video ad state
    const isAdShowing = Boolean(
      player &&
        (player.classList.contains("ad-showing") ||
          player.classList.contains("ad-interrupting"))
    );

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
      // Restore normal audio & playback speed immediately after ad ends
      video.muted = wasMutedBeforeAd;
      try {
        video.playbackRate = prevPlaybackRate || 1;
      } catch (_) {}
      wasMutedBeforeAd = null;
    }

    // 2. SponsorBlock automatic segment skipping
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

    // 3. Anti-Pause ("Video paused. Continue watching?")
    if (settings.antiPause) {
      const confirmDialog = document.querySelector(
        "yt-confirm-dialog-renderer tp-yt-paper-button#confirm-button, yt-confirm-dialog-renderer yt-button-renderer#confirm-button button"
      );
      if (confirmDialog && confirmDialog.offsetParent !== null) {
        confirmDialog.click();
        if (video && video.paused) {
          video.play().catch(() => {});
        }
      }
    }
  }

  function checkNavigationChange() {
    const vid = getCurrentVideoId();
    if (vid && vid !== activeVideoId) {
      activeVideoId = vid;
      void fetchSponsorSegments(vid);
    } else if (!vid) {
      activeVideoId = null;
      sponsorSegments = [];
    }
  }

  window.addEventListener("yt-navigate-finish", checkNavigationChange);
  window.addEventListener("popstate", checkNavigationChange);

  // Lightweight 250ms loop — negligible CPU, instant response
  window.setInterval(() => {
    checkNavigationChange();
    handleAdFallbackAndSponsorBlock();
  }, 250);
})();
