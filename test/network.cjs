"use strict";

const assert = require("node:assert/strict");
const { spawn } = require("node:child_process");
const crypto = require("node:crypto");
const fs = require("node:fs");
const net = require("node:net");
const os = require("node:os");
const path = require("node:path");
const { once } = require("node:events");
const games = require("../games.cjs");

const source = path.join(__dirname, "..");
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
const key = crypto.randomBytes(32).toString("hex");
const checks = [];
const passed = name => checks.push(name);

async function freePort() {
  const probe = net.createServer();
  probe.listen(0, "127.0.0.1");
  await once(probe, "listening");
  const port = probe.address().port;
  await new Promise(resolve => probe.close(resolve));
  return port;
}

async function fixture() {
  const port = await freePort();
  const base = "http://127.0.0.1:" + port;
  const tmpRoot = fs.realpathSync(os.tmpdir());
  const data = fs.mkdtempSync(path.join(tmpRoot, "tongyan-qa-"));
  let proc;
  let serverOutput = "";
  async function start() {
    proc = spawn(process.execPath, [path.join(source, "server.cjs")], {
      cwd: source,
      windowsHide: true,
      env: { ...process.env, PORT: String(port), HOST: "127.0.0.1", DATA_DIR: data, OWNER_KEY: key },
      stdio: ["ignore", "pipe", "pipe"]
    });
    proc.stdout.on("data", chunk => { serverOutput = (serverOutput + chunk.toString()).slice(-9000); });
    proc.stderr.on("data", chunk => { serverOutput = (serverOutput + chunk.toString()).slice(-9000); });
    for (let i = 0; i < 100; i++) {
      if (proc.exitCode !== null) throw Error("Server quit at startup: " + serverOutput.replaceAll(key, "[owner key]"));
      try {
        const response = await fetch(base + "/api/health");
        if (response.ok) return;
      } catch {}
      await pause(100);
    }
    throw Error("Timed out waiting for HTTP readiness");
  }
  async function stop() {
    if (proc && proc.exitCode === null && proc.signalCode === null) {
      const exited = once(proc, "exit");
      proc.kill();
      await exited;
    }
  }
  async function close() {
    await stop();
    const target = fs.realpathSync(data);
    assert.equal(path.dirname(target), tmpRoot);
    assert(path.basename(target).startsWith("tongyan-qa-"));
    fs.rmSync(target, { recursive: true });
  }
  return { base, start, stop, close, key };
}

function client(base) {
  let cookie = "";
  async function call(route, body, good = true) {
    const headers = {};
    if (cookie) headers.cookie = cookie;
    if (body !== undefined) Object.assign(headers, { "Content-Type": "application/json", Origin: base });
    const response = await fetch(base + route, {
      method: body === undefined ? "GET" : "POST",
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    });
    const set = response.headers.get("set-cookie");
    if (set) cookie = set.split(";")[0];
    const data = await response.json();
    if (good !== null) {
      assert.equal(response.ok, good, route + " " + (body?.op || "") + " " + response.status + " " + JSON.stringify(data).slice(0, 260));
    }
    return { response, data };
  }
  const post = async (r, b, g) => (await call(r, b, g)).data;
  const cmd = (op, args, good = true, requestId = crypto.randomUUID()) => post("/api/command", { op, args, requestId }, good);
  return { post, call, cmd, state: async () => (await call("/api/state")).data };
}

function findOrder(s, id) { return s.orders.find(x => x.id === id); }
function findRoom(s, id) { return s.gameRooms.find(x => x.id === id); }

async function run() {
  // 0. Unit checks on Zhajinhua poker evaluator
  const leopard = [{ val: 9, suit: "S" }, { val: 9, suit: "H" }, { val: 9, suit: "D" }];
  const straightFlush = [{ val: 14, suit: "H" }, { val: 13, suit: "H" }, { val: 12, suit: "H" }];
  const flush = [{ val: 14, suit: "C" }, { val: 9, suit: "C" }, { val: 4, suit: "C" }];
  const straightA23 = [{ val: 14, suit: "S" }, { val: 3, suit: "H" }, { val: 2, suit: "D" }];
  const pair = [{ val: 10, suit: "S" }, { val: 10, suit: "H" }, { val: 3, suit: "C" }];
  const hand235 = [{ val: 5, suit: "S" }, { val: 3, suit: "H" }, { val: 2, suit: "D" }];
  assert.equal(games.evaluateZjhHand(leopard).label, "豹子");
  assert.equal(games.evaluateZjhHand(straightFlush).label, "顺金");
  assert.equal(games.evaluateZjhHand(flush).label, "金花");
  assert.equal(games.evaluateZjhHand(straightA23).label, "顺子");
  assert.equal(games.evaluateZjhHand(pair).label, "对子");
  assert.equal(games.compareZjh(leopard, straightFlush), 1);
  assert.equal(games.compareZjh(straightFlush, flush), 1);
  assert.equal(games.compareZjh(flush, straightA23), 1);
  assert.equal(games.compareZjh(straightA23, pair), 1);
  assert.equal(games.compareZjh(hand235, leopard, true), 1);
  passed("Zhajinhua poker hand evaluation and 235 special rule");

  const server = await fixture();
  try {
    await server.start();
    const alice = client(server.base);
    const bob = client(server.base);
    const carol = client(server.base);
    const guest = client(server.base);
    const partyGuest = client(server.base);
    const stranger = client(server.base);

    // 1. Setup & Member Invites
    await alice.post("/api/setup", { key, name: "小禾", roomName: "6栋402" });
    const a = (await alice.state()).actor.id;
    const inv1 = await alice.post("/api/invites", {});
    await bob.post("/api/join", { code: inv1.code, name: "阿远" });
    const b = (await bob.state()).actor.id;
    await stranger.post("/api/join", { code: inv1.code, name: "冒充者" }, false);
    const inv2 = await alice.post("/api/invites", {});
    await carol.post("/api/join", { code: inv2.code, name: "陈晨" });
    const c = (await carol.state()).actor.id;
    assert.equal((await alice.state()).room.members.length, 3);
    passed("room setup, single-use member invitations, and session isolation");

    // 2. Meal Order, Guest Single-Card Isolation & Exact Proportional Allocation
    const orderArgs = { title: "二食堂午饭", deadline: Date.now() + 3600000 };
    const onceId = crypto.randomUUID();
    const orderId = (await alice.cmd("meal.create", orderArgs, true, onceId)).result.id;
    assert.equal((await alice.cmd("meal.create", orderArgs, true, onceId)).result.id, orderId);
    const shareCode = findOrder(await alice.state(), orderId).shareCode;
    await guest.post("/api/guest", { code: shareCode, name: "小满" });
    const g = (await guest.state()).actor.id;
    await guest.post("/api/invites", {}, false);
    await Promise.all([
      alice.cmd("meal.join", { id: orderId, dish: "牛腩饭", note: "A_secret", revision: 0 }),
      bob.cmd("meal.join", { id: orderId, dish: "小炒肉", note: "B_secret", revision: 0 }),
      guest.cmd("meal.join", { id: orderId, dish: "豆腐饭", note: "G_secret", revision: 0 })
    ]);
    assert(!JSON.stringify(await guest.state()).includes("B_secret"));
    await bob.cmd("meal.join", { id: orderId, dish: "过期修改", note: "", revision: 0 }, false);
    await alice.cmd("meal.close", { id: orderId });
    const billPayload = {
      id: orderId,
      items: [
        { memberId: a, bought: true, goods: 1200 },
        { memberId: b, bought: true, goods: 1000 },
        { memberId: g, bought: true, goods: 800 }
      ],
      discount: 400,
      delivery: 150
    };
    await alice.cmd("meal.bill", billPayload);
    const billed = findOrder(await alice.state(), orderId);
    assert.equal(billed.totals.total, 2750);
    assert.deepEqual(new Map(billed.rows.map(r => [r.memberId, r.amount])), new Map([[a, 1100], [b, 917], [g, 733]]));
    await bob.cmd("meal.sent", { id: orderId });
    await alice.cmd("meal.received", { id: orderId, memberId: b });
    await guest.cmd("meal.sent", { id: orderId });
    await alice.cmd("meal.received", { id: orderId, memberId: g });
    assert.equal(findOrder(await alice.state(), orderId).billStatus, "已结清");
    passed("meal ordering, guest privacy, proportional billing, and settlement");

    // 3. Shared AA Ledger & Debt Simplification
    const exp1 = (await alice.cmd("ledger.create", {
      title: "12月电费", category: "水电费", totalCents: 6000, payerId: a, participants: [a, b, c], splitType: "equal"
    })).result.id;
    await bob.cmd("ledger.create", {
      title: "烧烤聚餐", category: "聚餐酒水", totalCents: 6000, payerId: b, participants: [a, b, c], splitType: "equal"
    });
    // Net balances: A paid 6000 owes 2000 -> +2000; B paid 6000 owes 2000 -> +2000; C owes 4000 -> -4000
    // Wait: each expense splits 2000 each:
    // Exp1 (A paid 6000): B owes A 2000, C owes A 2000 -> A:+4000, B:-2000, C:-2000
    // Exp2 (B paid 6000): A owes B 2000, C owes B 2000 -> A:+2000, B:+2000, C:-4000
    // Simplified transfers should be just 2 transfers: C -> A 2000, C -> B 2000!
    const ledgerState = await alice.state();
    assert.equal(ledgerState.net[a], 2000);
    assert.equal(ledgerState.net[b], 2000);
    assert.equal(ledgerState.net[c], -4000);
    assert.equal(ledgerState.simplified.length, 2);
    await bob.cmd("ledger.sent", { id: exp1 });
    await alice.cmd("ledger.received", { id: exp1, memberId: b });
    passed("shared AA ledger and minimum-transfer debt simplification");

    // 4. Community: Status Board, Health Bars, Chores, Quiet Hours, Anonymous Soft Reminders, AC Consensus, Items & Notices
    await alice.cmd("status.set", { status: "canteen", note: "二食堂可带饭" });
    assert.equal((await bob.state()).statuses[a].id, "canteen");
    await bob.cmd("health.report", { id: "trash" });
    const cleanRes = (await carol.cmd("health.clean", { id: "trash" })).result;
    assert.equal(cleanRes.hp, 100);
    assert.equal(cleanRes.earned, 10);
    await alice.cmd("chore.done", {});
    await alice.cmd("chore.swap", { targetId: b });
    const windowTime = delta => {
      const d = new Date(Date.now() + delta);
      return String(d.getHours()).padStart(2, "0") + ":" + String(d.getMinutes()).padStart(2, "0");
    };
    await alice.cmd("quiet.propose", { version: 0, start: windowTime(-3600000), end: windowTime(3600000) });
    await Promise.all([alice.cmd("quiet.agree", { version: 1 }), bob.cmd("quiet.agree", { version: 1 }), carol.cmd("quiet.agree", { version: 1 })]);
    assert.equal((await alice.state()).quiet.active, true);
    await bob.cmd("quiet.remind", { version: 1 });
    assert((await alice.state()).quiet.noticeAt);
    const soft1 = (await carol.cmd("remind.send", { templateId: "quiet_night" })).result;
    const soft2 = (await bob.cmd("remind.send", { templateId: "quiet_night" })).result;
    assert.equal(soft1.merged, false);
    assert.equal(soft2.merged, true);
    await alice.cmd("ac.vote", { min: 24, max: 26 });
    await bob.cmd("ac.vote", { min: 25, max: 28 });
    const acState = (await alice.state()).ac;
    assert.equal(acState.overlap, true);
    assert.equal(acState.suggested, 26); // midpoint of [25, 26] rounded -> 26
    const itemId = (await alice.cmd("item.add", { name: "吹风机", note: "靠门桌面" })).result.id;
    await bob.cmd("item.borrow", { id: itemId });
    await carol.cmd("item.borrow", { id: itemId }, false);
    await bob.cmd("item.return", { id: itemId });
    await alice.cmd("notice.add", { text: "周四下午三点阿姨查寝" });
    passed("status board, health bars, chores, quiet hours, anonymous reminders, AC consensus, and shared items");

    // 5. 「天选打工人」 Weighted Fair Draw, Leave Excuse, Merit Shield Redraw & Task Completion
    // First give Alice enough merit to buy a shield (she already has 20 init + 5 meal + 15 chore = 40!)
    assert((await alice.state()).myMerit >= 30);
    await alice.cmd("merit.buyShield", {});
    assert.equal((await alice.state()).myShields, 1);

    const drawId = (await alice.cmd("draw.create", { name: "凑人头听水讲座", count: 1, mode: "all", fairMode: true, after: null })).result.id;
    await carol.cmd("draw.enrol", { id: drawId, joined: false, excuse: "此时有实验课" });
    const openDraw = (await alice.state()).draws[0];
    assert.deepEqual(openDraw.entrants.sort(), [a, b].sort());
    assert.equal(openDraw.excuses[c], "此时有实验课");
    const picked = (await alice.cmd("draw.pick", { id: drawId, rev: openDraw.rev })).result;
    assert([a, b].includes(picked.winner));
    // Re-pick must return same winner (tamper-proof)
    assert.equal((await alice.cmd("draw.pick", { id: drawId, rev: openDraw.rev })).result.winner, picked.winner);
    let currentWinner = picked.winner;
    if (currentWinner === a) {
      const shielded = (await alice.cmd("draw.shield", { id: drawId })).result;
      assert.equal(shielded.replacement, b);
      currentWinner = b;
      assert.equal((await alice.state()).myShields, 0);
    }
    const winClient = currentWinner === a ? alice : bob;
    await winClient.cmd("draw.task", { id: drawId, next: "accepted" });
    const doneTask = (await winClient.cmd("draw.task", { id: drawId, next: "done" })).result;
    assert.equal(doneTask.earned, 20);
    passed("天选打工人 fair draw, leave excuse, tamper-proof lock, shield redraw, and merit compensation");

    // 6. Online Party Games + Visiting Party-Guest Link Isolation
    // 6a. 小姐牌 (Lady Card) + Party Guest
    const ladyCreated = (await alice.cmd("game.create", { type: "lady", title: "寝室小姐牌局", autoJoinAll: true })).result;
    await partyGuest.post("/api/party-guest", { code: ladyCreated.shareCode, name: "隔壁老王" });
    assert.equal((await partyGuest.state()).actor.kind, "party");
    assert.equal((await partyGuest.state()).orders.length, 0);
    await partyGuest.cmd("game.join", { roomId: ladyCreated.id });
    const drawnCard = (await partyGuest.cmd("game.lady.draw", { roomId: ladyCreated.id })).result;
    assert.equal(drawnCard.remaining, 51);
    await alice.cmd("game.lady.rules", { roomId: ladyCreated.id, rules: { A: { title: "指定干杯", desc: "指定一人喝饮料" } } });
    assert.equal(findRoom(await alice.state(), ladyCreated.id).state.rules.A.title, "指定干杯");
    passed("小姐牌 multiplayer deck, custom rules, and party-guest isolation");

    // 6b. 趣味炸金花 (Zhajinhua multiplayer hidden cards + compare)
    const zjhRoom = (await alice.cmd("game.create", { type: "zhajinhua", unit: "口饮料", autoJoinAll: false })).result.id;
    await bob.cmd("game.join", { roomId: zjhRoom });
    await alice.cmd("game.zjh.start", { roomId: zjhRoom });
    // Before peeking, cards must be hidden from both players
    let zState = findRoom(await alice.state(), zjhRoom).state;
    assert.equal(zState.seats.every(s => s.cards === null), true);
    await alice.cmd("game.zjh.peek", { roomId: zjhRoom });
    zState = findRoom(await alice.state(), zjhRoom).state;
    assert.equal(zState.seats.find(s => s.id === a).cards.length, 3);
    assert.equal(zState.seats.find(s => s.id === b).cards, null);
    const firstTurn = zState.turnId === a ? alice : bob;
    const otherId = zState.turnId === a ? b : a;
    await firstTurn.cmd("game.zjh.call", { roomId: zjhRoom });
    const secondTurn = zState.turnId === a ? bob : alice;
    await secondTurn.cmd("game.zjh.compare", { roomId: zjhRoom, targetId: zState.turnId });
    zState = findRoom(await alice.state(), zjhRoom).state;
    assert.equal(zState.phase, "settled");
    assert(zState.winnerId === a || zState.winnerId === b);
    assert(zState.seats.every(s => Array.isArray(s.cards) && s.cards.length === 3));
    passed("趣味炸金花 hidden-card privacy, betting turns, compare, and settlement");

    // 6c. 电子大话骰 (Online Liar's Dice hidden cups + reveal auto-tally)
    const diceRoom = (await alice.cmd("game.create", { type: "dice", autoJoinAll: true })).result.id;
    await alice.cmd("game.dice.roll", { roomId: diceRoom });
    await bob.cmd("game.dice.roll", { roomId: diceRoom });
    const diceBefore = findRoom(await bob.state(), diceRoom).state;
    assert.equal(diceBefore.cups.find(x => x.id === a).dice, null);
    assert.equal(diceBefore.cups.find(x => x.id === b).dice.length, 5);
    await alice.cmd("game.dice.reveal", { roomId: diceRoom });
    const diceAfter = findRoom(await bob.state(), diceRoom).state;
    assert.equal(diceAfter.revealed, true);
    assert.equal(diceAfter.totals.raw.reduce((x, y) => x + y, 0), 10);
    passed("电子大话骰 hidden cup privacy and reveal automatic point tally");

    // 6d. 谁是卧底 & 谁最可能
    const ucRoom = (await alice.cmd("game.create", { type: "undercover", autoJoinAll: true })).result.id;
    await alice.cmd("game.uc.start", { roomId: ucRoom, civilianWord: "早八", undercoverWord: "满课" });
    const wordsSeen = new Set([
      findRoom(await alice.state(), ucRoom).state.myWord,
      findRoom(await bob.state(), ucRoom).state.myWord,
      findRoom(await carol.state(), ucRoom).state.myWord
    ]);
    assert.equal(wordsSeen.size, 2);
    assert.equal(findRoom(await bob.state(), ucRoom).state.civilianWord, null);
    await alice.cmd("game.uc.vote", { roomId: ucRoom, targetId: b });
    await carol.cmd("game.uc.vote", { roomId: ucRoom, targetId: b });
    await alice.cmd("game.uc.settle", { roomId: ucRoom });
    assert.equal(findRoom(await alice.state(), ucRoom).state.phase, "ended");

    const mlRoom = (await alice.cmd("game.create", { type: "mostlikely", prompt: "谁最爱熬夜？", autoJoinAll: true })).result.id;
    await alice.cmd("game.ml.vote", { roomId: mlRoom, targetId: c });
    await bob.cmd("game.ml.vote", { roomId: mlRoom, targetId: c });
    assert.equal(findRoom(await carol.state(), mlRoom).state.tally, null);
    await alice.cmd("game.ml.reveal", { roomId: mlRoom });
    assert.deepEqual(findRoom(await carol.state(), mlRoom).state.topIds, [c]);
    await alice.cmd("game.end", { roomId: mlRoom });
    assert.equal((await alice.state()).gameHistory.length, 1);
    passed("谁是卧底 secret words/voting and 谁最可能 blind voting + history");

    // 7. Server Restart Persistence & Idempotency
    await server.stop();
    await server.start();
    assert.equal((await alice.state()).actor.id, a);
    assert.equal((await alice.state()).room.members.length, 3);
    assert.equal((await alice.state()).expenses.length, 2);
    assert.equal((await alice.state()).gameHistory.length, 1);
    assert.equal((await alice.cmd("meal.create", orderArgs, true, onceId)).result.id, orderId);
    passed("restart preserves all modules, sessions, and command idempotency");

    console.log(JSON.stringify({ ok: true, count: checks.length, tests: checks }, null, 2));
  } finally {
    await server.close();
  }
}

module.exports = { fixture, client };
if (require.main === module) {
  run().catch(err => {
    console.error(err);
    process.exitCode = 1;
  });
}
