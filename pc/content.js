(() => {
  const LINES = {
    instagram: "That's the end of the feed. Stories are up top.",
    facebook: "That's the end of the feed. The rest of Facebook still works.",
    tiktok: "No For You page today. Messages and search still work."
  };
  const root = document.documentElement;
  let settings = { apps: {}, note: "" }, ready = false, route = { mode: "free" }, seen = "", item = null, clickAt = 0, moved = false;
  let host, card, toastTimer, lastSwipe = 0;

  // true or missing: on. false: off. A number: on until that time.
  const isOn = app => { const v = settings.apps[app]; if (v === undefined) return app !== "facebook_feed"; return typeof v === "number" ? Date.now() < v : v !== false; };
  const day = () => { const d = new Date(); return d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0"); };
  function count(what) {
    chrome.storage.local.get("days", ({ days = {} }) => {
      const t = days[day()] || (days[day()] = { feeds: 0, swipes: 0 });
      t[what]++;
      for (const k of Object.keys(days).sort().slice(0, -30)) delete days[k];
      chrome.storage.local.set({ days });
    });
  }

  chrome.storage.local.get(["apps", "note"], v => { settings = { apps: v.apps || {}, note: v.note || "" }; ready = true; tick(); });
  chrome.storage.onChanged.addListener(c => {
    if (c.apps) settings.apps = c.apps.newValue || {};
    if (c.note) settings.note = c.note.newValue || "";
    if (c.apps || c.note) { seen = ""; tick(); }
  });

  function build() {
    host = document.createElement("div");
    host.id = "tama-na";
    const sh = host.attachShadow({ mode: "open" });
    sh.innerHTML = `<style>
      :host{all:initial}
      #card{position:fixed;z-index:90;display:none;box-sizing:border-box;padding:24px;background:#1B1A17;color:#FFF6DF;flex-direction:column;align-items:center;justify-content:center;text-align:center;font:17px/1.45 "Segoe UI",system-ui,sans-serif;border-radius:16px;overflow:hidden}
      svg{width:64px;flex:none;margin-bottom:20px}
      h1{font:800 38px/1 Bricolage,"Segoe UI",sans-serif;letter-spacing:-.02em;color:#FFC22E;margin:0 0 10px}
      p{margin:0 0 24px;max-width:30ch;overflow-wrap:anywhere}
      a{background:#FFC22E;color:#1B1A17;font-weight:700;text-decoration:none;padding:13px 24px;border-radius:12px}
      a:focus-visible{outline:3px solid #FFF6DF;outline-offset:3px}
      #toast{position:fixed;z-index:2147483647;left:50%;top:42%;transform:translate(-50%,-50%);background:#1B1A17;color:#FFC22E;font:700 17px "Segoe UI",system-ui,sans-serif;padding:15px 24px;border-radius:14px;display:none;pointer-events:none}
    </style><div id="card" role="region" aria-label="Tama Na"><svg viewBox="0 0 38 54" aria-hidden="true"><g fill="#FFF6DF"><rect width="38" height="12" rx="3.2"/><rect x="4" y="14.5" width="30" height="11" rx="3.2"/><rect x="8" y="28" width="22" height="10" rx="3.2"/></g><circle cx="19" cy="47.5" r="6.2" fill="#E5383B"/></svg><h1>Tama na.</h1><p></p><a>Go to messages</a></div><div id="toast"></div>`;
    card = sh.getElementById("card");
    root.appendChild(host);
  }

  function toast(text) {
    const t = host.shadowRoot.getElementById("toast");
    t.textContent = text; t.style.display = "block";
    clearTimeout(toastTimer); toastTimer = setTimeout(() => { t.style.display = "none"; }, 1200);
  }

  // Bottom of the stories row, or 0.
  function storiesBottom(main) {
    let bottom = 0;
    for (const el of main.querySelectorAll('[aria-label^="Story by" i], [aria-label="Stories" i], [aria-label*="\u2019s story" i], [aria-label*="\'s story" i], a[href*="/stories/"], [role="menu"] canvas')) {
      if (el.closest("article")) continue;
      let r = el.getBoundingClientRect();
      if (!r.width || r.top > innerHeight * 0.55 || r.height > 340) continue;
      for (let p = el.parentElement; p && p !== main; p = p.parentElement) {
        const q = p.getBoundingClientRect();
        if (q.height > 340) break;
        if (q.bottom > r.bottom) r = q;
      }
      bottom = Math.max(bottom, r.bottom);
    }
    return bottom;
  }

  function dialogOpen() {
    return [...document.querySelectorAll('[role="dialog"]')].some(d => { const r = d.getBoundingClientRect(); return r.width > 200 && r.height > 150; });
  }

  function place() {
    if (route.mode !== "feed" && !moved || dialogOpen()) { card.style.display = "none"; return; }
    const main = document.querySelector('main, [role="main"], #main-content-homepage_hot');
    let box = main && main.getBoundingClientRect();
    if (!box || box.width < 280) box = { left: 0, right: innerWidth, top: 0 };
    let top = Math.max(0, box.top, /facebook/.test(location.host) ? 56 : 0);
    if (route.stories && main) top = Math.max(top, storiesBottom(main) + 8);
    Object.assign(card.style, { display: "flex", left: Math.max(0, box.left) + "px", width: Math.min(innerWidth, box.right) - Math.max(0, box.left) + "px", top: top + "px", height: Math.max(180, innerHeight - top - 8) + "px" });
    card.querySelector("p").textContent = settings.note.trim() || (moved ? "You were sent one. That was the one." : LINES[route.app] || "");
    const a = card.querySelector("a");
    a.href = route.messages || { instagram: "/direct/inbox/", tiktok: "/messages", facebook: "/messages/t/" }[route.app];
    for (const v of document.querySelectorAll("video")) if (!v.paused) v.pause();
    if (scrollY > 0) scrollTo(0, 0);
  }

  function tick() {
    if (!ready) return;
    if (!host) build();
    if (!host.isConnected) root.appendChild(host);
    const url = location.pathname + location.search + isOn(tamanaRoute(location.hostname, "/", "").app) + isOn("facebook_feed");
    if (url !== seen) {
      seen = url;
      const next = tamanaRoute(location.hostname, location.pathname, location.search);
      if (!isOn(next.key || next.app)) { route = { app: next.app, mode: "free" }; item = null; moved = false; }
      else if (next.go) { count("feeds"); location.replace(next.go); return; }
      else {
        // The next reel started by itself: that is a feed again.
        moved = next.mode === "lock" && item && next.item !== item && next.item !== "explore" && item !== "explore" && Date.now() - clickAt > 1500;
        if (next.mode === "feed" && route.mode !== "feed" || moved) count("feeds");
        if (!moved) item = next.mode === "lock" ? next.item : null;
        route = next;
      }
      root.toggleAttribute("data-tamana", isOn(route.app));
      if (isOn(route.app)) root.setAttribute("data-tamana", route.app || "");
      root.setAttribute("data-tamana-mode", route.mode);
    }
    place();
  }

  // ---- scroll lock. Works even if every selector above breaks.
  function innerScroller(el) {
    for (; el && el !== document.body && el !== root; el = el.parentElement) {
      const s = getComputedStyle(el);
      if (/(auto|scroll)/.test(s.overflowY) && el.scrollHeight > el.clientHeight + 2) return el;
    }
    return null;
  }
  const locked = t => {
    if (route.mode === "free") return false;
    const box = innerScroller(t);
    return !box || !!box.querySelector("video, article");   // comments and side panels may scroll
  };
  const typing = t => t && (t.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName));
  function stop(e) {
    e.preventDefault(); e.stopImmediatePropagation();
    if (Date.now() - lastSwipe > 700) { lastSwipe = Date.now(); count("swipes"); if (route.mode === "lock") toast(route.item === "explore" ? "No scrolling here" : "Just this one"); }
  }
  const real = e => e.composedPath()[0];
  addEventListener("wheel", e => { if (!e.ctrlKey && Math.abs(e.deltaY) > Math.abs(e.deltaX) && real(e) instanceof Element && locked(real(e))) stop(e); }, { capture: true, passive: false });
  addEventListener("touchmove", e => { if (real(e) instanceof Element && locked(real(e))) stop(e); }, { capture: true, passive: false });
  addEventListener("keydown", e => {
    if (route.mode === "free" || typing(real(e)) || e.ctrlKey || e.metaKey || e.altKey) return;
    if (/^(ArrowDown|ArrowUp|PageDown|PageUp|End)$/.test(e.key) || e.key === " " && route.mode === "feed" && real(e) === document.body) stop(e);
  }, true);
  addEventListener("scroll", () => { if (route.mode !== "free" && scrollY > 0) scrollTo(0, 0); }, true);
  addEventListener("click", e => { if (e.isTrusted) clickAt = Date.now(); }, true);
  addEventListener("popstate", () => { clickAt = Date.now(); tick(); });
  addEventListener("resize", tick);
  setInterval(tick, 300);
})();
