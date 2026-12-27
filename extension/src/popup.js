const DEFAULTS = {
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
  blockedCount: 0
};

const ids = ["enabled", "autoNext", "sponsorBlock", "antiPause", "loopVideo", "hideShorts", "hideComments", "focusMode", "ambientMode", "continueWatching", "premiumUi"];

chrome.storage.local.get(DEFAULTS, (res) => {
  const data = { ...DEFAULTS, ...(res || {}) };
  document.getElementById("blockedCount").textContent = String(data.blockedCount || 0);
  for (const id of ids) {
    const el = document.getElementById(id);
    if (el) {
      el.checked = Boolean(data[id]);
      el.addEventListener("change", () => {
        chrome.storage.local.set({ [id]: el.checked });
      });
    }
  }
});

chrome.storage.onChanged.addListener((changes) => {
  if (changes.blockedCount) {
    document.getElementById("blockedCount").textContent = String(changes.blockedCount.newValue || 0);
  }
});

document.getElementById("resetStats").addEventListener("click", () => {
  chrome.storage.local.set({ blockedCount: 0 });
  document.getElementById("blockedCount").textContent = "0";
});
