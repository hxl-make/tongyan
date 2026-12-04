"use strict";

const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const assert = require("node:assert/strict");

const MP_ROOT = path.resolve(__dirname, "..");
const logic = require("../utils/logic");
const store = require("../utils/store");
const sync = require("../utils/sync");
const constants = require("../utils/constants");

let passed = 0;

function test(name, fn) {
  try {
    fn();
    passed++;
    console.log(`  ✓ ${name}`);
  } catch (err) {
    console.error(`  ✗ ${name}`);
    console.error(err);
    process.exitCode = 1;
  }
}

function readJson(relPath) {
  const full = path.join(MP_ROOT, relPath);
  assert.ok(fs.existsSync(full), `Missing JSON file: ${relPath}`);
  return JSON.parse(fs.readFileSync(full, "utf8"));
}

function walkFiles(dir, extFilter, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name === "tests" || entry.name === "scripts") continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walkFiles(full, extFilter, out);
    else if (!extFilter || extFilter.includes(path.extname(entry.name))) out.push(full);
  }
  return out;
}

console.log("\n[1] Static Mini Program Structure & Compiler Checks");

let registeredRoutes = new Set();

test("Core config JSON files are valid", () => {
  const proj = readJson("project.config.json");
  assert.equal(proj.compileType, "miniprogram");
  const sitemap = readJson("sitemap.json");
  assert.ok(Array.isArray(sitemap.rules));
  const theme = readJson("theme.json");
  assert.ok(theme.light && theme.dark);
  const app = readJson("app.json");
  assert.equal(app.darkmode, true);
  assert.ok(Array.isArray(app.pages) && app.pages.length === 10);
  assert.ok(Array.isArray(app.subpackages) && app.subpackages.length === 1);
  assert.equal(app.subpackages[0].pages.length, 10);

  for (const p of app.pages) registeredRoutes.add("/" + p);
  for (const sp of app.subpackages) {
    for (const p of sp.pages) registeredRoutes.add("/" + sp.root + "/" + p);
  }
});

test("All 20 registered pages have complete .json/.js/.wxml/.wxss files", () => {
  for (const route of registeredRoutes) {
    const base = route.slice(1);
    for (const ext of [".json", ".js", ".wxml", ".wxss"]) {
      const full = path.join(MP_ROOT, base + ext);
      assert.ok(fs.existsSync(full), `Missing page file: ${base + ext}`);
    }
    readJson(base + ".json");
  }
});

test("All 8 tabBar PNG icons exist, are valid 81x81 PNGs, and under 40KB", () => {
  const app = readJson("app.json");
  assert.equal(app.tabBar.list.length, 4);
  for (const item of app.tabBar.list) {
    assert.ok(registeredRoutes.has("/" + item.pagePath), `tabBar pagePath not registered: ${item.pagePath}`);
    for (const iconPath of [item.iconPath, item.selectedIconPath]) {
      const full = path.join(MP_ROOT, iconPath);
      assert.ok(fs.existsSync(full), `Missing icon: ${iconPath}`);
      const buf = fs.readFileSync(full);
      assert.ok(buf.length > 0 && buf.length < 40 * 1024, `Icon size invalid: ${iconPath}`);
      assert.deepEqual(buf.subarray(0, 8), Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), `Not a PNG: ${iconPath}`);
      const w = buf.readUInt32BE(16);
      const h = buf.readUInt32BE(20);
      assert.equal(w, 81, `Expected 81px width for ${iconPath}`);
      assert.equal(h, 81, `Expected 81px height for ${iconPath}`);
    }
  }
});

test("All usingComponents references resolve to valid components", () => {
  const jsonFiles = walkFiles(MP_ROOT, [".json"]);
  for (const jf of jsonFiles) {
    const obj = JSON.parse(fs.readFileSync(jf, "utf8"));
    if (!obj.usingComponents) continue;
    for (const [tag, target] of Object.entries(obj.usingComponents)) {
      const base = target.startsWith("/") ? path.join(MP_ROOT, target.slice(1)) : path.resolve(path.dirname(jf), target);
      for (const ext of [".json", ".js", ".wxml", ".wxss"]) {
        assert.ok(fs.existsSync(base + ext), `Component ${tag} missing ${base + ext} (referenced from ${jf})`);
      }
      const compJson = JSON.parse(fs.readFileSync(base + ".json", "utf8"));
      assert.equal(compJson.component, true, `Component ${target} missing component: true`);
    }
  }
});

test("All JS files parse cleanly and every require() & route URL resolves", () => {
  const jsFiles = walkFiles(MP_ROOT, [".js"]);
  assert.ok(jsFiles.length >= 29, `Expected >= 29 JS files, got ${jsFiles.length}`);
  for (const file of jsFiles) {
    const code = fs.readFileSync(file, "utf8");
    new vm.Script(code, { filename: file });

    const reqRe = /require\(\s*["']([^"']+)["']\s*\)/g;
    let m;
    while ((m = reqRe.exec(code))) {
      const target = m[1];
      const resolved = path.resolve(path.dirname(file), target.endsWith(".js") ? target : target + ".js");
      assert.ok(fs.existsSync(resolved), `Broken require("${target}") in ${path.relative(MP_ROOT, file)}`);
    }

    const navRe = /url\s*:\s*["'`](\/(?:pages|pkg_games)\/[a-z0-9/_-]+)(?:\?[^"'`]*)?["'`]/g;
    while ((m = navRe.exec(code))) {
      assert.ok(registeredRoutes.has(m[1]), `Unregistered route "${m[1]}" in ${path.relative(MP_ROOT, file)}`);
    }
  }
});

test("All WXML templates have balanced tags and zero disallowed JS method calls in {{ }}", () => {
  const wxmlFiles = walkFiles(MP_ROOT, [".wxml"]);
  const disallowedMethodRe = /\.(slice|join|includes|find|map|filter|toFixed|split|trim|replace)\s*\(/;
  const selfClosingTags = new Set(["input", "switch", "image", "poker-card", "ivory-die", "penalty-bar", "dinner-banner"]);

  for (const file of wxmlFiles) {
    const raw = fs.readFileSync(file, "utf8").replace(/<!--[\s\S]*?-->/g, "");
    const rel = path.relative(MP_ROOT, file);

    // Check mustache expressions
    const mustacheRe = /\{\{([\s\S]*?)\}\}/g;
    let mm;
    while ((mm = mustacheRe.exec(raw))) {
      assert.ok(!disallowedMethodRe.test(mm[1]), `Disallowed JS method call in WXML {{${mm[1]}}} at ${rel}`);
    }

    // Check no empty bind/catch handlers and all handlers exist in matching JS file
    const handlerRe = /\b(?:bind|catch):?[a-zA-Z]+="([^"]*)"/g;
    const jsPath = file.replace(/\.wxml$/, ".js");
    const jsSrc = fs.existsSync(jsPath) ? fs.readFileSync(jsPath, "utf8") : "";
    let hm;
    while ((hm = handlerRe.exec(raw))) {
      const fnName = hm[1].trim();
      assert.ok(fnName.length > 0, `Empty event handler in ${rel}`);
      assert.ok(new RegExp(`\\b${fnName}\\s*\\(`).test(jsSrc), `Missing handler "${fnName}" in ${path.relative(MP_ROOT, jsPath)}`);
    }

    // Check tag balance (respecting quoted attribute values containing < or >)
    const tagRe = /<(\/?)([a-zA-Z][a-zA-Z0-9-]*)((?:\s+(?:[^"'<>/\s=]+(?:=(?:"[^"]*"|'[^']*'|[^\s"'=<>`]+))?))*\s*)(\/?)>/g;
    const stack = [];
    let tm;
    while ((tm = tagRe.exec(raw))) {
      const isClose = tm[1] === "/";
      const tag = tm[2];
      const isSelf = tm[4] === "/" || selfClosingTags.has(tag);
      if (isClose) {
        const last = stack.pop();
        assert.equal(last, tag, `Unbalanced closing tag </${tag}> (expected </${last}>) in ${rel}`);
      } else if (!isSelf) {
        stack.push(tag);
      }
    }
    assert.equal(stack.length, 0, `Unclosed tags [${stack.join(", ")}] in ${rel}`);
  }
});

console.log("\n[2] Domain Logic & Poker Engine Tests");

test("allocateProportionally preserves zero lost pennies", () => {
  const shares = logic.allocateProportionally([1000, 1000, 1000], 100);
  assert.equal(shares.reduce((a, b) => a + b, 0), 100);
  assert.deepEqual(shares, [34, 33, 33]);

  const weighted = logic.allocateProportionally([1500, 2500, 1000], 500);
  assert.equal(weighted.reduce((a, b) => a + b, 0), 500);
  assert.deepEqual(weighted, [150, 250, 100]);
});

test("equalSplit preserves total cents", () => {
  const split = logic.equalSplit(1000, 3);
  assert.equal(split.reduce((a, b) => a + b, 0), 1000);
  assert.deepEqual(split, [334, 333, 333]);
});

test("parseYuanToCents and formatYuan handle valid & invalid inputs", () => {
  assert.equal(logic.parseYuanToCents("12.5"), 1250);
  assert.equal(logic.parseYuanToCents("12.50"), 1250);
  assert.equal(logic.parseYuanToCents(""), 0);
  assert.equal(logic.parseYuanToCents("-5"), null);
  assert.equal(logic.parseYuanToCents("12.345"), null);
  assert.equal(logic.formatYuan(1250), "¥12.50");
  assert.equal(logic.formatYuan(-50), "-¥0.50");
});

test("simplifyDebts cancels circular and transitive debts", () => {
  const members = [
    { id: "a", name: "小禾" },
    { id: "b", name: "阿远" },
    { id: "c", name: "陈晨" }
  ];
  const expenses = [
    { payerId: "a", shares: [{ memberId: "b", cents: 3000, status: "due" }] },
    { payerId: "b", shares: [{ memberId: "c", cents: 3000, status: "due" }] }
  ];
  const transfers = logic.simplifyDebts(members, [], expenses);
  assert.equal(transfers.length, 1);
  assert.equal(transfers[0].fromId, "c");
  assert.equal(transfers[0].toId, "a");
  assert.equal(transfers[0].cents, 3000);
});

test("computeAcConsensus handles overlap and disjoint intervals", () => {
  const overlap = logic.computeAcConsensus([
    { minTemp: 23, maxTemp: 26 },
    { minTemp: 25, maxTemp: 28 }
  ]);
  assert.equal(overlap.overlap, true);
  assert.equal(overlap.suggested, 26);

  const disjoint = logic.computeAcConsensus([
    { minTemp: 20, maxTemp: 22 },
    { minTemp: 26, maxTemp: 28 }
  ]);
  assert.equal(disjoint.overlap, false);
  assert.equal(disjoint.suggested, 24);
});

test("computeFairWeights halves recent winner probabilities", () => {
  const rounds = [
    { winnerIds: ["a"] },
    { winnerIds: ["a"] }
  ];
  const weights = logic.computeFairWeights(["a", "b"], rounds, true);
  assert.equal(weights.a, 25);
  assert.equal(weights.b, 100);
  const picks = logic.weightedSample(["a", "b"], weights, 1, () => 0.5);
  assert.equal(picks.length, 1);
});

test("PokerEngine evaluates Zhajinhua hands and 235-beats-trips rule", () => {
  const trips = [
    { rank: "A", value: 14, suit: "S", symbol: "♠", isRed: false },
    { rank: "A", value: 14, suit: "H", symbol: "♥", isRed: true },
    { rank: "A", value: 14, suit: "C", symbol: "♣", isRed: false }
  ];
  const straightFlush = [
    { rank: "Q", value: 12, suit: "H", symbol: "♥", isRed: true },
    { rank: "K", value: 13, suit: "H", symbol: "♥", isRed: true },
    { rank: "A", value: 14, suit: "H", symbol: "♥", isRed: true }
  ];
  const special235 = [
    { rank: "2", value: 2, suit: "S", symbol: "♠", isRed: false },
    { rank: "3", value: 3, suit: "H", symbol: "♥", isRed: true },
    { rank: "5", value: 5, suit: "C", symbol: "♣", isRed: false }
  ];
  const pair = [
    { rank: "9", value: 9, suit: "S", symbol: "♠", isRed: false },
    { rank: "9", value: 9, suit: "D", symbol: "♦", isRed: true },
    { rank: "K", value: 13, suit: "C", symbol: "♣", isRed: false }
  ];

  assert.equal(logic.PokerEngine.evaluateZjh(trips).category, 6);
  assert.equal(logic.PokerEngine.evaluateZjh(straightFlush).category, 5);
  assert.equal(logic.PokerEngine.evaluateZjh(special235).is235, true);
  assert.equal(logic.PokerEngine.evaluateZjh(pair).category, 2);

  assert.ok(logic.PokerEngine.compareZjh(trips, straightFlush, true) > 0);
  assert.ok(logic.PokerEngine.compareZjh(special235, trips, true) > 0);
  assert.ok(logic.PokerEngine.compareZjh(trips, special235, false) > 0);
  assert.ok(logic.PokerEngine.compareZjh(pair, special235, true) > 0);
});

console.log("\n[3] Store Lifecycle & Snapshot Compatibility Tests");

test("Fresh install starts un-onboarded until leader creates or joins a dorm", () => {
  const empty = store.resetToEmpty();
  assert.equal(empty.onboarded, false);
  assert.equal(empty.members.length, 0);
  assert.equal(store.isOnboarded(), false);

  assert.equal(store.setupDorm("  ", "室长").ok, false);
  assert.equal(store.setupDorm("3栋518", "  ").ok, false);
  assert.equal(store.setupDorm("3栋518", "室长", ["室长"]).ok, false);
  assert.equal(store.setupDorm("3栋518", "室长", ["A", "B", "C", "D", "E", "F"]).ok, false);

  const created = store.setupDorm("3栋518", "室长", ["阿远", "陈晨"]);
  assert.equal(created.ok, true);
  assert.equal(store.isOnboarded(), true);
  assert.equal(created.state.dormName, "3栋518");
  assert.deepEqual(
    created.state.members.map((m) => m.name),
    ["室长", "阿远", "陈晨"]
  );

  // Joining an existing dorm via snapshot code onboards an empty install.
  const code = sync.buildSnapshotCode();
  store.resetToEmpty();
  assert.equal(store.isOnboarded(), false);
  const imp = store.importJson(code);
  assert.equal(imp.ok, true);
  assert.equal(store.isOnboarded(), true);
  assert.equal(store.getState().dormName, "3栋518");
});

test("Full store flow: meals, AA, chores, quiet, AC, fair draw, shields, snapshot roundtrip", () => {
  const s0 = store.resetToSeed();
  assert.equal(s0.members.length, 4);
  assert.equal(constants.UNDERCOVER_PAIRS.length, 28);
  assert.equal(constants.MOST_LIKELY_PROMPTS.length, 18);

  // Add members up to 6
  assert.equal(store.addMember("阿明"), null);
  assert.equal(store.addMember("老王"), null);
  assert.ok(store.addMember("第七人") !== null);

  // Meal order proportional split
  const meal = store.createMealOrder("二食堂二楼", "15分钟后");
  store.upsertMealDish(meal.id, "m-1", "黄焖鸡", "微辣");
  store.upsertMealDish(meal.id, "m-2", "烧鸭饭", "多汁");
  store.closeMealOrder(meal.id);
  store.billMealOrder(meal.id, { "m-1": 1500, "m-2": 2500 }, 800, 400);
  const billed = store.getState().mealOrders.find((o) => o.id === meal.id);
  assert.equal(billed.phase, "billed");
  assert.equal(billed.totalCents, 3600);
  assert.equal(billed.items.reduce((a, b) => a + b.finalCents, 0), 3600);
  assert.equal(store.getState().members.find((m) => m.id === "m-1").merit, 45);

  // Shared AA expense
  store.addExpense("电费", "水电费", 10000, "m-1", ["m-1", "m-2", "m-3", "m-4"], "12月");
  const totals = logic.myLedgerTotals("m-1", store.getState().mealOrders, store.getState().expenses);
  assert.ok(totals.incoming > 7500);

  // Health & Chores
  store.reportHealthLow("trash");
  const earnedClean = store.cleanHealthArea("trash");
  assert.equal(earnedClean, 10);
  const earnedChore = store.completeChore();
  assert.equal(earnedChore, 15);

  // Quiet, AC, Items, Notices
  store.confirmQuietRule();
  store.sendSoftReminder(constants.SOFT_REMINDER_TEMPLATES[0]);
  store.voteAc(24, 26);
  store.addSharedItem("卷尺", "书架");
  store.addNotice("今晚查寝");
  assert.equal(store.getState().notices.length, 1);

  // Fair Draw & Shield Redraw
  const drawRes = store.runFairDraw("听讲座", 1, true, ["m-1", "m-2", "m-3"], { 小满: "有实验" });
  assert.equal(drawRes.ok, true);
  const winId = drawRes.round.winnerIds[0];
  store.switchActiveMember(winId);
  // Ensure winner has merit & shield
  store.completeChore();
  store.completeChore();
  store.buyShield();
  const shieldErr = store.useShieldOnDraw(drawRes.round.id, winId);
  assert.equal(shieldErr, null);
  const updatedRound = store.getState().drawRounds.find((r) => r.id === drawRes.round.id);
  assert.equal(updatedRound.shieldLogs.length, 1);
  assert.ok(!updatedRound.winnerIds.includes(winId));

  // Snapshot export & import (TONGYAN: prefix + raw Android-compatible JSON)
  const snapshotCode = sync.buildSnapshotCode();
  assert.ok(snapshotCode.startsWith("TONGYAN:"));
  const settlementTxt = sync.buildSettlementCopyText(store.getState());
  assert.ok(settlementTxt.includes("最少转账清账方案"));
  const mealTxt = sync.buildMealBillCopyText(billed);
  assert.ok(mealTxt.includes("二食堂二楼"));

  store.resetBlankDorm("测试寝室", "小测");
  assert.equal(store.getState().dormName, "测试寝室");
  const imp = store.importJson(snapshotCode);
  assert.equal(imp.ok, true);
  assert.equal(store.getState().dormName, "6栋402");
  assert.equal(store.getState().members.length, 6);
});

console.log(`\nAll ${passed} checks passed!`);
