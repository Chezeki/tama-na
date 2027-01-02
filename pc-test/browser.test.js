// Loads the real extension in a real browser and opens made-up pages at TikTok's addresses. Nothing reaches TikTok.
// node pc-test/browser.test.js   (needs Playwright with its Chromium)
const { chromium } = require("playwright"), fs = require("fs"), os = require("os"), path = require("path");
const { cases } = require("./addresses.js");
const PAGE = `<!doctype html><meta charset="utf-8"><body style="margin:0"><main id="main-content-homepage_hot">
${Array.from({ length: 12 }, (_, i) => `<article data-e2e="recommend-list-item-container" style="height:900px">Video ${i}</article>`).join("")}
<div style="height:9000px">More</div></main></body>`;
(async () => {
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), "tamana-")), pc = path.join(__dirname, "..", "pc");
  const ctx = await chromium.launchPersistentContext(profile, { channel: "chromium", headless: true, viewport: { width: 1280, height: 800 },
    args: [`--disable-extensions-except=${pc}`, `--load-extension=${pc}`] });
  await ctx.route("**/*", r => /^https?:/.test(r.request().url()) ? r.fulfill({ contentType: "text/html", body: PAGE }) : r.continue());
  const first = await ctx.newPage(), page = first;
  console.log(`${process.platform}, browser ${ctx.browser()?.version() || await page.evaluate(() => navigator.userAgent)}`);
  let bad = 0, n = 0;
  const check = (what, ok, more = "") => { n++; if (!ok) { bad++; console.log("FAIL", what, more); } };
  const state = (page = first) => page.evaluate(() => {
    const c = document.getElementById("tama-na")?.shadowRoot.getElementById("card"), r = c?.getBoundingClientRect();
    return { mode: document.documentElement.dataset.tamanaMode, covered: !!c && getComputedStyle(c).display !== "none" && r.width > 900 && r.height > 600,
      link: c?.querySelector("a").getAttribute("href"), y: scrollY };
  });
  const open = async (a, page = first) => { await page.goto("https://www.tiktok.com" + a); await page.waitForSelector("html[data-tamana-mode]", { state: "attached", timeout: 5000 }); };
  // Windows glides to where it is going and can be slow about it: a page that may move gets 3 seconds, one that may not is watched for 0.6.
  const scroll = async (page = first, may = false) => {
    await page.mouse.move(640, 400); await page.mouse.wheel(0, 700);
    if (may) await page.waitForFunction(() => scrollY > 0, null, { timeout: 3000 }).catch(() => {}); else await page.waitForTimeout(600);
    return (await state(page)).y;
  };
  const left = [...cases];
  await Promise.all([first, ...await Promise.all([1, 2, 3].map(() => ctx.newPage()))].map(async tab => {
    for (let c; c = left.shift();) {
      const [a, want] = c;
      await open(a, tab);
      const s = await state(tab), y = await scroll(tab, want === "free");
      check(a, s.mode === want && s.covered === (want === "feed") && (want === "free" ? y > 0 : y === 0), JSON.stringify({ want, ...s, y }));
      if (want === "feed") check(a + " messages button", s.link === "/messages", s.link);
    }
  }));
  await first.bringToFront();
  // TikTok changes pages without loading again.
  await open("/fil-PH/messages");
  for (const [a, covered] of [["/fil-PH/foryou", true], ["/fil-PH/search", false], ["/fil-PH/", true], ["/tag/live", false]]) {
    await page.evaluate(a => history.pushState({}, "", a), a); await page.waitForTimeout(700);
    check("moving to " + a, (await state()).covered === covered);
  }
  // The popup's switch: turning TikTok off waits 10 minutes, and a wait that is over means off.
  await open("/@ana");
  await page.goto("chrome://extensions");
  const id = await page.evaluate(async () => (await chrome.developerPrivate.getExtensionsInfo()).find(e => e.name === "Tama Na").id);
  const pop = await ctx.newPage(); await pop.goto(`chrome-extension://${id}/popup.html`);
  await pop.locator('label:has([data-a="tiktok"])').click();
  await open("/fil/"); check("still covered during the 10 minutes", (await state()).covered);
  await pop.evaluate(() => chrome.storage.local.set({ apps: { tiktok: Date.now() - 1 } }));
  await page.waitForTimeout(700); check("switched off", !(await state()).covered && await scroll(first, true) > 0);
  await pop.evaluate(() => chrome.storage.local.set({ apps: { tiktok: true } }));
  await page.waitForTimeout(700); check("switched on again", (await state()).covered);
  await ctx.close(); fs.rmSync(profile, { recursive: true, force: true, maxRetries: 5 });
  console.log(`${n - bad} of ${n} browser checks passed`);
  process.exitCode = bad ? 1 : 0;
})().catch(e => { console.error(e); process.exit(1); });
