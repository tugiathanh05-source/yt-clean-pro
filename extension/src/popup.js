const DEFAULTS = {
  enabled: true,
  sponsorBlock: true,
  antiPause: true,
  hideShorts: false,
  blockedCount: 0
};

const ids = ["enabled", "sponsorBlock", "antiPause", "hideShorts"];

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
