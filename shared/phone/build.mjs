// Bundles the page into the one file the TV serves. Run "npm run build" after a change and commit the result.
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { rolldown } from "rolldown";
const here = new URL(".", import.meta.url), at = (p) => new URL(p, here);
const bundle = await rolldown({ input: at("page.js").pathname.replace(/^\/(\w:)/, "$1").replaceAll("%20", " ") });
const { output } = await bundle.generate({ format: "iife", minify: true });
const mark = readFileSync(at("../../android/core-design/src/main/res/drawable/airtime_mark.xml"), "utf8");
const paths = [...mark.matchAll(/android:pathData="([^"]+)"/g)].map((m) => `<path d="${m[1]}"/>`).join("");
// The paths sit where the icon has them, so the view starts there too.
const [, x, y] = mark.match(/translateX="-([\d.]+)" android:translateY="-([\d.]+)"/);
const box = `${x} ${y} ${mark.match(/viewportWidth="([\d.]+)"/)[1]} ${mark.match(/viewportHeight="([\d.]+)"/)[1]}`;
const script = output[0].code.trim().replaceAll("</script", "<\\/script");
const html = readFileSync(at("page.html"), "utf8").replace("0 0 79 72", box).replace("MARK", paths).replace("SCRIPT", () => script);
const out = at("../../android/app-tv/src/main/assets/");
mkdirSync(out, { recursive: true });
writeFileSync(new URL("phone.html", out), html);
console.log(`phone.html ${(html.length / 1024).toFixed(1)} KB`);
