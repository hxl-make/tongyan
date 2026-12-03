"use strict";

const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");
const os = require("node:os");
const { randomBytes, createHash, timingSafeEqual } = require("node:crypto");

const meals = require("./meals.cjs");
const ledger = require("./ledger.cjs");
const community = require("./community.cjs");
const games = require("./games.cjs");

const port = Number(process.env.PORT || 4177);
const host = process.env.HOST || "0.0.0.0";
const folder = path.resolve(process.env.DATA_DIR || path.join(__dirname, "data"));
const dataFile = path.join(folder, "dorm.json");
const random = () => randomBytes(24).toString("base64url");
const digest = text => createHash("sha256").update(text).digest("hex");
const ownerKey = process.env.OWNER_KEY || random();
const hour = 60 * 60 * 1000;

function fail(message, status = 400) {
  throw Object.assign(new Error(message), { status });
}

function readText(value, label, max) {
  if (typeof value !== "string" || !value.trim() || [...value.trim()].length > max) {
    fail(label + "请填写 1 至 " + max + " 个字");
  }
  return value.trim();
}

const ipList = [...new Set(
  Object.values(os.networkInterfaces()).flat()
    .filter(n => n && n.family === "IPv4" && !n.internal && !n.address.startsWith("169.254."))
    .sort((a, b) => Number(!/^192\.168\./.test(a.address)) - Number(!/^192\.168\./.test(b.address)))
    .map(n => n.address)
)];

function hasKey(value) {
  return typeof value === "string" && timingSafeEqual(Buffer.from(digest(value)), Buffer.from(digest(ownerKey)));
}

function defaultHealth() {
  const now = Date.now();
  return [
    { id: "trash", name: "寝室垃圾桶", icon: "🗑️", decayHours: 36, updatedAt: now, penalty: 0, lastBy: null, merit: 10 },
    { id: "floor", name: "寝室地板", icon: "🧹", decayHours: 72, updatedAt: now, penalty: 0, lastBy: null, merit: 15 },
    { id: "sink", name: "洗手台/卫生间", icon: "🚰", decayHours: 60, updatedAt: now, penalty: 0, lastBy: null, merit: 15 },
    { id: "water", name: "桶装饮用水", icon: "💧", decayHours: 96, updatedAt: now, penalty: 0, lastBy: null, merit: 20 }
  ];
}

function createInitialDb() {
  return {
    v: 2,
    rev: 0,
    room: null,
    members: [],
    sessions: {},
    invites: [],
    orders: [],
    expenses: [],
    quiet: null,
    reminders: [],
    statuses: {},
    health: defaultHealth(),
    chores: { tasks: ["倒垃圾", "扫地拖地", "清理洗手台"], rotation: [], index: 0, logs: [] },
    acVotes: {},
    items: [],
    notices: [],
    draws: [],
    merit: {},
    shields: {},
    gameRooms: [],
    gameHistory: [],
    receipts: []
  };
}

function openDb() {
  fs.mkdirSync(folder, { recursive: true });
  if (!fs.existsSync(dataFile)) return createInitialDb();
  const saved = JSON.parse(fs.readFileSync(dataFile, "utf8").replace(/^\uFEFF/, ""));
  if (!saved || ![1, 2].includes(saved.v) || !Array.isArray(saved.members) || !Array.isArray(saved.orders) || !saved.sessions) {
    throw new Error("数据文件格式不匹配");
  }
  const base = createInitialDb();
  return {
    ...base,
    ...saved,
    v: 2,
    expenses: Array.isArray(saved.expenses) ? saved.expenses : [],
    reminders: Array.isArray(saved.reminders) ? saved.reminders : [],
    statuses: saved.statuses && typeof saved.statuses === "object" ? saved.statuses : {},
    health: Array.isArray(saved.health) && saved.health.length ? saved.health : base.health,
    chores: saved.chores && typeof saved.chores === "object" ? saved.chores : base.chores,
    acVotes: saved.acVotes && typeof saved.acVotes === "object" ? saved.acVotes : {},
    items: Array.isArray(saved.items) ? saved.items : [],
    notices: Array.isArray(saved.notices) ? saved.notices : [],
    draws: Array.isArray(saved.draws) ? saved.draws : [],
    merit: saved.merit && typeof saved.merit === "object" ? saved.merit : {},
    shields: saved.shields && typeof saved.shields === "object" ? saved.shields : {},
    gameRooms: Array.isArray(saved.gameRooms) ? saved.gameRooms : [],
    gameHistory: Array.isArray(saved.gameHistory) ? saved.gameHistory : [],
    receipts: Array.isArray(saved.receipts) ? saved.receipts : []
  };
}

let db = openDb();

function commit(next) {
  next.rev++;
  const tmp = dataFile + ".tmp";
  const fd = fs.openSync(tmp, "w", 0o600);
  try {
    fs.writeFileSync(fd, JSON.stringify(next), "utf8");
    fs.fsyncSync(fd);
  } finally {
    fs.closeSync(fd);
  }
  fs.renameSync(tmp, dataFile);
  db = next;
}

function existing(req, source) {
  const token = /(?:^|;\s*)tongyan=([A-Za-z0-9_-]{32})(?:$|;)/.exec(req.headers.cookie || "")?.[1];
  const key = token ? digest(token) : "";
  return (key && source.sessions[key]) || null;
}

function useSession(req, next) {
  const found = existing(req, next);
  if (found) return { session: found };
  const token = random();
  const session = {
    id: "u-" + random(),
    memberId: null,
    name: null,
    orderId: null,
    partyRoomId: null,
    grants: [],
    partyGrants: []
  };
  next.sessions[digest(token)] = session;
  return { session, token };
}

function identity(session, source) {
  if (!session) return null;
  const user = session.memberId && source.members.find(m => m.id === session.memberId);
  if (user) return { id: user.id, name: user.name, kind: "member" };
  if (session.partyRoomId && Array.isArray(session.partyGrants) && session.partyGrants.includes(session.partyRoomId)) {
    return {
      id: session.id,
      name: session.partyNames?.[session.partyRoomId] || session.name,
      kind: "party",
      partyRoomId: session.partyRoomId
    };
  }
  if (session.orderId && Array.isArray(session.grants) && session.grants.includes(session.orderId)) {
    return {
      id: session.id,
      name: session.cardNames?.[session.orderId] || session.name,
      kind: "guest",
      orderId: session.orderId
    };
  }
  return null;
}

function baseFor(req) {
  const originHost = new URL("http://" + req.headers.host);
  if (["localhost", "127.0.0.1", "[::1]"].includes(originHost.hostname) && ipList.length && host !== "127.0.0.1") {
    return "http://" + ipList[0] + ":" + port;
  }
  return originHost.origin;
}

function view(req, source = db) {
  const actor = identity(existing(req, source), source);
  const room = actor?.kind === "member"
    ? {
        name: source.room.name,
        ownerId: source.room.ownerId,
        members: source.members.map(({ id, name }) => ({
          id,
          name,
          merit: Number(source.merit?.[id] || 0),
          shields: Number(source.shields?.[id] || 0)
        }))
      }
    : null;
  const communityState = actor?.kind === "member"
    ? community.view(source, actor)
    : { quiet: null, reminders: [], statuses: {}, health: [], chores: null, ac: null, items: [], notices: [] };
  const ledgerState = actor?.kind === "member"
    ? ledger.view(source, actor)
    : { expenses: [], simplified: [], net: {} };
  const gameState = actor && ["member", "party"].includes(actor.kind)
    ? games.view(source, actor)
    : { draws: [], gameRooms: [], gameHistory: [], merit: {}, shields: {}, myMerit: 0, myShields: 0 };

  return {
    ready: !!source.room,
    serverNow: Date.now(),
    actor,
    room,
    shareBase: baseFor(req),
    orders: actor && ["member", "guest"].includes(actor.kind) ? meals.view(source, actor) : [],
    ...ledgerState,
    ...communityState,
    ...gameState
  };
}

function inviteRecord(source, code) {
  const rec = typeof code === "string" && source.invites.find(i => i.hash === digest(code));
  if (!rec || rec.used || rec.expires <= Date.now()) {
    fail("这张寝室邀请已使用或已过期，请室友再发一张", 410);
  }
  return rec;
}

function publicCard(source, code) {
  if (typeof code !== "string" || !code || code.length > 128) fail("带饭链接无效", 404);
  const order = meals.findShare(source, code);
  if (!order) fail("找不到这张带饭卡", 404);
  return order;
}

function publicParty(source, code) {
  if (typeof code !== "string" || !code || code.length > 128) fail("聚会房间链接无效", 404);
  const room = games.findShare(source, code);
  if (!room) fail("找不到这个游戏房间", 404);
  return room;
}

const isOpenOrder = o => o.phase === "open" && o.deadline > Date.now();

function reply(res, status, obj, token) {
  const headers = {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff"
  };
  if (token) {
    headers["Set-Cookie"] = "tongyan=" + token + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=15552000";
  }
  res.writeHead(status, headers);
  res.end(JSON.stringify(obj));
}

async function payload(req) {
  if (!(req.headers["content-type"] || "").toLowerCase().startsWith("application/json")) {
    fail("请求需要 JSON 格式", 415);
  }
  if (req.headers.origin && req.headers.origin !== "http://" + req.headers.host) {
    fail("此操作只能在同檐页面内完成", 403);
  }
  const chunks = [];
  let size = 0;
  for await (const chunk of req) {
    size += chunk.length;
    if (size > 131072) fail("本次提交内容过长", 413);
    chunks.push(chunk);
  }
  let val;
  try {
    val = JSON.parse(Buffer.concat(chunks).toString("utf8") || "{}");
  } catch {
    fail("提交内容无法读取");
  }
  if (!val || typeof val !== "object" || Array.isArray(val)) fail("提交格式有误");
  return val;
}

function post(req, url, p) {
  const next = structuredClone(db);
  const current = existing(req, next);
  const actor = identity(current, next);
  let result = {};
  let token;

  if (url === "/api/setup") {
    if (!hasKey(p.key)) fail("请使用电脑启动窗口里显示的房主入口", 403);
    const auth = useSession(req, next);
    token = auth.token;
    if (!next.room) {
      const name = readText(p.name, "昵称", 16);
      const roomName = readText(p.roomName, "寝室名", 30);
      next.room = { name: roomName, ownerId: auth.session.id };
      next.members.push({ id: auth.session.id, name });
      next.chores.rotation = [auth.session.id];
      next.merit[auth.session.id] = 20;
      next.shields[auth.session.id] = 0;
    }
    auth.session.memberId = next.room.ownerId;
    auth.session.partyRoomId = null;
  } else if (url === "/api/invites") {
    if (actor?.kind !== "member") fail("仅寝室成员可邀请室友", 403);
    if (next.members.length >= 6) fail("寝室已满 6 人", 409);
    const code = random();
    const expires = Date.now() + 24 * hour;
    next.invites = next.invites.filter(i => !i.used && i.expires > Date.now()).slice(-31);
    next.invites.push({ hash: digest(code), expires, used: false });
    result = { code, expires };
  } else if (url === "/api/join") {
    if (actor?.kind === "member") fail("你已经是这个寝室的成员", 409);
    const invite = inviteRecord(next, p.code);
    const name = readText(p.name, "昵称", 16);
    if (next.members.length >= 6) fail("寝室已满 6 人", 409);
    if (next.members.some(m => m.name === name)) fail("已有室友使用这个昵称，请换一个", 409);
    const auth = useSession(req, next);
    token = auth.token;
    next.members.push({ id: auth.session.id, name });
    if (!next.chores.rotation.includes(auth.session.id)) next.chores.rotation.push(auth.session.id);
    next.merit[auth.session.id] = Number(next.merit[auth.session.id] || 0) + 20;
    next.shields[auth.session.id] = Number(next.shields[auth.session.id] || 0);
    auth.session.memberId = auth.session.id;
    auth.session.partyRoomId = null;
    invite.used = true;
  } else if (url === "/api/guest" || url === "/api/activate") {
    const order = publicCard(next, p.code);
    if (actor?.kind === "member") {
      if (!meals.view(next, actor).some(o => o.id === order.id)) fail("本次带饭已截止", 410);
      return { result: { id: order.id } };
    }
    const known = current?.grants?.includes(order.id);
    if (!known && !isOpenOrder(order)) fail("这张带饭卡已截止", 410);
    if (!known && url === "/api/activate") fail("请填写本次点单昵称", 401);
    const auth = useSession(req, next);
    token = auth.token;
    if (!known) {
      const name = readText(p.name, "昵称", 16);
      const taken = next.members.some(m => m.name === name) ||
        Object.values(next.sessions).some(
          s => s.id !== auth.session.id && !s.memberId && (s.cardNames?.[order.id] || s.name) === name && (s.grants || []).includes(order.id)
        );
      if (taken) fail("这个昵称已被室友或本单访客使用，请换一个", 409);
      auth.session.name = name;
      auth.session.cardNames ??= {};
      auth.session.cardNames[order.id] = name;
      auth.session.grants ??= [];
      auth.session.grants.push(order.id);
    }
    auth.session.orderId = order.id;
    auth.session.partyRoomId = null;
    result = { id: order.id };
  } else if (url === "/api/party-guest" || url === "/api/party-activate") {
    const gRoom = publicParty(next, p.code);
    if (actor?.kind === "member") {
      return { result: { id: gRoom.id, type: gRoom.type } };
    }
    const known = current?.partyGrants?.includes(gRoom.id);
    if (!known && gRoom.status === "ended") fail("这场聚会游戏已结束", 410);
    if (!known && url === "/api/party-activate") fail("请填写加入本局游戏的昵称", 401);
    const auth = useSession(req, next);
    token = auth.token;
    if (!known) {
      const name = readText(p.name, "昵称", 16);
      const taken = next.members.some(m => m.name === name) ||
        gRoom.players.some(pl => pl.name === name && pl.id !== auth.session.id);
      if (taken) fail("这个昵称已在房间里使用，请换一个", 409);
      auth.session.name = name;
      auth.session.partyNames ??= {};
      auth.session.partyNames[gRoom.id] = name;
      auth.session.partyGrants ??= [];
      auth.session.partyGrants.push(gRoom.id);
    }
    auth.session.partyRoomId = gRoom.id;
    result = { id: gRoom.id, type: gRoom.type };
  } else if (url === "/api/command") {
    if (!actor) fail("请从寝室邀请或活动链接进入", 401);
    const { op, args, requestId } = p;
    if (
      typeof requestId !== "string" ||
      !/^[A-Za-z0-9_-]{8,100}$/.test(requestId) ||
      typeof op !== "string" ||
      !args || typeof args !== "object" || Array.isArray(args)
    ) {
      fail("操作参数有误");
    }
    const scope = actor.id + "|" + actor.kind + "|" + (actor.orderId || actor.partyRoomId || "");
    const digestArgs = digest(JSON.stringify([op, args]));
    const prev = next.receipts.find(r => r.scope === scope && r.key === requestId);
    if (prev) {
      if (prev.digest !== digestArgs) fail("请求编号已用于另一项操作，请刷新后再试", 409);
      return { result: prev.result };
    }
    if (op.startsWith("meal.")) {
      result = meals.command(next, actor, op, args) ?? {};
    } else if (op.startsWith("ledger.")) {
      result = ledger.command(next, actor, op, args) ?? {};
    } else if (/^(quiet|status|health|chore|remind|ac|item|notice)\./.test(op)) {
      result = community.command(next, actor, op, args) ?? {};
    } else if (/^(draw|game|merit)\./.test(op)) {
      result = games.command(next, actor, op, args) ?? {};
    } else {
      fail("没有此项操作", 404);
    }
    next.receipts.push({ scope, key: requestId, digest: digestArgs, result });
    next.receipts = next.receipts.slice(-1500);
  } else {
    fail("没有这个请求", 404);
  }

  commit(next);
  return { result, token };
}

const files = new Set([
  "index.html",
  "manifest.json",
  "base.css",
  "meal.css",
  "community.css",
  "access.css",
  "games.css",
  "app.js",
  "meals.js",
  "community.js",
  "games.js",
  "brand.svg"
]);

const types = {
  html: "text/html",
  json: "application/manifest+json",
  css: "text/css",
  js: "text/javascript",
  svg: "image/svg+xml"
};

const server = http.createServer(async (req, res) => {
  try {
    const url = new URL(req.url, "http://localhost").pathname;
    if (req.method === "GET") {
      if (url === "/api/health") return reply(res, 200, { ok: true });
      if (url === "/api/state") return reply(res, 200, view(req));
      const parts = /^\/api\/preview\/(card|invite|party)\/([a-zA-Z0-9_-]+)$/.exec(url);
      if (parts) {
        if (parts[1] === "invite") {
          inviteRecord(db, parts[2]);
          return reply(res, 200, { roomName: db.room.name });
        }
        if (parts[1] === "party") {
          const g = publicParty(db, parts[2]);
          return reply(res, 200, {
            id: g.id,
            title: g.title,
            type: g.type,
            hostName: g.hostName,
            status: g.status,
            playerCount: g.players.length
          });
        }
        const o = publicCard(db, parts[2]);
        return reply(res, 200, { title: o.title, ownerName: o.ownerName, deadline: o.deadline, open: isOpenOrder(o) });
      }
      const name = url === "/" ? "index.html" : url.slice(1);
      if (!files.has(name)) fail("找不到页面", 404);
      const data = fs.readFileSync(path.join(__dirname, "public", name));
      res.writeHead(200, {
        "Content-Type": types[name.split(".").pop()] + "; charset=utf-8",
        "Cache-Control": "no-cache",
        "X-Content-Type-Options": "nosniff",
        "Referrer-Policy": "no-referrer"
      });
      return res.end(data);
    }
    if (req.method !== "POST" || !url.startsWith("/api/")) fail("不支持的请求", 405);
    const p = await payload(req);
    const { result, token } = post(req, url, p);
    reply(res, 200, url === "/api/command" ? { result } : result, token);
  } catch (err) {
    const systemError = err.code && /^(EIO|ENOENT|EPERM|EACCES|ENOSPC|EROFS)$/.test(err.code);
    reply(res, systemError ? 500 : (err.status || 400), {
      error: systemError ? "暂时无法保存或读取数据，请检查服务窗口和磁盘" : err.message
    });
    if (systemError) console.error("无法读写试用文件：", err.code);
  }
});

server.on("error", error => {
  console.error(error.code === "EADDRINUSE" ? "端口已被占用，请关闭旧窗口或设置 PORT 后重试。" : error.message);
  process.exitCode = 1;
});

server.listen(port, host, () => {
  const bound = server.address().port;
  console.log("\n同檐 · 寝室协作与休闲聚会局域网版");
  console.log("房主入口（仅电脑本人使用）：\nhttp://127.0.0.1:" + bound + "/#setup/" + ownerKey);
  if (host !== "127.0.0.1") {
    for (const ip of ipList) console.log("同网地址：http://" + ip + ":" + bound + "/");
  }
  console.log("数据目录：" + folder + "\n保留这个窗口，按 Ctrl+C 停止服务。");
});
