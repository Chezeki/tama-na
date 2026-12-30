// What each address means. Fix this file when a site changes its links.
// free: leave it alone. feed: cover it. lock: one item, no scrolling. go: send somewhere else.
function tamanaRoute(host, path, query) {
  const p = path.replace(/\/+$/, "") || "/";
  let m;
  if (/instagram\.com$/.test(host)) {
    if ((m = p.match(/^\/reels\/([\w-]{6,})$/))) return { app: "instagram", go: "/reel/" + m[1] + "/" };
    if (/^\/reels(\/|$)/.test(p)) return { app: "instagram", go: "/direct/inbox/" };
    if (p === "/") return { app: "instagram", mode: "feed", stories: true, messages: "/direct/inbox/" };
    if (/^\/explore(\/|$)/.test(p) && !/^\/explore\/search/.test(p)) return { app: "instagram", mode: "lock", item: "explore" };
    if ((m = p.match(/^\/(?:[\w.]+\/)?reel\/([\w-]+)/))) return { app: "instagram", mode: "lock", item: m[1] };
    return { app: "instagram", mode: "free" };
  }
  if (/youtube\.com$/.test(host)) {
    if ((m = p.match(/^\/shorts\/([\w-]+)$/))) return { app: "youtube", go: "/watch?v=" + m[1] };
    if (p === "/shorts") return { app: "youtube", go: "/" };
    return { app: "youtube", mode: "free" };
  }
  if (/tiktok\.com$/.test(host)) {
    if ((m = p.match(/^\/@[^/]+\/(?:video|photo)\/(\d+)$/))) return { app: "tiktok", mode: "lock", item: m[1] };
    if (/^(\/[a-z]{2,3}(-[A-Za-z]{2,4}){0,2}(?=\/)|\/[a-z]{2}(-[A-Za-z]{2})?)?(\/|\/foryou|\/following|\/friends|\/explore|\/live|\/shortdrama)?$/.test(p) && !/^\/(messages|search|@)/.test(p))
      return { app: "tiktok", mode: "feed", messages: "/messages" };
    return { app: "tiktok", mode: "free" };
  }
  if (/facebook\.com$/.test(host)) {
    if (p === "/" || p === "/home.php") return { app: "facebook", key: "facebook_feed", mode: "feed", stories: true, messages: "/messages/t/" };
    if ((m = p.match(/^\/reel\/(\d+)/))) return { app: "facebook", mode: "lock", item: m[1] };
    if (/^\/(reel|reels|video)$/.test(p) || p === "/watch" && !/[?&]v=/.test(query || "")) return { app: "facebook", mode: "feed", messages: "/messages/t/" };
    return { app: "facebook", mode: "free" };
  }
  return { mode: "free" };
}
if (typeof module !== "undefined") module.exports = tamanaRoute;
