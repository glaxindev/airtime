// Writes the design tokens for Android and web from tokens.json, after checking contrast.
// Usage: node generate.mjs [--check]     --check fails if the generated files are out of date.
import { readFileSync, writeFileSync } from "node:fs";

const here = (p) => new URL(p, import.meta.url);
const t = JSON.parse(readFileSync(here("tokens.json"), "utf8"));
const note = "Generated from shared/tokens/tokens.json by generate.mjs. Do not edit.";
const camel = (s) => s.replace(/-(\w)/g, (_, c) => c.toUpperCase());
const pascal = (s) => camel(s).replace(/^./, (c) => c.toUpperCase());

const light = (hex) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255).map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4)).reduce((sum, c, i) => sum + c * [0.2126, 0.7152, 0.0722][i], 0);
const contrast = (a, b) => { const [x, y] = [light(a), light(b)].sort((p, q) => q - p); return (x + 0.05) / (y + 0.05); };
for (const [name, c] of Object.entries(t.color)) for (const [a, b, min] of t.contrast) {
  const got = contrast(c[a], c[b]);
  if (got < min) { console.error(`${name}: ${a} on ${b} is ${got.toFixed(2)}, needs ${min}`); process.exit(1); }
}

const colors = Object.keys(t.color.dark);
const kotlin = `// ${note}
package app.airtime.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class AirtimeColors(
${colors.map((c) => `    val ${camel(c)}: Color,`).join("\n")}
)

${Object.entries({ dark: t.color.dark }).map(([name, c]) => `val ${pascal(name)}Colors = AirtimeColors(\n${colors.map((k) => `    ${camel(k)} = Color(0xFF${c[k].slice(1)}),`).join("\n")}\n)`).join("\n\n")}

/** [spacing] is in em. */
data class TypeSize(val size: TextUnit, val line: TextUnit, val weight: Int, val spacing: Float)

${Object.entries({ tv: t.type.tv }).map(([name, s]) => `object ${pascal(name)}Type {\n${Object.entries(s).map(([k, [size, line, weight, spacing]]) => `    val ${k} = TypeSize(${size}.sp, ${line}.sp, ${weight}, ${spacing}f)`).join("\n")}\n}`).join("\n\n")}

object Radius {
${Object.entries(t.radius).map(([k, v]) => `    val ${k} = ${v}.dp`).join("\n")}
}

object Space {
${Object.entries(t.space).map(([k, v]) => `    val s${k} = ${v}.dp`).join("\n")}
}

object TvCanvas {
    val side = ${t.tv.side}.dp
    val edge = ${t.tv.edge}.dp
}

/** Milliseconds. */
object Motion {
${Object.entries(t.motion).map(([k, v]) => `    const val ${camel(k)} = ${v}`).join("\n")}
}

object Focus {
    const val card = ${t.focus.scale}f
    const val button = ${t.focus.button}f
    const val item = ${t.focus.item}f
    val ring = ${t.focus.ring}.dp
}

val MinTouch = ${t.touch}.dp
`;

const vars = (c, pad) => colors.map((k) => `${pad}--color-${k.replace("text-", "")}: ${c[k].toLowerCase()};`).join("\n");
const css = `/* ${note} */
@theme {
  --color-black: #000;
${vars(t.color.dark, "  ")}
${Object.entries(t.radius).map(([k, v]) => `  --radius-${k}: ${v}px;`).join("\n")}
${Object.entries(t.type.web).map(([k, [size, line, weight, spacing]]) => `  --text-${k}: ${size / 16}rem;\n  --text-${k}--line-height: ${line / 16}rem;\n  --text-${k}--font-weight: ${weight};\n  --text-${k}--letter-spacing: ${spacing}em;`).join("\n")}
${Object.entries(t.motion).map(([k, v]) => `  --duration-${k}: ${v}ms;`).join("\n")}
}
:root[data-theme="light"] {
${vars(t.color.light, "  ")}
}
`;

let stale = 0;
for (const [path, text] of [["../../android/core-design/src/main/kotlin/app/airtime/design/Tokens.kt", kotlin], ["../../web/src/tokens.css", css]]) {
  let old = "";
  try { old = readFileSync(here(path), "utf8").replaceAll("\r\n", "\n"); } catch { /* first run */ }
  if (old === text) continue;
  if (process.argv.includes("--check")) { console.error(`Out of date: ${path}`); stale = 1; } else { writeFileSync(here(path), text); console.log(`Wrote ${path}`); }
}
process.exit(stale);
