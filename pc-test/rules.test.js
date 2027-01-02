// node pc-test/rules.test.js
const route = require("../pc/rules.js"), { cases } = require("./addresses.js");
let bad = 0;
for (const [address, want] of cases) {
  const u = new URL(address, "https://www.tiktok.com"), got = route(u.hostname, u.pathname, u.search).mode;
  if (got !== want) { bad++; console.log(`FAIL ${address}: ${got}, should be ${want}`); }
}
console.log(`${cases.length - bad} of ${cases.length} TikTok addresses right`);
process.exitCode = bad ? 1 : 0;
