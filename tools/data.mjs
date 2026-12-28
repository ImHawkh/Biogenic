// Writes models, block states, recipes, loot tables and tags. Run: node tools/data.mjs
import fs from "node:fs";
import path from "node:path";
import zlib from "node:zlib";

const ROOT = path.join(import.meta.dirname, "../src/main/resources");
const write = (file, json) => {
  const target = path.join(ROOT, file);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.writeFileSync(target, JSON.stringify(json, null, 2) + "\n");
};
const id = name => "biogenic:" + name;
const asset = (file, json) => write("assets/biogenic/" + file + ".json", json);
const data = (file, json) => write("data/biogenic/" + file + ".json", json);

// --- Models ---
const cube = (name, textures, parent = "cube_all") => asset("models/block/" + name, { parent: "minecraft:block/" + parent, textures });
const blockItem = (name, model = name) => asset("models/item/" + name, { parent: id("block/" + model) });
const casing = id("block/plant_casing");

cube("plant_casing", { all: casing });
const SIZES = ["", "advanced_", "elite_"];
for (const size of SIZES) for (const port of ["gas_port", "energy_port", "item_port_input", "item_port_output"]) cube(size + port, { all: id("block/" + size + port) });
asset("models/block/plant_glass", { parent: "minecraft:block/cube_all", render_type: "minecraft:translucent", textures: { all: id("block/plant_glass") } });
for (const name of ["plant_casing", "plant_glass", ...SIZES.flatMap(size => [size + "gas_port", size + "energy_port"])]) {
  asset("blockstates/" + name, { variants: { "": { model: id("block/" + name) } } });
  blockItem(name);
}
for (const size of SIZES) {
  asset(`blockstates/${size}item_port`, { variants: { "output=false": { model: id(`block/${size}item_port_input`) }, "output=true": { model: id(`block/${size}item_port_output`) } } });
  blockItem(size + "item_port", size + "item_port_input");
}

const FACINGS = { north: 0, east: 90, south: 180, west: 270 };
for (const name of ["digester_controller", "power_plant_controller", "incinerator_controller"]) {
  const variants = {};
  for (const lit of ["", "_on"]) {
    cube(name + lit, { front: id("block/" + name + lit), side: casing, top: casing }, "orientable");
    for (const [facing, y] of Object.entries(FACINGS)) variants[`facing=${facing},lit=${lit !== ""}`] = { model: id("block/" + name + lit), y };
  }
  asset("blockstates/" + name, { variants });
  blockItem(name);
}

// Flywheel: closed box with a 12x12 opening in the front (north).
const face = (texture, uv) => uv ? { uv, texture } : { texture };
const all = texture => Object.fromEntries(["north", "east", "south", "west", "up", "down"].map(side => [side, face(texture)]));
const housing = [
  { from: [0, 0, 6], to: [16, 16, 16], faces: { ...all("#side"), north: face("#inside") } },
  { from: [0, 14, 0], to: [16, 16, 6], faces: { ...all("#side"), down: face("#inside"), north: face("#front") } },
  { from: [0, 0, 0], to: [16, 2, 6], faces: { ...all("#side"), up: face("#inside"), north: face("#front") } },
  { from: [0, 2, 0], to: [2, 14, 6], faces: { ...all("#side"), east: face("#inside"), north: face("#front") } },
  { from: [14, 2, 0], to: [16, 14, 6], faces: { ...all("#side"), west: face("#inside"), north: face("#front") } }];
const wheel = { from: [0, 0, 2.5], to: [16, 16, 4.5], faces: { north: face("#wheel"), south: face("#wheel") } };
const flywheelTextures = { particle: casing, side: casing, front: id("block/flywheel_front"), inside: id("block/flywheel_inside"), wheel: id("block/flywheel_wheel") };
asset("models/block/flywheel", { parent: "minecraft:block/block", textures: flywheelTextures, elements: housing });
asset("models/block/flywheel_wheel", { render_type: "minecraft:cutout", textures: flywheelTextures, elements: [wheel] });
asset("models/item/flywheel", { parent: "minecraft:block/block", render_type: "minecraft:cutout", textures: flywheelTextures, elements: [...housing, wheel] });
asset("blockstates/flywheel", { variants: Object.fromEntries(Object.entries(FACINGS).map(([facing, y]) => ["facing=" + facing, { model: id("block/flywheel"), y }])) });

// Belts move north in all models.
const belts = { side: id("block/conveyor_side"), particle: id("block/conveyor_side") };
const rail = (from, to) => ({ from, to, faces: all("#side") });
const bed = uv => ({ from: [0, 0, 0], to: [16, 4, 16], faces: { ...all("#side"), up: face("#belt", uv) } });
const RAILS = [rail([0, 4, 0], [1, 5, 16]), rail([15, 4, 0], [16, 5, 16])];
const slab = (from, to, angle, top) => ({ from, to, rotation: { origin: [8, 12, 8], axis: "x", angle, rescale: true }, faces: { ...all("#side"), ...(top && { up: face("#belt", [1, 0, 15, 16]) }) } });
const slope = angle => [slab([1, 10.5, 0], [15, 12, 16], angle, true), slab([0.05, 10.5, 0], [1, 12.7, 16], angle), slab([15, 10.5, 0], [15.95, 12.7, 16], angle)];
const conveyors = {
  conveyor_belt: ["belt", [bed([0, 0, 16, 16]), ...RAILS]],
  conveyor_belt_left: ["curve", [bed([0, 0, 16, 16]), RAILS[1], rail([0, 4, 15], [15, 5, 16]), rail([0, 4, 0], [1, 5, 1])]],
  conveyor_belt_right: ["curve", [bed([16, 0, 0, 16]), RAILS[0], rail([1, 4, 15], [16, 5, 16]), rail([15, 4, 0], [16, 5, 1])]],
  conveyor_belt_up: ["belt", slope(45)],
  conveyor_belt_down: ["belt", slope(-45)],
  waste_scanner: ["belt", [bed([0, 0, 16, 16]), ...[[0, 0], [14, 0], [0, 15], [14, 15]].map(([x, z]) => rail([x, 4, z], [x + 2, 5, z ? 16 : 2])),
    ...[[[0, 4, 11], [2, 12, 15]], [[14, 4, 11], [16, 12, 15]], [[0, 12, 11], [16, 16, 15]]].map(([from, to]) => ({ from, to, faces: all("#arch") }))]] };
for (const [name, [belt, elements]] of Object.entries(conveyors)) for (const off of ["", "_off"])
  asset("models/block/" + name + off, { parent: "minecraft:block/block", textures: { ...belts, arch: id("block/scanner_arch"), belt: id("block/conveyor_" + belt + off) }, elements });
const beltStates = (name, extra) => {
  const variants = {};
  for (const [facing, y] of Object.entries(FACINGS)) for (const powered of [false, true]) for (const [state, model] of Object.entries(extra))
    variants["facing=" + facing + ",powered=" + powered + state] = { model: id("block/" + model + (powered ? "_off" : "")), ...(y && { y }) };
  asset("blockstates/" + name, { variants });
  blockItem(name);
};
beltStates("conveyor_belt", { ",shape=straight": "conveyor_belt", ",shape=left": "conveyor_belt_left", ",shape=right": "conveyor_belt_right", ",shape=up": "conveyor_belt_up", ",shape=down": "conveyor_belt_down" });
// The scanner gets a rail on every side that leads nowhere.
for (const [side, from, to] of [["left", [0, 4, 2], [1, 5, 11]], ["front", [2, 4, 0], [14, 5, 1]], ["right", [15, 4, 2], [16, 5, 11]]])
  asset("models/block/waste_scanner_" + side, { parent: "minecraft:block/block", textures: belts, elements: [rail(from, to)] });
const scannerParts = [];
for (const [facing, y] of Object.entries(FACINGS)) {
  for (const powered of ["false", "true"]) scannerParts.push({ when: { facing, powered }, apply: { model: id("block/waste_scanner" + (powered === "true" ? "_off" : "")), y } });
  for (const side of ["left", "front", "right"]) scannerParts.push({ when: { facing, [side]: "false" }, apply: { model: id("block/waste_scanner_" + side), y } });
}
asset("blockstates/waste_scanner", { multipart: scannerParts });
blockItem("waste_scanner");
cube("waste_collector", { side: id("block/waste_collector_side"), top: id("block/waste_collector_top"), bottom: id("block/waste_collector_bottom") }, "cube_bottom_top");
asset("blockstates/waste_collector", { variants: { "": { model: id("block/waste_collector") } } });
blockItem("waste_collector");

// Machines and storages, the front points north.
const facingStates = (name, extra) => asset("blockstates/" + name, { variants: Object.fromEntries(Object.entries(FACINGS).flatMap(([facing, y]) =>
  Object.entries(extra).map(([state, model]) => ["facing=" + facing + "," + state, { model: id("block/" + model), ...(y && { y }) }]))) });
const TIERS = { basic: "", advanced: "advanced_", elite: "elite_" };
const MACHINES = ["shredder", "dismantler", "metal_recycler", "diamond_press", "growth_chamber"];
for (const name of MACHINES) {
  const states = {};
  for (const [tier, size] of Object.entries(TIERS)) for (const on of ["", "_on"]) {
    cube(size + name + on, { front: id("block/" + size + "machine_front" + on), side: id("block/" + size + name + "_side"), top: id("block/" + size + name + "_top" + on), bottom: casing }, "orientable_with_bottom");
    states["lit=" + (on !== "") + ",tier=" + tier] = size + name + on;
  }
  facingStates(name, states);
  blockItem(name);
}
for (const name of ["gas_tank", "battery"]) {
  const states = {};
  for (let fill = 0; fill <= 8; fill++) for (const [state, look] of name === "battery" ? [["", ""]] : [["carbon_dioxide=false,", ""], ["carbon_dioxide=true,", "_carbon_dioxide"]]) {
    const model = name + look + "_" + fill;
    cube(model, { front: id("block/" + name + "_front"), side: id("block/" + name + "_side" + look + "_" + fill), top: id("block/" + name + "_top") }, "orientable");
    states[state + "fill=" + fill] = model;
  }
  facingStates(name, states);
  blockItem(name, name + "_0");
}

// Pipes
for (const [tier, size] of SIZES.entries()) for (const name of [size + "gas_pipe", size + "power_cable"]) {
  const a = 5 - tier, b = 11 + tier;
  const textures = { all: id("block/" + name), particle: id("block/" + name) };
  const core = { from: [a, a, a], to: [b, b, b], faces: Object.fromEntries(Object.keys(all("")).map(s => [s, face("#all", [5, 5, 11, 11])])) };
  const long = { uv: [0, 0, 16, 13.3], texture: "#all" };
  const arm = { from: [a, a, 0], to: [b, b, a], faces: { north: face("#all", [5, 5, 11, 11]), up: long, down: { ...long, rotation: 180 }, east: { ...long, rotation: 90 }, west: { ...long, rotation: 270 } } };
  asset(`models/block/${name}_core`, { parent: "minecraft:block/block", textures, elements: [core] });
  asset(`models/block/${name}_arm`, { parent: "minecraft:block/block", textures, elements: [arm] });
  asset("models/item/" + name, { parent: "minecraft:block/block", textures, elements: [core, arm, { ...arm, from: [a, a, b], to: [b, b, 16], faces: { ...arm.faces, south: arm.faces.north } }] });
  const turns = { north: {}, east: { y: 90 }, south: { y: 180 }, west: { y: 270 }, up: { x: 270 }, down: { x: 90 } };
  asset("blockstates/" + name, { multipart: [{ apply: { model: id(`block/${name}_core`) } }, ...Object.entries(turns).map(([side, turn]) => ({ when: { [side]: "true" }, apply: { model: id(`block/${name}_arm`), ...turn } }))] });
}
for (const name of ["gear", "circuit", "motor", "compost", "shredded_waste", "rough_diamond", "advanced_upgrade", "elite_upgrade", "iron_scrap", "gold_scrap", "copper_scrap"]) asset("models/item/" + name, { parent: "minecraft:item/generated", textures: { layer0: id("item/" + name) } });
asset("models/item/wrench", { parent: "minecraft:item/handheld", textures: { layer0: id("item/wrench") } });

// --- Recipes ---
const KEYS = {
  Q: { item: id("rough_diamond") },
  I: { tag: "c:ingots/iron" }, C: { tag: "c:ingots/copper" }, G: { tag: "c:ingots/gold" }, D: { tag: "c:gems/diamond" }, R: { tag: "c:dusts/redstone" },
  L: { item: "minecraft:glass" }, Z: { item: id("gear") }, S: { item: id("circuit") }, M: { item: id("motor") },
  H: { item: id("plant_casing") }, K: { item: "minecraft:composter" }, O: { item: "minecraft:furnace" },
  F: { item: "minecraft:campfire" }, T: { item: "minecraft:hopper" }, P: { item: id("gas_pipe") }, W: { item: id("power_cable") }, B: { item: id("conveyor_belt") }, E: { item: "minecraft:dried_kelp" }, V: { item: "minecraft:piston" }, X: { tag: "c:storage_blocks/redstone" } };
const unlock = (name, item) => data("advancement/recipes/" + name, {
  parent: "minecraft:recipes/root",
  criteria: { has_item: { trigger: "minecraft:inventory_changed", conditions: { items: [{ items: item.tag ? "#" + item.tag : item.item }] } }, has_recipe: { trigger: "minecraft:recipe_unlocked", conditions: { recipe: id(name) } } },
  requirements: [["has_recipe", "has_item"]], rewards: { recipes: [id(name)] } });
const shaped = (name, count, pattern, unlockKey) => {
  const used = new Set(pattern.join("").replaceAll(" ", ""));
  data("recipe/" + name, { type: "minecraft:crafting_shaped", category: "misc", pattern, key: Object.fromEntries([...used].map(k => [k, KEYS[k]])), result: { id: id(name), count } });
  unlock(name, KEYS[unlockKey]);
};
/** Each step up needs the size below and a more expensive material. */
const upgrade = (base, count, corner, center) => {
  for (const [from, to, material] of [[base, "advanced_" + base, "G"], ["advanced_" + base, "elite_" + base, "D"]]) {
    KEYS.U = { item: id(from) };
    shaped(to, count, corner.map(row => row.replaceAll("X", material).replaceAll("Y", center)), "U");
  }
};
const shapeless = (name, count, keys, unlockKey) => {
  data("recipe/" + name, { type: "minecraft:crafting_shapeless", category: "misc", ingredients: [...keys].map(k => KEYS[k]), result: { id: id(name), count } });
  unlock(name, KEYS[unlockKey]);
};
shaped("gear", 2, [" I ", "ICI", " I "], "I");
shaped("circuit", 2, ["RCR", "CGC", "RCR"], "R");
shaped("motor", 1, ["CRC", "IZI", "CRC"], "Z");
shaped("wrench", 1, ["I I", " Z ", "I I"], "Z");
shaped("plant_casing", 4, ["ICI", "C C", "ICI"], "C");
shapeless("plant_glass", 1, "HL", "H");
shaped("digester_controller", 1, ["SKS", "ZHZ", "III"], "H");
shaped("power_plant_controller", 1, ["SOS", "ZHZ", "III"], "H");
shaped("incinerator_controller", 1, ["SFS", "ZHZ", "III"], "H");
shaped("flywheel", 1, ["ZIZ", "IMI", "ZIZ"], "M");
shapeless("item_port", 1, "HT", "H");
shapeless("gas_port", 1, "HPP", "H");
shapeless("energy_port", 1, "HWW", "H");
shaped("gas_pipe", 8, ["CCC", "LLL", "CCC"], "C");
shaped("power_cable", 8, ["CCC", "RRR", "CCC"], "C");
for (const pipe of ["gas_pipe", "power_cable"]) upgrade(pipe, 4, ["XUX", "UYU", "XUX"], "S");
for (const port of ["item_port", "gas_port", "energy_port"]) upgrade(port, 1, ["XYX", " U ", "XYX"], "S");

shaped("conveyor_belt", 8, ["EEE", "ZRZ"], "Z");
shaped("waste_scanner", 1, ["ILI", "SBS", "I I"], "B");
shaped("waste_collector", 1, [" T ", "SHM"], "M");
shaped("shredder", 1, ["ZSZ", "IHI", "ZMZ"], "M");
shaped("dismantler", 1, ["ISI", "MHM", "ZIZ"], "M");
shaped("metal_recycler", 1, ["SOS", "IHI", "ZMZ"], "M");
shaped("diamond_press", 1, ["SMS", "VHV", "ZIZ"], "M");
shaped("growth_chamber", 1, ["SLS", "PHP", "ZQZ"], "Q");
// Not in the stonecutter, only the crafter can work on its own.
data("recipe/diamond", { type: "minecraft:crafting_shapeless", category: "misc", ingredients: [KEYS.Q], result: { id: "minecraft:diamond", count: 1 } });
unlock("diamond", KEYS.Q);
shaped("advanced_upgrade", 1, ["GSG", " M ", "GSG"], "M");
shaped("elite_upgrade", 1, ["DSD", " M ", "DSD"], "M");
shaped("gas_tank", 1, ["HLH", "L L", "HLH"], "H");
shaped("battery", 1, ["CSC", "XHX", "CSC"], "H");

// --- Loot and tags ---
const blocks = ["plant_casing", "plant_glass", "digester_controller", "power_plant_controller", "incinerator_controller", "flywheel", "conveyor_belt", "waste_scanner", "waste_collector", ...MACHINES, "gas_tank", "battery", ...SIZES.flatMap(size => ["item_port", "gas_port", "energy_port", "gas_pipe", "power_cable"].map(name => size + name))];
/** Storages keep their contents when they are broken. */
const KEPT = { gas_tank: ["gas", "carbon_dioxide"], battery: ["energy"] };
for (const name of blocks) data("loot_table/blocks/" + name, { type: "minecraft:block", pools: [{ rolls: 1, entries: [{ type: "minecraft:item", name: id(name), ...(KEPT[name] && { functions: [{ function: "minecraft:copy_components", source: "block_entity", include: KEPT[name].map(id) }] }) }], conditions: [{ condition: "minecraft:survives_explosion" }] }] });
/** Built in upgrades come back out. */
const drop = (machine, name, ...tiers) => ({ rolls: 1, entries: [{ type: "minecraft:item", name: id(name) }], conditions: [{ condition: "minecraft:survives_explosion" },
  ...(tiers.length ? [{ condition: "minecraft:any_of", terms: tiers.map(tier => ({ condition: "minecraft:block_state_property", block: id(machine), properties: { tier } })) }] : [])] });
for (const name of MACHINES) data("loot_table/blocks/" + name, { type: "minecraft:block", pools: [drop(name, name), drop(name, "advanced_upgrade", "advanced", "elite"), drop(name, "elite_upgrade", "elite")] });
write("data/minecraft/tags/block/mineable/pickaxe.json", { values: blocks.map(id) });
write("data/c/tags/item/tools/wrench.json", { values: [id("wrench")] });
write("data/c/tags/item/gears.json", { values: [id("gear")] });

// --- Biogas per item in mB. Other compostable items get 125 or 250 automatically. ---
const values = {
  500: ["#minecraft:leaves", "#minecraft:saplings", "#c:seeds", "minecraft:melon_slice"],
  1000: ["minecraft:poisonous_potato"],
  2000: ["minecraft:rotten_flesh", "minecraft:spider_eye", "#c:foods/raw_meat", "#c:foods/cooked_meat", "#c:foods/raw_fish", "#c:foods/cooked_fish"],
  3000: ["minecraft:bread"], 4000: ["minecraft:pumpkin", "minecraft:carved_pumpkin"], 4200: [id("shredded_waste")], 4500: ["minecraft:dried_kelp_block", "minecraft:melon"], 9000: ["minecraft:hay_block"], 300: ["minecraft:cookie"] };
data("data_maps/item/gas_value", { values: Object.fromEntries(Object.entries(values).flatMap(([biogas, items]) => items.map(item => [item, { biogas: Number(biogas) }]))) });

// --- Carbon dioxide per item in the incinerator in mB. ---
const fuels = { 2000: ["#minecraft:logs", "#c:leathers", "#minecraft:coals"], 1000: ["#minecraft:wool"], 500: ["#minecraft:planks"], 250: ["#c:rods/wooden"] };
data("data_maps/item/fuel_value", { values: Object.fromEntries(Object.entries(fuels).flatMap(([gas, items]) => items.map(item => [item, { carbon_dioxide: Number(gas) }]))) });

// --- Metal per item in nuggets, never more than the recipe needs. Chainmail and horse armor have no recipe. ---
const GEAR = { helmet: [45], chestplate: [72], leggings: [63], boots: [36], sword: [18, "stick"], pickaxe: [27, "2 stick"], axe: [27, "2 stick"], shovel: [9, "2 stick"], hoe: [18, "2 stick"], horse_armor: [36] };
const gearOf = (prefix, share = 1, names = Object.keys(GEAR)) => Object.fromEntries(names.map(name => [prefix + "_" + name, [Math.floor(GEAR[name][0] * share), ...GEAR[name].slice(1)]]));
const METALS = {
  iron: { ...gearOf("iron"), ...gearOf("chainmail", 0.5, ["helmet", "chestplate", "leggings", "boots"]), shears: [18], bucket: [27], shield: [9, "6 oak_planks"], flint_and_steel: [9, "flint"],
    iron_door: [18], iron_trapdoor: [36], iron_bars: [3], chain: [11], lantern: [8, "torch"], soul_lantern: [8, "soul_torch"], minecart: [45], hopper: [45, "chest"], cauldron: [63], compass: [36, "redstone"],
    crossbow: [13, "3 stick", "2 string"], tripwire_hook: [4], heavy_weighted_pressure_plate: [18], smithing_table: [18, "4 oak_planks"], anvil: [279], chipped_anvil: [186], damaged_anvil: [93], rail: [3], detector_rail: [9] },
  gold: { ...gearOf("golden"), clock: [36, "redstone"], light_weighted_pressure_plate: [18], powered_rail: [9] },
  copper: { lightning_rod: [27], spyglass: [18, "amethyst_shard"], brush: [9, "stick", "feather"] } };
const part = text => { const [count, item] = text.includes(" ") ? text.split(" ") : [1, text]; return { item: "minecraft:" + item, count: Number(count) }; };
data("data_maps/item/metal_value", { values: Object.fromEntries(Object.entries(METALS).flatMap(([metal, items]) => Object.entries(items).map(([item, [nuggets, ...parts]]) =>
  ["minecraft:" + item, { metal, nuggets, ...(parts.length && { parts: parts.map(part) }) }]))) });
// One filter for the scanner that catches everything the dismantler takes.
data("tags/item/scrap_metal", { values: Object.values(METALS).flatMap(items => Object.keys(items).map(item => "minecraft:" + item)) });

// --- Sounds, all taken from the game ---
const sound = (event, volume, pitch, subtitle) => ({ subtitle: "subtitles.biogenic." + subtitle, sounds: [{ name: "minecraft:" + event, type: "event", volume, pitch }] });
/** Uses a sound file directly. The game does not play anything below half the pitch. */
const soundFiles = (names, volume, subtitle, blocks = 16) => ({ ...(subtitle && { subtitle: "subtitles.biogenic." + subtitle }), sounds: names.map(name => ({ name: "minecraft:" + name, volume, attenuation_distance: blocks })) });
asset("sounds", {
  "block.digester.rot": sound("block.composter.fill", 0.35, 0.6, "digester"),
  "block.power_plant.burn": soundFiles(["block/blastfurnace/blastfurnace1"], 1, "power_plant"),
  "block.incinerator.burn": soundFiles(["block/campfire/crackle1"], 0.6, "incinerator", 8),
  "block.plant.complete": sound("block.beacon.power_select", 0.5, 1.2, "plant_complete"),
  "block.shredder.shred": soundFiles(["minecart/base"], 0.12, "shredder", 8),
  "block.dismantler.dismantle": soundFiles(["minecart/base"], 0.1, "dismantler", 8),
  "block.metal_recycler.melt": soundFiles(["block/blastfurnace/blastfurnace2"], 0.5, "metal_recycler", 8),
  "block.diamond_press.press": soundFiles(["minecart/base"], 0.1, "diamond_press", 8),
  "block.growth_chamber.grow": soundFiles(["block/beacon/ambient"], 0.25, "growth_chamber", 8),
  "block.waste_collector.collect": sound("entity.item.pickup", 0.15, 0.7, "waste_collector") });

// --- Advancements ---
const TEXTS = {};
const advancement = (name, parent, icon, title, description, criterion, frame = "task") => {
  Object.assign(TEXTS, { ["advancements.biogenic." + name + ".title"]: title, ["advancements.biogenic." + name + ".description"]: description });
  data("advancement/" + name, { ...(parent && { parent: id(parent) }),
    display: { icon: { id: id(icon) }, title: { translate: "advancements.biogenic." + name + ".title" }, description: { translate: "advancements.biogenic." + name + ".description" }, frame,
      ...(!parent && { background: id("textures/block/plant_casing.png"), show_toast: false, announce_to_chat: false }) }, criteria: { done: criterion } });
};
const has = (...items) => ({ trigger: "minecraft:inventory_changed", conditions: { items: [{ items: items.map(id) }] } });
const did = trigger => ({ trigger: id(trigger) });
advancement("root", null, "digester_controller", "Biogenic", "Craft a Plant Casing", has("plant_casing"));
advancement("digester", "root", "digester_controller", "Smells Like Progress", "Complete a Biogas Digester", did("digester_complete"));
advancement("compost", "digester", "compost", "Black Gold", "Get Compost out of a digester", has("compost"));
advancement("biggest_digester", "digester", "plant_glass", "Think Big", "Complete a digester of the biggest size", did("biggest_digester_complete"), "challenge");
advancement("power_plant", "digester", "power_plant_controller", "Powered by Leftovers", "Complete a Gas Power Plant", did("power_plant_complete"));
advancement("incinerator", "power_plant", "incinerator_controller", "Up in Smoke", "Complete an Incinerator", did("incinerator_complete"));
advancement("diamond_press", "incinerator", "diamond_press", "Under Pressure", "Craft a Diamond Press", has("diamond_press"));
advancement("growth_chamber", "diamond_press", "growth_chamber", "Grow Your Own", "Craft a Growth Chamber", has("growth_chamber"));
advancement("storage", "power_plant", "battery", "For a Rainy Day", "Craft a Gas Tank or a Battery", has("gas_tank", "battery"));
advancement("shredder", "power_plant", "shredder", "Into Small Pieces", "Get Shredded Waste", has("shredded_waste"));
advancement("dismantler", "power_plant", "dismantler", "Some Disassembly Required", "Get Scrap out of a Dismantler", has("iron_scrap", "gold_scrap", "copper_scrap"));
advancement("conveyor", "root", "conveyor_belt", "On a Roll", "Craft a Conveyor Belt", has("conveyor_belt"));
advancement("scanner", "conveyor", "waste_scanner", "Know Your Trash", "Craft a Waste Scanner", has("waste_scanner"));
advancement("collector", "conveyor", "waste_collector", "Clean Sweep", "Craft a Waste Collector", has("waste_collector"));

asset("lang/en_us", {
  ...TEXTS,
  "subtitles.biogenic.digester": "Digester rots", "subtitles.biogenic.power_plant": "Power plant burns", "subtitles.biogenic.incinerator": "Incinerator crackles", "subtitles.biogenic.plant_complete": "Plant completes",
  "subtitles.biogenic.shredder": "Shredder grinds", "subtitles.biogenic.dismantler": "Dismantler rattles", "subtitles.biogenic.metal_recycler": "Metal Recycler melts", "subtitles.biogenic.diamond_press": "Diamond Press hums", "subtitles.biogenic.growth_chamber": "Growth Chamber hums", "subtitles.biogenic.waste_collector": "Collector picks up items",
  "block.biogenic.shredder": "Shredder", "block.biogenic.gas_tank": "Gas Tank", "block.biogenic.battery": "Battery", "item.biogenic.shredded_waste": "Shredded Waste",
  "item.biogenic.advanced_upgrade": "Advanced Machine Upgrade", "item.biogenic.elite_upgrade": "Elite Machine Upgrade",
  "block.biogenic.dismantler": "Dismantler", "block.biogenic.metal_recycler": "Metal Recycler", "block.biogenic.diamond_press": "Diamond Press", "block.biogenic.growth_chamber": "Growth Chamber", "item.biogenic.rough_diamond": "Rough Diamond", "tag.item.biogenic.scrap_metal": "Scrap Metal",
  "item.biogenic.iron_scrap": "Iron Scrap", "item.biogenic.gold_scrap": "Gold Scrap", "item.biogenic.copper_scrap": "Copper Scrap",
  "message.biogenic.advanced_first": "Needs the Advanced Machine Upgrade first", "info.biogenic.speed": "Speed: %sx",
  "gui.biogenic.machine.idle": "Empty", "gui.biogenic.machine.working": "Working", "gui.biogenic.machine.no_energy": "Needs energy",
  "gui.biogenic.machine.output_full": "Output full", "gui.biogenic.machine.stopped": "Stopped by redstone",
  "gui.biogenic.machine.no_gas": "Needs gas", "gui.biogenic.machine.needs_coal": "Needs more coal",
  "jei.biogenic.digesting": "Digesting", "jei.biogenic.shredding": "Shredding", "jei.biogenic.dismantling": "Dismantling", "jei.biogenic.recycling": "Metal Recycling", "jei.biogenic.burning": "Burning Biogas", "jei.biogenic.incinerating": "Incinerating", "jei.biogenic.pressing": "Pressing Diamonds", "jei.biogenic.growing": "Growing Diamonds", "jei.biogenic.energy": "%s FE",
  "itemGroup.biogenic": "Biogenic",
  "block.biogenic.plant_casing": "Plant Casing", "block.biogenic.plant_glass": "Plant Glass",
  "block.biogenic.digester_controller": "Digester Controller", "block.biogenic.power_plant_controller": "Power Plant Controller", "block.biogenic.incinerator_controller": "Incinerator Controller",
  ...Object.fromEntries(["Advanced", "Elite"].flatMap(size => ["Item Port", "Gas Port", "Energy Port", "Gas Pipe", "Power Cable"].map(name =>
    [`block.biogenic.${size} ${name}`.toLowerCase().replaceAll(" ", "_"), `${size} ${name}`]))),
  "info.biogenic.flow": "Flow: %s / %s", "info.biogenic.producing": "Producing %s (%s)", "info.biogenic.producing_max": "Producing %s of %s", "info.biogenic.using": "Using %s", "info.biogenic.rough_diamonds": "Rough Diamonds: %s / %s", "info.biogenic.batches": "Batches: %s / %s",
  "info.biogenic.trash": "Trash: %s / %s", "info.biogenic.fuel": "Fuel: %s / %s", "info.biogenic.coal": "Coal: %s / %s", "info.biogenic.compost": "Compost: %s / %s", "info.biogenic.item": "  %s x %s",
  "info.biogenic.input": "Input", "info.biogenic.output": "Output", "info.biogenic.no_plant": "Not part of a complete plant",
  "info.biogenic.empty": "Empty", "info.biogenic.contains_gas": "Contains Biogas", "info.biogenic.contains_carbon_dioxide": "Contains Carbon Dioxide", "info.biogenic.contains_energy": "Contains Energy",
  "config.jade.plugin_biogenic.info": "Plant and pipe details",
  "gui.biogenic.items_per_second": "%s items/s",
  "block.biogenic.flywheel": "Flywheel", "block.biogenic.item_port": "Basic Item Port", "block.biogenic.gas_port": "Basic Gas Port",
  "block.biogenic.energy_port": "Basic Energy Port", "block.biogenic.gas_pipe": "Basic Gas Pipe", "block.biogenic.power_cable": "Basic Power Cable",
  "item.biogenic.wrench": "Wrench", "item.biogenic.gear": "Gear", "item.biogenic.circuit": "Circuit", "item.biogenic.motor": "Motor", "item.biogenic.compost": "Compost",
  "fluid_type.biogenic.biogas": "Biogas", "fluid_type.biogenic.carbon_dioxide": "Carbon Dioxide",
  "container.biogenic.digester": "Biogas Digester", "container.biogenic.incinerator": "Incinerator", "container.biogenic.power_plant": "Gas Power Plant",
  "gui.biogenic.gas": "Biogas: %s / %s mB", "gui.biogenic.carbon_dioxide": "Carbon Dioxide: %s / %s mB", "gui.biogenic.energy": "Energy: %s / %s FE",
  "gui.biogenic.gas_per_second": "%s mB/s", "gui.biogenic.energy_per_tick": "%s FE/t",
  "gui.biogenic.status.idle": "No trash", "gui.biogenic.status.no_fuel": "No fuel", "gui.biogenic.status.no_energy": "Needs energy", "gui.biogenic.status.energy_full": "Energy full", "gui.biogenic.status.needs_more": "Needs more trash",
  "gui.biogenic.destroy_gas": "Destroy excess gas: %s", "gui.biogenic.destroy_compost": "Destroy excess compost: %s",
  "block.biogenic.digester_controller.size": "3x3x3 to 7x7x10", "block.biogenic.incinerator_controller.size": "3x3x3 to 7x7x10", "block.biogenic.power_plant_controller.size": "3x2x2 to 7x7x5", "gui.biogenic.status.gas_full": "Gas tank full", "gui.biogenic.status.compost_full": "Compost full",
  "block.biogenic.conveyor_belt": "Conveyor Belt", "block.biogenic.waste_scanner": "Waste Scanner", "block.biogenic.waste_collector": "Waste Collector",
  "gui.biogenic.side.back": "Back", "gui.biogenic.side.left": "Left", "gui.biogenic.side.front": "Forward", "gui.biogenic.side.right": "Right",
  "gui.biogenic.scanner.waste": "Waste Plant", "gui.biogenic.scanner.custom": "Custom", "gui.biogenic.scanner.rest": "Rest: %s", "gui.biogenic.scanner.overflow": "Overflow: %s",
  "gui.biogenic.scanner.trash": "Trash", "gui.biogenic.scanner.other": "Other items",
  "gui.biogenic.match.item": "Matches only this item", "gui.biogenic.match.group": "Matches group %s", "gui.biogenic.match.mod": "Matches everything from %s", "gui.biogenic.match.change": "Scroll or shift-click to change",
  "gui.biogenic.collector.range": "Range: %s blocks",
  "info.biogenic.stopped": "Stopped by redstone", "info.biogenic.blocked": "Blocked", "info.biogenic.no_target": "Needs a belt or inventory next to it",
  "message.biogenic.missing_casing": "Plant Casing missing here", "message.biogenic.wrong_block": "%s does not belong here",
  "message.biogenic.must_be_hollow": "The inside must be empty", "message.biogenic.needs_item_port": "Needs an Item Port set to input",
  "message.biogenic.needs_gas_port": "Needs a Gas Port", "message.biogenic.needs_energy_port": "Needs an Energy Port",
  "message.biogenic.needs_flywheel": "Needs a Flywheel", "message.biogenic.flywheel_front": "Flywheels only work in the front",
  "message.biogenic.port_taken": "Another plant already uses this port", "message.biogenic.not_loaded": "Part of the plant is not loaded" });

// --- Empty 16x12x16 room for the game tests ---
const str = s => { const b = Buffer.from(s), l = Buffer.alloc(2); l.writeUInt16BE(b.length); return Buffer.concat([l, b]); };
const int = n => { const b = Buffer.alloc(4); b.writeInt32BE(n); return b; };
const tag = (type, name, body) => Buffer.concat([Buffer.from([type]), str(name), body]);
const list = (type, items) => Buffer.concat([Buffer.from([type]), int(items.length), ...items]);
const end = Buffer.from([0]);
const nbt = Buffer.concat([tag(10, "", Buffer.concat([tag(3, "DataVersion", int(3955)), tag(9, "size", list(3, [16, 12, 16].map(int))),
  tag(9, "palette", list(10, [Buffer.concat([tag(8, "Name", str("minecraft:air")), end])])), tag(9, "blocks", list(10, [])), tag(9, "entities", list(10, [])), end]))]);
fs.mkdirSync(path.join(ROOT, "data/biogenic/structure"), { recursive: true });
fs.writeFileSync(path.join(ROOT, "data/biogenic/structure/test_room.nbt"), zlib.gzipSync(nbt));
