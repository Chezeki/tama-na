const APPS = [["instagram", "Instagram", "Feed and Reels are gone, Explore can't scroll. Messages and stories stay."],
  ["tiktok", "TikTok", "The feeds are gone. Messages, search and single videos stay."],
  ["youtube", "YouTube Shorts", "Shorts are hidden, or open as a normal video if someone sends you one. Long videos are never limited."],
  ["facebook", "Facebook Reels", "Reels are gone. A single one you open plays on its own."],
  ["facebook_feed", "Facebook wall", "Covers the feed on Home. Leave this off if you still need group announcements."]];
const $ = id => document.getElementById(id);
const d = new Date(), today = d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0");
const WAIT = 10 * 60 * 1000;
const isOn = (v, id) => v === undefined ? id !== "facebook_feed" : typeof v === "number" ? Date.now() < v : v !== false;
chrome.storage.local.get(["apps", "note", "days"], ({ apps = {}, note = "", days = {} }) => {
  $("apps").innerHTML = APPS.map(a => `<label><span><b>${a[1]}</b><small>${a[2]}</small><em data-l="${a[0]}"></em></span><input type="checkbox" role="switch" aria-label="${a[1]}" data-a="${a[0]}"><i></i></label>`).join("");
  const draw = () => {
    let n = 0;
    for (const [id] of APPS) {
      const on = isOn(apps[id], id), left = typeof apps[id] === "number" ? apps[id] - Date.now() : 0;
      n += on && id !== "facebook_feed";
      document.querySelector(`[data-a=${id}]`).checked = on;
      document.querySelector(`[data-l=${id}]`).textContent = left > 0 ? `Off in ${Math.floor(left / 60000)}:${String(Math.floor(left / 1000) % 60).padStart(2, "0")}. Tap to cancel.` : "";
    }
    $("status").textContent = n ? "On guard on " + n + (n === 1 ? " site" : " sites") : "Every site is switched off";
  };
  draw(); setInterval(draw, 1000);
  $("apps").addEventListener("change", e => {
    const id = e.target.dataset.a, v = apps[id];
    apps[id] = typeof v === "number" || !isOn(v, id) ? true : Date.now() + WAIT;   // pending or off: turn on. On: start the wait.
    chrome.storage.local.set({ apps }); draw();
  });
  $("note").value = note;
  $("note").addEventListener("input", e => chrome.storage.local.set({ note: e.target.value }));
  const t = days[today] || {}; $("feeds").textContent = t.feeds || 0; $("swipes").textContent = t.swipes || 0;
});
