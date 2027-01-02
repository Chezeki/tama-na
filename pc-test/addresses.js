// What the PC version should do with each TikTok address. Shared by the quick check and the browser check.
const feed = ["", "foryou", "following", "friends", "explore", "live", "shortdrama"];
const langs = ["en", "de", "ja", "pt-BR", "zh-Hans", "zh-Hant-TW", "zh-hant-tw", "es-419", "fil", "fil-PH", "ceb", "ceb-PH"];
const cases = [["/", "feed"], ...feed.slice(1).flatMap(f => [["/" + f, "feed"], ["/" + f + "/", "feed"]])];
for (const l of langs) {
  for (const f of feed) cases.push([`/${l}/${f}`, "feed"]);
  cases.push([`/${l}`, "feed"], [`/${l}/messages`, "free"], [`/${l}/search`, "free"], [`/${l}/@ana`, "free"]);
}
// Hashtags called "live" or "friends" are not the feeds with the same name.
for (const t of ["live", "friends", "explore", "following", "foryou", "cats"]) cases.push(["/tag/" + t, "free"]);
for (const p of ["/messages", "/search", "/search?q=cats", "/@ana", "/@fil", "/@ana/live", "/about", "/faq", "/tag", "/shop", "/upload", "/music/song-123", "/faq-us", "/ads-info"]) cases.push([p, "free"]);
cases.push(["/@ana/video/1234567", "lock"], ["/@ana/photo/1234567", "lock"]);
module.exports = { cases };
