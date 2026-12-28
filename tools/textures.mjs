// Draws all textures. Run: node tools/textures.mjs
import fs from "node:fs";
import path from "node:path";
import zlib from "node:zlib";

const OUT = path.join(import.meta.dirname, "../src/main/resources/assets/biogenic/textures");
const CRC = Array.from({ length: 256 }, (_, n) => { for (let k = 0; k < 8; k++) n = n & 1 ? 0xedb88320 ^ (n >>> 1) : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0 >>> 0; for (const x of b) c = CRC[(c ^ x) & 255] ^ (c >>> 8); return ~c >>> 0; };
const chunk = (type, data) => {
  const body = Buffer.concat([Buffer.from(type), data]), out = Buffer.alloc(body.length + 8);
  out.writeUInt32BE(data.length); body.copy(out, 4); out.writeUInt32BE(crc(body), body.length + 4); return out;
};
const rgb = hex => [parseInt(hex.slice(1, 3), 16), parseInt(hex.slice(3, 5), 16), parseInt(hex.slice(5, 7), 16), hex.length > 7 ? parseInt(hex.slice(7, 9), 16) : 255];

class Image {
  constructor(w = 16, h = 16) { this.w = w; this.h = h; this.d = Buffer.alloc(w * h * 4); }
  px(x, y, c) { if (x >= 0 && y >= 0 && x < this.w && y < this.h) this.d.set(rgb(c), (y * this.w + x) * 4); return this; }
  rect(x, y, w, h, c) { for (let j = y; j < y + h; j++) for (let i = x; i < x + w; i++) this.px(i, j, c); return this; }
  frame(x, y, w, h, light, dark) { this.rect(x, y, w, 1, light).rect(x, y, 1, h, light).rect(x, y + h - 1, w, 1, dark).rect(x + w - 1, y, 1, h, dark); return this; }
  // Small brightness changes keep flat areas from looking like plastic.
  noise(amount, seed = 1) {
    let s = seed;
    for (let i = 0; i < this.w * this.h; i++) {
      s = (s * 1103515245 + 12345) & 0x7fffffff;
      const n = Math.round(((s >> 16) % 100 / 100 - 0.5) * amount);
      if (this.d[i * 4 + 3]) for (let k = 0; k < 3; k++) this.d[i * 4 + k] = Math.max(0, Math.min(255, this.d[i * 4 + k] + n));
    }
    return this;
  }
  art(rows, colors, x0 = 0, y0 = 0) { rows.forEach((r, y) => [...r].forEach((c, x) => colors[c] && this.px(x + x0, y + y0, colors[c]))); return this; }
  save(name) {
    const raw = Buffer.alloc((this.w * 4 + 1) * this.h);
    for (let y = 0; y < this.h; y++) this.d.copy(raw, y * (this.w * 4 + 1) + 1, y * this.w * 4, (y + 1) * this.w * 4);
    const head = Buffer.alloc(13); head.writeUInt32BE(this.w); head.writeUInt32BE(this.h, 4); head.set([8, 6, 0, 0, 0], 8);
    const file = path.join(OUT, name + ".png"); fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk("IHDR", head), chunk("IDAT", zlib.deflateSync(raw)), chunk("IEND", Buffer.alloc(0))]));
  }
}

const M = { hi: "#7d8a86", light: "#65716d", base: "#525d5a", dark: "#3f4846", deep: "#2b3230" };
const GREEN = { hi: "#c6f56a", base: "#86cf35", dark: "#4c8a1f" };
const SMOKE = { hi: "#dfeaf1", base: "#9fb4c4", dark: "#5d7181" };
const COPPER = { hi: "#f0a071", base: "#c8704a", dark: "#8a4530" };

const G_STEEL = { d: "#4a5350", b: "#8b9793", h: "#c9d3cf" };

const casing = seed => new Image().rect(0, 0, 16, 16, M.base).noise(9, seed).frame(0, 0, 16, 16, M.hi, M.deep)
  .frame(1, 1, 14, 14, M.light, M.dark).px(2, 2, M.hi).px(13, 2, M.hi).px(2, 13, M.hi).px(13, 13, M.hi);
casing(3).save("block/plant_casing");

const glass = new Image().frame(0, 0, 16, 16, M.hi, M.deep).frame(1, 1, 14, 14, M.dark, M.light);
for (const [x, y] of [[4, 6], [5, 5], [6, 4], [4, 8], [5, 7], [6, 6], [7, 5], [8, 4], [10, 12], [11, 11], [12, 10]]) glass.px(x, y, "#dff3ec70");
glass.save("block/plant_glass");

// Controllers: dark screen with an icon, status lamps below.
const LEAF = ["....gg..", "..ggGg..", ".gGGGg..", ".gGgGg..", ".ggGgg..", "..gGg...", "...g....", "..g....."];
const BOLT = ["....yy..", "...yY...", "..yY....", ".yYYYy..", "...Yy...", "..yy....", ".yy.....", ".y......"];
const FIRE = ["...f....", "...ff...", "..fff.f.", ".ffFf.f.", ".fFFfff.", "ffFyFff.", ".fFyyFf.", "..fFFf.."];
for (const [name, icon] of [["incinerator_controller", FIRE], ["digester_controller", LEAF], ["power_plant_controller", BOLT]]) {
  for (const on of [false, true]) {
    const image = casing(5).rect(3, 2, 10, 10, M.deep).rect(4, 3, 8, 8, on ? "#16301a" : "#161c1a");
    image.art(icon, on ? { g: GREEN.base, G: GREEN.hi, y: "#ffb52e", Y: "#ffe98a", ...(icon === FIRE && { f: "#d8382a", F: "#ff8c2e", y: "#ffe98a" }) } : { f: "#5e2f28", F: "#7a4a2c", g: "#3f5a33", G: "#567a43", y: "#6b5527", Y: "#8b7340" }, 4, 3);
    image.px(4, 13, on ? GREEN.hi : "#6e2c24").px(5, 13, on ? GREEN.base : "#53211b").rect(8, 13, 4, 1, M.deep);
    image.save("block/" + name + (on ? "_on" : ""));
  }
}

// Ports share a dark opening with a colored ring. The frame shows the size.
const TIERS = [["", null], ["advanced_", { hi: "#ffe88a", base: "#f0bd3a", dark: "#a8761a" }], ["elite_", { hi: "#c9fff8", base: "#5fe0d6", dark: "#23938f" }]];
const port = (ring, dark, seed, trim) => {
  const image = casing(seed);
  if (trim) image.frame(0, 0, 16, 16, trim.hi, trim.dark).frame(1, 1, 14, 14, trim.base, trim.base);
  return image.rect(4, 3, 8, 10, ring).rect(3, 4, 10, 8, ring).rect(5, 4, 6, 8, dark).rect(4, 5, 8, 6, dark).rect(5, 5, 6, 6, "#151a19");
};
for (const [size, trim] of TIERS) {
  port(GREEN.base, GREEN.dark, 7, trim).art([".gg.", "g..g", "g...", "g.gg", "g..g", ".gg."], { g: GREEN.hi }, 6, 5).save("block/" + size + "gas_port");
  port("#e0483a", "#8c2419", 8, trim).art(["..r", ".rr", "rrr", ".rr", "rr.", "r.."], { r: "#ffd24a" }, 6, 5).save("block/" + size + "energy_port");
  port("#4aa3e0", "#23618f", 9, trim).art(["..ww..", "..ww..", "wwwwww", ".wwww.", "..ww.."], { w: "#cfeaff" }, 5, 5).save("block/" + size + "item_port_input");
  port("#f0a030", "#9a5f14", 10, trim).art(["..ww..", ".wwww.", "wwwwww", "..ww..", "..ww.."], { w: "#ffe7bd" }, 5, 6).save("block/" + size + "item_port_output");
}

// Flywheel
casing(11).rect(2, 2, 12, 12, M.deep).frame(2, 2, 12, 12, "#1a1f1e", M.dark).save("block/flywheel_front");
new Image().rect(0, 0, 16, 16, "#1d2321").noise(8, 4).save("block/flywheel_inside");
const wheel = new Image();
for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
  const dx = x - 7.5, dy = y - 7.5, r = Math.hypot(dx, dy);
  if (r < 2) wheel.px(x, y, r < 1 ? "#e8d9a0" : COPPER.dark);
  else if (r > 4.6 && r < 6.2) wheel.px(x, y, dx + dy < -2 ? COPPER.hi : dx + dy > 3 ? COPPER.dark : COPPER.base);
  else if (r <= 4.6 && (Math.abs(dx) < 1 || Math.abs(dy) < 1)) wheel.px(x, y, dx + dy < 0 ? "#b7c1bd" : "#87938f");
}
wheel.save("block/flywheel_wheel");

// Pipes: length runs along the texture height.
const tube = (shades, bands) => { const i = new Image(); for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) i.px(x, y, shades[Math.min(5, Math.floor(x / 16 * 6))]); return bands(i.noise(6, 2)); };
for (const [size, trim] of TIERS) {
  const pipe = trim ?? COPPER;
  tube([pipe.dark, pipe.base, pipe.hi, pipe.base, pipe.base, pipe.dark], i => i.rect(0, 0, 16, 2, pipe.dark).rect(5, 5, 6, 6, GREEN.dark).rect(6, 6, 4, 4, GREEN.base).rect(6, 6, 2, 1, GREEN.hi)).save("block/" + size + "gas_pipe");
  tube(["#23262b", "#343941", "#4d545e", "#343941", "#2b2f36", "#1d2024"], i => i.rect(0, 0, 16, 2, pipe.dark).rect(0, 1, 16, 1, pipe.base).rect(6, 3, 4, 11, "#a3281d").rect(7, 3, 1, 11, "#ff6a4d")).save("block/" + size + "power_cable");
}

// Trash behind the glass
const trash = new Image().rect(0, 0, 16, 16, "#5a4a2c").noise(34, 21);
let s = 77; const next = n => (s = (s * 1103515245 + 12345) & 0x7fffffff, (s >> 16) % n);
for (const c of ["#7a9a35", "#567226", "#a8573f", "#c98a5a", "#3d3220", "#8fae45", "#6e3b2c", "#d6b46a"]) for (let i = 0; i < 6; i++) { const x = next(16), y = next(16); trash.px(x, y, c).px((x + 1) % 16, y, c).px(x, (y + 1) % 16, c); }
trash.save("block/trash_fill");
new Image().rect(0, 0, 16, 16, "#a5d94ac0").noise(30, 9).save("block/biogas");
new Image().rect(0, 0, 16, 16, "#9fb4c4c0").noise(30, 9).save("block/carbon_dioxide");
// Stacked wood in the incinerator, glowing while it burns.
for (const [name, bark, wood, core, gap] of [["fuel_fill", "#5b4527", "#a98552", "#c9a56c", "#2a2015"], ["fuel_fill_burning", "#8a2f12", "#f0862a", "#ffd65a", "#ff5a1c"]]) {
  const pile = new Image().rect(0, 0, 16, 16, gap);
  for (let row = 0; row < 4; row++) for (let i = 0; i < 5; i++) {
    const x = i * 4 - (row % 2) * 2, y = row * 4;
    pile.rect(x + 1, y, 2, 4, bark).rect(x, y + 1, 4, 2, bark).rect(x + 1, y + 1, 2, 2, wood).px(x + 1 + (row + i) % 2, y + 1, core);
  }
  pile.noise(26, 31).save("block/" + name);
}

// Items
const G = { d: "#4a5350", b: "#8b9793", h: "#c9d3cf", c: COPPER.base, C: COPPER.hi, k: "#2b3230" };
const gear = new Image();
for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
  const dx = x - 7.5, dy = y - 7.5, r = Math.max(Math.hypot(dx, dy), 0.1);
  const tooth = Math.min(...[[1, 0], [0, 1], [0.707, 0.707], [0.707, -0.707]].map(([a, b]) => Math.abs(dx * b - dy * a))) < 1.2;
  if (r < 1.6 || r > (tooth ? 7.7 : 5.7)) continue;
  const shine = -(dx + dy) / r;
  gear.px(x, y, r < 2.7 ? COPPER.base : r > 4.9 && r < 5.7 && !tooth || shine < -0.7 ? G.d : shine > 0.6 ? G.h : G.b);
}
gear.save("item/gear");
new Image().art(["..y.y.y.y...", "gggggggggggg", "gGcGGGGcGGdg", "yGcGkkkcGGdg", "gGccknkccGdy", "yGGGkkkGGGdg", "gGcGkkkGccdy", "yGcGGcGGcGdg", "gGccGcGGcGdy", "gddddddddddg", "gggggggggggg", "...y.y.y.y.."], { g: "#1f5a30", G: "#2f8747", d: "#1a4a28", y: "#f1c232", c: COPPER.hi, k: "#23282b", n: "#6c7a80" }, 2, 2).save("item/circuit");
new Image().art(["..............", "...kkkkkk.....", "..kbhhhhbk....", ".kcCccCccCk...", ".kcCccCccCkk..", ".kcCccCccCkhhh", ".kcCccCccCkbbb", ".kcCccCccCkddd", ".kcCccCccCkk..", ".kcCccCccCk...", "..kbbbbbbk....", "..kkkkkkkk....", ".kddk..kddk...", ".kkkk..kkkk..."], G, 1, 1).save("item/motor");
new Image().art(["..........hh....", ".........hb..h..", ".........hb.hhh.", ".........hbbbbb.", "........hbbbbd..", ".......hbbddd...", "......gGbd......", ".....gGgd.......", "....gGgd........", "...gGgd.........", "..gGgd..........", ".gGgd...........", ".ggd............", "................"], { h: G.h, b: G.b, d: G.d, g: "#5fa329", G: GREEN.hi }, 0, 1).save("item/wrench");
new Image().art(["..............", ".....g........", "....gGg.gg....", ".....g.gGg....", ".....ggg......", "....lgbbl.....", "...lbbbbbbl...", "..lbbdbbgbbd..", "..bbgbbbbbdb..", ".lbbbbdbbbbbd.", ".bdbbbbbbgbbd.", ".bbbgbdbbbbdd.", "..dddddddddd..", ".............."], { g: "#6fae31", G: GREEN.hi, l: "#8a6238", b: "#6b4a29", d: "#43301b" }, 1, 1).save("item/compost");

// Belts: five frames, stacks move 1.6 pixels per tick. The second half of each pair stands still.
const BELT = { base: "#2c3032", light: "#3c4245", dark: "#1f2224" };
const belt = (frames, draw) => {
  const image = new Image(16, 16 * frames);
  for (let f = 0; f < frames; f++) for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) image.px(x, f * 16 + y, draw(x, y, f));
  return image;
};
const stripe = part => part < 0.25 ? BELT.light : part > 0.85 ? BELT.dark : BELT.base;
const straight = (x, y, f) => stripe((y + f * 1.6) % 8 / 8);
// Comes from the left, leaves at the top. Turns around the upper left corner by 9 degrees per tick.
const curve = (x, y, f) => stripe((Math.atan2(y + 0.5, x + 0.5) * 180 / Math.PI + f * 9) % 22.5 / 22.5);
for (const [name, draw] of [["conveyor_belt", straight], ["conveyor_curve", curve]]) {
  belt(5, draw).save("block/" + name);
  fs.writeFileSync(path.join(OUT, "block", name + ".png.mcmeta"), JSON.stringify({ animation: { frametime: 1 } }) + "\n");
  belt(1, draw).save("block/" + name + "_off");
}
new Image().rect(0, 0, 16, 16, M.base).noise(9, 13).rect(0, 0, 16, 1, M.hi).rect(0, 15, 16, 1, M.deep).rect(0, 11, 16, 1, M.light).save("block/conveyor_side");
new Image().rect(0, 0, 16, 16, "#ffffff").save("block/scanner_lamp");
new Image().rect(0, 0, 16, 16, M.dark).noise(8, 14).frame(0, 0, 16, 16, M.light, M.deep).rect(2, 1, 12, 2, "#23262b").save("block/scanner_arch");
const collectorSide = casing(15).rect(3, 4, 10, 8, M.deep);
for (let i = 0; i < 4; i++) collectorSide.rect(3, 4 + i * 2, 10, 1, M.light);
collectorSide.save("block/waste_collector_side");
const collectorTop = casing(16);
for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
  const r = Math.hypot(x - 7.5, y - 7.5);
  if (r < 6.2) collectorTop.px(x, y, r > 5.2 ? COPPER.base : r < 1.5 ? COPPER.hi : (Math.atan2(y - 7.5, x - 7.5) * 180 / Math.PI + r * 14 + 360) % 60 < 26 ? M.hi : "#151a19");
}
collectorTop.save("block/waste_collector_top");
casing(17).rect(4, 4, 8, 8, M.deep).rect(5, 5, 6, 6, "#101413").save("block/waste_collector_bottom");

// Orange edge on the top, so the giving side can be seen from above.
const outlet = image => image.rect(4, 0, 8, 2, "#f0a030").rect(4, 0, 8, 1, "#ffc766");

// Shredder: two rollers with teeth, they turn against each other while it works. Faster ones have a colored frame.
const framed = (image, trim) => trim ? image.frame(0, 0, 16, 16, trim.hi, trim.dark).frame(1, 1, 14, 14, trim.base, trim.base) : image;
const rollers = (f, trim) => {
  const image = framed(casing(18), trim).rect(2, 2, 12, 12, "#151a19");
  for (const [x0, direction] of [[2, 1], [8, -1]]) for (let x = 0; x < 6; x++) for (let y = 0; y < 12; y++) {
    const tooth = (((y - direction * f + (x % 2) * 2) % 4) + 4) % 4 === 0;
    image.px(x0 + x, 2 + y, tooth ? G_STEEL.h : [G_STEEL.d, G_STEEL.b, G_STEEL.b, G_STEEL.b, G_STEEL.d, "#20262a"][direction > 0 ? x : 5 - x]);
  }
  return outlet(image);
};
// Dismantler: a turning saw blade.
const saw = (f, trim) => {
  const image = framed(casing(31), trim).rect(2, 2, 12, 12, "#151a19");
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    const dx = x - 7.5, dy = y - 7.5, r = Math.hypot(dx, dy), turn = ((Math.atan2(dy, dx) / Math.PI * 4 + f / 4) % 1 + 1) % 1;
    if (r < 4.6 + turn * 1.6) image.px(x, y, r < 1.2 ? "#20262a" : r < 2.3 ? COPPER.base : r > 4.4 ? G_STEEL.h : turn < 0.3 ? G_STEEL.d : G_STEEL.b);
  }
  return outlet(image);
};
// Recycler: a melting pot, the metal glows while it works.
const pot = (f, trim, on) => {
  const image = framed(casing(32), trim);
  const glow = ["#ffe27a", "#ffb52e", "#f0801c", "#d8541a"], cold = ["#4a4038", "#40372f", "#383029", "#302924"];
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    const r = Math.hypot(x - 7.5, y - 7.5);
    if (r < 6.2) image.px(x, y, r > 5 ? "#23262b" : (on ? glow : cold)[Math.floor((Math.sin(x * 1.1 + f * Math.PI / 2) + Math.cos(y * 1.3 - f * Math.PI / 2) + 2) * 0.99)]);
  }
  return outlet(image);
};
// Press: two jaws squeeze a diamond.
const jaws = (f, trim, on) => {
  const image = framed(casing(33), trim).rect(2, 2, 12, 12, "#151a19");
  const closed = [0, 1, 2, 1][f];
  image.art(["..hh..", ".hbbd.", "hbbbbd", ".bbbd.", "..bd..", "..d..."], on ? { h: "#d8fffb", b: "#5fe0d6", d: "#23938f" } : { h: "#6f8f8c", b: "#48706d", d: "#2c4a48" }, 5, 5);
  for (const x of [2, 11 - closed]) image.rect(x, 3, 3 + closed, 10, G_STEEL.b).rect(x, 3, 3 + closed, 1, G_STEEL.h).rect(x, 12, 3 + closed, 1, G_STEEL.d);
  image.rect(4 + closed, 3, 1, 10, G_STEEL.h).rect(11 - closed, 3, 1, 10, G_STEEL.d);
  return outlet(image);
};
// Growth chamber: a crystal in a dish of biogas.
const dish = (f, trim, on) => {
  const image = framed(casing(34), trim);
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    const r = Math.hypot(x - 7.5, y - 7.5);
    if (r < 6.2) image.px(x, y, r > 5 ? G_STEEL.b : on ? ((x * 3 + y * 5 + f * 4) % 16 < 2 ? GREEN.hi : r > 3.5 ? GREEN.dark : GREEN.base) : "#22301f");
  }
  image.art(["..hh..", ".hbbd.", "hbbbbd", ".bbbd.", "..bd..", "..d..."], on ? { h: "#ffffff", b: "#8ff0e8", d: "#2f9f98" } : { h: "#6f8f8c", b: "#48706d", d: "#2c4a48" }, 5, 5);
  return outlet(image);
};
const SIDES = {
  growth_chamber: [["..hd..", ".hbbd.", ".hbbd.", "..bd..", "gGggGg", ".gggg."], { h: "#d8fffb", b: "#5fe0d6", d: "#23938f", g: GREEN.base, G: GREEN.hi }],
  diamond_press: [["..hh..", ".hbbd.", "hbbbbd", ".bbbd.", "..bd..", "..d..."], { h: "#d8fffb", b: "#5fe0d6", d: "#23938f" }],
  shredder: [["..kk..", ".kbbk.", "kbkkbk", "kbkkbk", ".kbbk.", "..kk.."], { k: G_STEEL.d, b: G_STEEL.h }],
  dismantler: [["h....h", ".h..h.", "..hh..", "..hh..", ".k..k.", "k....k"], { h: G_STEEL.h, k: COPPER.base }],
  metal_recycler: [["..f...", "..ff..", ".fFf..", ".fFFf.", "fFyyFf", ".fyyf."], { f: "#d8541a", F: "#ffb52e", y: "#ffe98a" }] };
TIERS.forEach(([size, trim], tier) => {
  for (const [name, top] of Object.entries({ shredder: rollers, dismantler: saw, metal_recycler: pot, diamond_press: jaws, growth_chamber: dish })) {
    top(0, trim, false).save("block/" + size + name + "_top");
    const moving = new Image(16, 64);
    for (let f = 0; f < 4; f++) top(f, trim, true).d.copy(moving.d, f * 16 * 16 * 4);
    moving.save("block/" + size + name + "_top_on");
    fs.writeFileSync(path.join(OUT, "block/" + size + name + "_top_on.png.mcmeta"), JSON.stringify({ animation: { frametime: [6, 3, 2][tier] * (["metal_recycler", "diamond_press", "growth_chamber"].includes(name) ? 2 : 1), ...(name === "metal_recycler" && { interpolate: true }) } }) + "\n");
    framed(casing(20), trim).rect(3, 3, 10, 10, M.deep).rect(4, 4, 8, 8, M.base).rect(4, 4, 8, 1, M.light).art(...SIDES[name], 5, 5).save("block/" + size + name + "_side");
  }
  for (const on of [false, true]) {
    port("#f0a030", "#9a5f14", 19, trim).art(["..ww..", ".wwww.", "wwwwww", "..ww..", "..ww.."], { w: "#ffe7bd" }, 5, 6).px(13, 2, on ? GREEN.hi : "#6e2c24").save("block/" + size + "machine_front" + (on ? "_on" : ""));
  }
  // A plate with one arrow for each step up.
  if (trim) {
    const plate = new Image().rect(2, 2, 12, 12, M.base).frame(2, 2, 12, 12, trim.hi, trim.dark).frame(3, 3, 10, 10, trim.base, trim.base);
    for (let i = 0; i < tier; i++) plate.art([".ww.", "wwww", "w..w"], { w: trim.hi }, 6, (tier === 1 ? 6 : 5) + i * 4);
    plate.save("item/" + size + "upgrade");
  }
});
for (const [name, h, b, d, k] of [["iron", "#f2f2f2", "#c2c2c2", "#868686", "#4c4c4c"], ["gold", "#fff3a0", "#f2c637", "#c08a1c", "#744d0c"], ["copper", "#ffb48e", "#d9734e", "#a64a33", "#5f2618"]]) {
  new Image().art(["..............", "....kk........", "...khhk..kk...", "...khbbkkhhk..", "....kbbdkhbdk.", "..kkkkbdk.kbdk", ".khhhbkkk..kk.", ".kbbbbbdk.....", "..kkddddkkkk..", "....kkkkhhhbk.", "...khhkkhbbdk.", "..khbbdkkddk..", "...kddk..kk...", "....kk........"], { h, b, d, k }, 1, 1).save("item/" + name + "_scrap");
}

new Image().art(["....kkkk....", "..kkhhbbkk..", ".khhbbbgbbk.", ".khbbgbbbdk.", "khbbbbbbgbdk", "khbgbbhbbbdk", "kbbbbhhbbgdk", "kbbgbbbbbddk", ".kbbbbgbbdk.", ".kgbbbbbddk.", "..kkdddgkk..", "....kkkk...."], { h: "#dcefeb", b: "#8fbab5", d: "#5a8783", g: "#6d7472", k: "#33494a" }, 2, 2).save("item/rough_diamond");

// Tank and battery show their contents on three sides, the front gives.
for (let fill = 0; fill <= 8; fill++) {
  for (const [look, gas] of [["", GREEN], ["_carbon_dioxide", SMOKE]]) {
    const tank = casing(21).rect(4, 2, 8, 12, "#26312d").frame(3, 1, 10, 14, M.deep, M.hi);
    for (let y = 0; y < Math.round(fill * 1.5); y++) tank.rect(4, 13 - y, 8, 1, gas.base).rect(5, 13 - y, 1, 1, gas.hi).rect(11, 13 - y, 1, 1, gas.dark);
    if (fill) tank.rect(4, 14 - Math.round(fill * 1.5), 8, 1, gas.hi);
    for (let y = 4; y < 13; y += 3) tank.rect(9, y, 3, 1, "#dff3ec50");
    tank.save("block/gas_tank_side" + look + "_" + fill);
  }
  const battery = casing(22).rect(4, 2, 8, 12, "#23201f").frame(3, 1, 10, 14, M.deep, M.hi);
  for (let i = 0; i < 4; i++) {
    const half = fill - i * 2;
    battery.rect(5, 11 - i * 3, 6, 2, half >= 2 ? "#e0483a" : half === 1 ? "#8c2419" : "#3a2f2d");
    if (half >= 2) battery.rect(5, 11 - i * 3, 6, 1, "#ff8a70");
  }
  battery.save("block/battery_side_" + fill);
}
const output = (art, colors, seed) => port("#f0a030", "#9a5f14", seed).art(art, colors, 6, 5);
output([".gg.", "g..g", "g...", "g.gg", "g..g", ".gg."], { g: GREEN.hi }, 23).save("block/gas_tank_front");
output(["..r", ".rr", "rrr", ".rr", "rr.", "r.."], { r: "#ffd24a" }, 24).save("block/battery_front");
outlet(casing(25)).rect(5, 5, 6, 6, COPPER.dark).rect(6, 6, 4, 4, COPPER.base).rect(6, 6, 3, 1, COPPER.hi).save("block/gas_tank_top");
outlet(casing(26)).rect(3, 6, 4, 4, "#8c2419").rect(4, 7, 2, 2, "#ff8a70").rect(9, 6, 4, 4, "#23262b").rect(10, 7, 2, 2, "#8b9793").save("block/battery_top");
new Image().art(["..............", "......g.......", "..b..gGg..r...", ".bBb..g..rRr..", "..bd.y..g.rd..", "...yYy.gGg....", ".g..y.b.gd.b..", "gGg..bBb..bBb.", ".gd.r.bd.y.bd.", "..brRr..yYy...", ".bBbrd.g.yd...", "..bd..gGg..b..", ".......gd.bBb.", "...........bd."], { g: "#567226", G: "#8fae45", b: "#5a4a2c", B: "#8a6238", r: "#6e3b2c", R: "#a8573f", y: "#a08040", Y: "#d6b46a", d: "#3d3220" }, 1, 1).save("item/shredded_waste");

// Menus: 256x256 sheet, background on the left, gauge fillings on the right.
const PANEL = { base: "#c6c6c6", hi: "#ffffff", dark: "#555555", slot: "#8b8b8b", slotDark: "#373737" };
const menu = (grow = 0) => {
  const g = new Image(256, 256).rect(1, 1, 174, 164 + grow, PANEL.base).rect(2, 0, 171, 1, "#000000").rect(0, 2, 1, 161 + grow, "#000000")
    .rect(3, 165 + grow, 171, 1, "#000000").rect(175, 3, 1, 161 + grow, "#000000").px(1, 1, "#000000").px(174, 164 + grow, "#000000").px(173, 1, "#000000").px(174, 2, "#000000").px(1, 163 + grow, "#000000").px(2, 164 + grow, "#000000").px(174, 1, "#00000000").px(1, 164 + grow, "#00000000")
    .rect(2, 1, 171, 2, PANEL.hi).rect(1, 2, 2, 161 + grow, PANEL.hi).rect(3, 163 + grow, 171, 2, PANEL.dark).rect(173, 3, 2, 161 + grow, PANEL.dark);
  for (let row = 0; row < 3; row++) for (let c = 0; c < 9; c++) slot(g, 8 + c * 18, 84 + grow + row * 18);
  for (let c = 0; c < 9; c++) slot(g, 8 + c * 18, 142 + grow);
  for (let y = 0; y < 50; y++) {
    const mark = y % 10 === 9;
    g.rect(176, y, 14, 1, mark ? GREEN.dark : GREEN.base).rect(178, y, 2, 1, GREEN.hi);
    g.rect(190, y, 14, 1, mark ? "#7d1c12" : "#d8382a").rect(192, y, 2, 1, "#ff8a70");
  }
  return g;
};
const slot = (g, x, y, w = 16, h = 16) => g.rect(x - 1, y - 1, w + 2, h + 2, PANEL.slot).rect(x - 1, y - 1, w + 1, 1, PANEL.slotDark).rect(x - 1, y - 1, 1, h + 1, PANEL.slotDark).rect(x, y + h, w + 1, 1, PANEL.hi).rect(x + w, y, 1, h + 1, PANEL.hi);
const gauge = (g, x, y) => slot(g, x, y, 14, 50).rect(x, y, 14, 50, "#262b2a");
const arrow = (g, x, y, c) => { g.rect(x, y + 6, 14, 4, c); for (let i = 0; i < 8; i++) g.rect(x + 14 + i, y + i, 1, 16 - 2 * i, c); };
/** Turns the green gauge filling into the gray one for carbon dioxide. */
const smoke = g => { for (let y = 0; y < 50; y++) g.rect(176, y, 14, 1, y % 10 === 9 ? SMOKE.dark : SMOKE.base).rect(178, y, 2, 1, SMOKE.hi); };
const digester = menu(18);
for (let i = 0; i < 12; i++) slot(digester, 8 + i % 4 * 18, 18 + Math.floor(i / 4) * 18);
slot(digester, 83, 18, 6, 52);
// Bin buttons, off and on.
const BIN = ["................", "................", "......hhhh......", "...hhhhhhhhhh...", "...bbbbbbbbbb...", "................", "....hbbbbbbd....", "....hbdbdbdd....", "....hbdbdbdd....", "....hbdbdbdd....", "....hbdbdbdd....", "....hbdbdbdd....", "....hbbbbbbd....", "....bddddddd....", "................", "................"];
[["#a0a0a0", { h: "#6a6a6a", b: "#5a5a5a", d: "#474747" }], ["#8c2a1e", { h: "#ffd9cf", b: "#ffb3a3", d: "#e0705c" }]].forEach(([back, icon], i) =>
  digester.rect(176 + i * 16, 72, 16, 16, back).frame(176 + i * 16, 72, 16, 16, i ? "#5c170e" : "#ffffff", i ? "#d8604f" : "#555555").art(BIN, icon, 176 + i * 16, 72));
for (let i = 0; i < 3; i++) slot(digester, 122, 18 + i * 18);
gauge(digester, 154, 18); arrow(digester, 94, 36, PANEL.slot); arrow(digester, 176, 52, GREEN.base);
digester.save("gui/digester");
const plant = menu();
gauge(plant, 26, 18); gauge(plant, 136, 18);
const FLAME = [".......f........", ".......ff.......", "......fff.......", "......ffff......", ".....fffff..f...", "..f..ffFfff.f...", "..f.ffFFfffff...", "..ffffFFFffff...", "..fffFFFFFfff...", ".fffFFyyFFFfff..", ".fffFyyyyFFfff..", ".ffFFyyyyFFfff..", "..fFFyyyyyFff...", "..ffFFyyyFFff...", "...ffFFFFFff....", ".....fffff......"];
plant.art(FLAME, { f: PANEL.slot, F: PANEL.slot, y: PANEL.slot }, 80, 24).art(FLAME, { f: "#3f8f2a", F: GREEN.base, y: "#f2ffb8" }, 176, 52);
plant.save("gui/power_plant");
const incinerator = menu(18);
for (let i = 0; i < 12; i++) slot(incinerator, 8 + i % 4 * 18, 18 + Math.floor(i / 4) * 18);
slot(incinerator, 83, 18, 6, 52);
gauge(incinerator, 128, 18); gauge(incinerator, 154, 18);
smoke(incinerator);
incinerator.art(FLAME, { f: PANEL.slot, F: PANEL.slot, y: PANEL.slot }, 100, 36).art(FLAME, { f: "#d8382a", F: "#ff8c2e", y: "#ffe98a" }, 176, 52);
incinerator.save("gui/incinerator");

/** Empty window of any size. */
const panel = (g, w, h) => g.rect(1, 1, w - 2, h - 2, PANEL.base).rect(2, 0, w - 5, 1, "#000000").rect(0, 2, 1, h - 5, "#000000")
  .rect(3, h - 1, w - 5, 1, "#000000").rect(w - 1, 3, 1, h - 5, "#000000").px(1, 1, "#000000").px(w - 2, h - 2, "#000000").px(w - 3, 1, "#000000").px(w - 2, 2, "#000000")
  .px(1, h - 3, "#000000").px(2, h - 2, "#000000").px(w - 2, 1, "#00000000").px(1, h - 2, "#00000000")
  .rect(2, 1, w - 5, 2, PANEL.hi).rect(1, 2, 2, h - 5, PANEL.hi).rect(3, h - 3, w - 5, 2, PANEL.dark).rect(w - 3, 3, 2, h - 5, PANEL.dark);
for (const name of ["machine", "diamond_press", "growth_chamber"]) {
  const machine = menu();
  for (let i = 0; i < 9; i++) slot(machine, 26 + i % 3 * 18, 18 + Math.floor(i / 3) * 18);
  for (let i = 0; i < 3; i++) slot(machine, 122, 18 + i * 18);
  gauge(machine, 154, 18); arrow(machine, 88, 36, PANEL.slot); arrow(machine, 176, 52, GREEN.base);
  if (name !== "machine") gauge(machine, 8, 18);
  if (name === "diamond_press") smoke(machine);
  machine.save("gui/" + name);
}
panel(new Image(256, 256), 176, 50).save("gui/collector");
const scanner = panel(new Image(256, 512), 194, 222);
for (let row = 0; row < 3; row++) for (let c = 0; c < 9; c++) slot(scanner, 17 + c * 18, 140 + row * 18);
for (let c = 0; c < 9; c++) slot(scanner, 17 + c * 18, 198);
// One 54x54 picture per direction: filter slots, trash, other items, unused.
for (let i = 0; i < 9; i++) slot(scanner, 1 + i % 3 * 18, 257 + Math.floor(i / 3) * 18);
const NO_TRASH = ["...bbbbbb...", "..bhhhhhhb..", ".bhhhhhhhhb.", ".bhhhhhhhhb.", "bbbbbbbbbbbb", "bggggyygggdb", "bggggyygggdb", "bggggggggddb", "bgggggggdddb", "bbbbbbbbbbbb"];
[[LEAF, { g: GREEN.base, G: GREEN.hi }, "#16301a", GREEN.dark], [NO_TRASH, { b: "#5a1a12", h: "#ff8a70", g: "#d8382a", d: "#a3281d", y: "#ffd24a" }, "#33120d", "#a3281d"], [[], {}, "#7a7a7a", "#6a6a6a"]].forEach(([icon, colors, back, edge], i) => {
  const x = 54 * (i + 1);
  slot(scanner, x + 1, 257, 52, 52).rect(x + 1, 257, 52, 52, back).frame(x + 1, 257, 52, 52, edge, edge);
  const w = icon[0]?.length ?? 0;
  icon.forEach((row, j) => [...row].forEach((c, k) => colors[c] && scanner.rect(x + 27 - w * 3 / 2 + k * 3, 283 - Math.floor(icon.length * 3 / 2) + j * 3, 3, 3, colors[c])));
});
scanner.save("gui/scanner");
