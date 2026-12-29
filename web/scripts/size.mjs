// Prints compressed script sizes and fails if the first load passes 200 KB.
import { readdirSync, readFileSync } from "node:fs";
import { gzipSync } from "node:zlib";
const html = readFileSync("dist/index.html", "utf8");
let first = 0;
for (const f of readdirSync("dist/assets").filter((f) => f.endsWith(".js"))) {
  const kb = gzipSync(readFileSync(`dist/assets/${f}`)).length / 1024;
  const initial = html.includes(f);
  if (initial) first += kb;
  console.log(`${kb.toFixed(1).padStart(7)} KB  ${initial ? "first load" : "on demand "}  ${f}`);
}
console.log(`First load: ${first.toFixed(1)} KB of 200 KB`);
process.exit(first > 200 ? 1 : 0);
