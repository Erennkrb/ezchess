// Downloads lichess' open-source piece sets (SVG) and board textures from the lila GitHub repo
// and rasterises the pieces to PNG, for building/testing ezchess' piece library.
//   node tools/render_lichess_assets.mjs <out-dir>
// Needs @resvg/resvg-js: npm install it somewhere and point RESVG_DIR at that folder.
import { createRequire } from "node:module";
import fs from "node:fs";
import path from "node:path";

const { Resvg } = createRequire(path.join(process.env.RESVG_DIR ?? ".", "x.js"))("@resvg/resvg-js");

const out = process.argv[2] ?? "build/lichess-assets";
const RAW = "https://raw.githubusercontent.com/lichess-org/lila/master/public";
const SKIP = new Set(["disguised", "letter", "shapes"]); // not real piece shapes
const BOARDS = ["brown.png", "blue.png", "green.png", "ic.png", "purple.png", "blue2.jpg", "blue3.jpg",
  "blue-marble.jpg", "canvas2.jpg", "wood.jpg", "wood2.jpg", "wood3.jpg", "wood4.jpg", "maple.jpg", "maple2.jpg",
  "leather.jpg", "marble.jpg", "metal.jpg", "olive.jpg", "grey.jpg", "green-plastic.png", "pink-pyramid.png",
  "purple-diag.png", "horsey.jpg"];

const sets = JSON.parse(await (await fetch("https://api.github.com/repos/lichess-org/lila/contents/public/piece")).text())
  .map(e => e.name).filter(n => !SKIP.has(n));

async function get(url) {
  for (let i = 0; i < 4; i++) {
    const r = await fetch(url);
    if (r.ok) return Buffer.from(await r.arrayBuffer());
    if (r.status === 404) return null;
    await new Promise(res => setTimeout(res, 2000));
  }
  return null;
}

fs.mkdirSync(path.join(out, "boards"), { recursive: true });
for (const b of BOARDS) {
  const f = path.join(out, "boards", b);
  if (fs.existsSync(f)) continue;
  const data = await get(`${RAW}/images/board/${b}`);
  if (data) fs.writeFileSync(f, data); else console.log("no board", b);
}
for (const s of sets) {
  const dir = path.join(out, "pieces", s);
  fs.mkdirSync(dir, { recursive: true });
  for (const c of "wb") for (const p of "PNBRQK") {
    const f = path.join(dir, `${c}${p}.png`);
    if (fs.existsSync(f)) continue;
    const svg = await get(`${RAW}/piece/${s}/${c}${p}.svg`);
    if (!svg) { console.log("missing", s, c + p); continue; }
    try {
      const png = new Resvg(svg, { fitTo: { mode: "width", value: 200 } }).render().asPng();
      fs.writeFileSync(f, png);
    } catch (e) { console.log("render failed", s, c + p, e.message); }
  }
  console.log("set", s);
}
