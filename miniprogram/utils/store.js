"use strict";

const { defaultHealthAreas, defaultLadyRules } = require("./constants");
const logic = require("./logic");

const STORAGE_KEY = "tongyan_dorm_state_v1";

let memoryFallback = null;
let cachedState = null;

function readRawStorage() {
  if (typeof wx !== "undefined" && typeof wx.getStorageSync === "function") {
    try {
      const val = wx.getStorageSync(STORAGE_KEY);
      if (val && typeof val === "object") return val;
      if (typeof val === "string" && val) return JSON.parse(val);
    } catch (e) {
      return null;
    }
    return null;
  }
  return memoryFallback;
}

function writeRawStorage(state) {
  if (typeof wx !== "undefined" && typeof wx.setStorageSync === "function") {
    try {
      wx.setStorageSync(STORAGE_KEY, state);
    } catch (e) {
      // Ignore storage quota issues gracefully
    }
  } else {
    memoryFallback = clone(state);
  }
}

function clone(obj) {
  return JSON.parse(JSON.stringify(obj));
}

function emptyDormState() {
  const now = Date.now();
  return {
    version: 1,
    updatedAt: now,
    onboarded: false,
    darkMode: null, // null = follow system, true = dark, false = light
    dormName: "",
    activeMemberId: "",
    members: [],
    mealOrders: [],
    expenses: [],
    healthAreas: defaultHealthAreas(now),
    chores: {
      tasks: ["倒垃圾", "扫地拖地", "清理洗手台"],
      rotation: [],
      index: 0,
      logs: []
    },
    quietRule: {
      start: "23:30",
      end: "07:00",
      confirmedIds: [],
      lastRemindAt: 0
    },
    reminders: [],
    acVotes: [],
    sharedItems: [],
    notices: [],
    drawRounds: [],
    gameHistory: [],
    ladyRules: defaultLadyRules()
  };
}

function defaultSeedState() {
  const now = Date.now();
  const m1 = { id: "m-1", name: "小禾", statusId: "in_dorm", statusNote: "", merit: 40, shields: 1 };
  const m2 = { id: "m-2", name: "阿远", statusId: "canteen", statusNote: "", merit: 25, shields: 0 };
  const m3 = { id: "m-3", name: "陈晨", statusId: "library", statusNote: "", merit: 20, shields: 0 };
  const m4 = { id: "m-4", name: "小满", statusId: "headphones", statusNote: "", merit: 20, shields: 0 };
  const members = [m1, m2, m3, m4];
  return {
    version: 1,
    updatedAt: now,
    onboarded: true,
    darkMode: null, // null = follow system, true = dark, false = light
    dormName: "6栋402",
    activeMemberId: m1.id,
    members,
    mealOrders: [],
    expenses: [],
    healthAreas: defaultHealthAreas(now),
    chores: {
      tasks: ["倒垃圾", "扫地拖地", "清理洗手台"],
      rotation: members.map((m) => m.id),
      index: 0,
      logs: []
    },
    quietRule: {
      start: "23:30",
      end: "07:00",
      confirmedIds: [m1.id, m2.id],
      lastRemindAt: 0
    },
    reminders: [],
    acVotes: [],
    sharedItems: [
      { id: "item-1", name: "大功率吹风机", note: "靠门桌角", ownerId: m1.id, ownerName: m1.name, borrowerId: null, borrowerName: "" },
      { id: "item-2", name: "十字螺丝刀/工具盒", note: "阳台柜子", ownerId: m2.id, ownerName: m2.name, borrowerId: null, borrowerName: "" }
    ],
    notices: [],
    drawRounds: [],
    gameHistory: [],
    ladyRules: defaultLadyRules()
  };
}

function normalizeState(raw) {
  if (!raw || typeof raw !== "object" || !Array.isArray(raw.members) || raw.members.length === 0) {
    const empty = emptyDormState();
    if (raw && (raw.darkMode === true || raw.darkMode === false)) {
      empty.darkMode = raw.darkMode;
    }
    return empty;
  }
  const base = emptyDormState();
  const merged = Object.assign({}, base, raw);
  merged.onboarded = true;
  if (!merged.members.some((m) => m.id === merged.activeMemberId)) {
    merged.activeMemberId = merged.members[0].id;
  }
  if (!Array.isArray(merged.healthAreas) || merged.healthAreas.length === 0) {
    merged.healthAreas = defaultHealthAreas();
  }
  if (!merged.ladyRules || typeof merged.ladyRules !== "object") {
    merged.ladyRules = defaultLadyRules();
  }
  if (!merged.chores || typeof merged.chores !== "object") {
    merged.chores = base.chores;
  }
  if (!merged.quietRule || typeof merged.quietRule !== "object") {
    merged.quietRule = base.quietRule;
  }
  return merged;
}

function getState() {
  if (!cachedState) {
    cachedState = normalizeState(readRawStorage());
  }
  return cachedState;
}

function isOnboarded() {
  const st = getState();
  return Boolean(st.onboarded && Array.isArray(st.members) && st.members.length > 0);
}

function resetToEmpty() {
  const empty = emptyDormState();
  empty.darkMode = cachedState ? cachedState.darkMode : null;
  cachedState = empty;
  writeRawStorage(empty);
  return empty;
}

function persist(next) {
  const stamped = Object.assign({}, next, { updatedAt: Date.now() });
  cachedState = stamped;
  writeRawStorage(stamped);
  return stamped;
}

function update(fn) {
  const cur = clone(getState());
  const next = fn(cur) || cur;
  return persist(next);
}

function resetToSeed() {
  return persist(defaultSeedState());
}

function setupDorm(dormName, leaderName, extraNames) {
  const cleanDorm = String(dormName || "").trim().slice(0, 24);
  if (!cleanDorm) return { ok: false, error: "请填写寝室名称" };
  const cleanLeader = String(leaderName || "").trim().slice(0, 12);
  if (!cleanLeader) return { ok: false, error: "请填写室长昵称" };

  const seen = new Set([cleanLeader]);
  const extras = [];
  const rawExtras = Array.isArray(extraNames) ? extraNames : [];
  for (let i = 0; i < rawExtras.length; i++) {
    const clean = String(rawExtras[i] || "").trim().slice(0, 12);
    if (!clean) continue;
    if (seen.has(clean)) return { ok: false, error: `室友昵称「${clean}」重复了，请修改` };
    seen.add(clean);
    extras.push(clean);
  }
  if (1 + extras.length > 6) {
    return { ok: false, error: "小程序寝室最多支持 6 位成员" };
  }

  const now = Date.now();
  const leader = {
    id: logic.newId("m"),
    name: cleanLeader,
    statusId: "in_dorm",
    statusNote: "",
    merit: 20,
    shields: 0
  };
  const members = [leader].concat(
    extras.map((name) => ({
      id: logic.newId("m"),
      name,
      statusId: "in_dorm",
      statusNote: "",
      merit: 20,
      shields: 0
    }))
  );
  const state = persist({
    version: 1,
    updatedAt: now,
    onboarded: true,
    darkMode: getState().darkMode,
    dormName: cleanDorm,
    activeMemberId: leader.id,
    members,
    mealOrders: [],
    expenses: [],
    healthAreas: defaultHealthAreas(now),
    chores: { tasks: ["倒垃圾", "扫地拖地", "清理洗手台"], rotation: members.map((m) => m.id), index: 0, logs: [] },
    quietRule: { start: "23:30", end: "07:00", confirmedIds: [leader.id], lastRemindAt: 0 },
    reminders: [],
    acVotes: [],
    sharedItems: [],
    notices: [],
    drawRounds: [],
    gameHistory: [],
    ladyRules: defaultLadyRules()
  });
  return { ok: true, state };
}

function resetBlankDorm(dormName, myName, extraNames) {
  const res = setupDorm(
    String(dormName || "我的寝室").trim() || "我的寝室",
    String(myName || "我").trim() || "我",
    extraNames
  );
  return res.ok ? res.state : getState();
}

function exportJson() {
  return JSON.stringify(getState());
}

function importJson(rawText) {
  try {
    const clean = String(rawText || "").trim();
    const payload = clean.startsWith("TONGYAN:") ? clean.slice("TONGYAN:".length).trim() : clean;
    const parsed = JSON.parse(payload);
    if (!parsed || !Array.isArray(parsed.members) || parsed.members.length === 0) {
      return { ok: false, error: "寝室数据为空或格式无效" };
    }
    const curActive = getState().activeMemberId;
    const normalized = normalizeState(parsed);
    const keepActive = normalized.members.find((m) => m.id === curActive);
    normalized.activeMemberId = keepActive ? keepActive.id : normalized.members[0].id;
    normalized.onboarded = true;
    persist(normalized);
    return { ok: true, state: normalized };
  } catch (e) {
    return { ok: false, error: "数据解析失败，请检查是否完整复制" };
  }
}

// ===== Theme & Room Members =====

function toggleDarkMode() {
  return update((st) => {
    st.darkMode = st.darkMode === true ? false : true;
    return st;
  });
}

function setDarkMode(val) {
  return update((st) => {
    st.darkMode = val;
    return st;
  });
}

function renameDorm(name) {
  const clean = String(name || "").trim().slice(0, 24);
  if (!clean) return "请输入寝室名称";
  update((st) => {
    st.dormName = clean;
    return st;
  });
  return null;
}

function addMember(name) {
  const clean = String(name || "").trim().slice(0, 12);
  if (!clean) return "请输入室友昵称";
  const cur = getState();
  if (cur.members.length >= 6) return "寝室最多支持 6 位成员";
  if (cur.members.some((m) => m.name === clean)) return "这个昵称已经存在";
  const added = { id: logic.newId("m"), name: clean, statusId: "in_dorm", statusNote: "", merit: 20, shields: 0 };
  update((st) => {
    st.members.push(added);
    st.chores.rotation.push(added.id);
    return st;
  });
  return null;
}

function removeMember(memberId) {
  const cur = getState();
  if (cur.members.length <= 1) return "寝室至少保留 1 位成员";
  update((st) => {
    st.members = st.members.filter((m) => m.id !== memberId);
    st.chores.rotation = st.chores.rotation.filter((id) => id !== memberId);
    if (st.activeMemberId === memberId && st.members.length > 0) {
      st.activeMemberId = st.members[0].id;
    }
    return st;
  });
  return null;
}

function switchActiveMember(memberId) {
  return update((st) => {
    if (st.members.some((m) => m.id === memberId)) {
      st.activeMemberId = memberId;
    }
    return st;
  });
}

function setMyStatus(statusId, note) {
  return update((st) => {
    const cleanNote = note !== undefined ? String(note).trim().slice(0, 20) : undefined;
    st.members = st.members.map((m) => {
      if (m.id !== st.activeMemberId) return m;
      return Object.assign({}, m, {
        statusId,
        statusNote: cleanNote !== undefined ? cleanNote : m.statusNote
      });
    });
    return st;
  });
}

// ===== Meals =====

function createMealOrder(title, deadlineLabel) {
  const st = getState();
  const me = st.members.find((m) => m.id === st.activeMemberId) || st.members[0];
  const order = {
    id: logic.newId("meal"),
    title: String(title || "").trim().slice(0, 32),
    ownerId: me.id,
    ownerName: me.name,
    deadlineLabel: String(deadlineLabel || "").trim().slice(0, 20) || "20 分钟后",
    phase: "open",
    discountCents: 0,
    deliveryCents: 0,
    totalCents: 0,
    items: [],
    createdAt: Date.now()
  };
  update((cur) => {
    cur.mealOrders.unshift(order);
    return cur;
  });
  return order;
}

function upsertMealDish(orderId, memberId, dish, note) {
  return update((st) => {
    const member = st.members.find((m) => m.id === memberId);
    if (!member) return st;
    st.mealOrders = st.mealOrders.map((o) => {
      if (o.id !== orderId || o.phase !== "open") return o;
      const newItem = {
        memberId: member.id,
        memberName: member.name,
        dish: String(dish || "").trim().slice(0, 32),
        note: String(note || "").trim().slice(0, 40),
        bought: true,
        goodsCents: 0,
        discountCents: 0,
        deliveryCents: 0,
        finalCents: 0,
        payment: "self"
      };
      const exists = o.items.some((it) => it.memberId === memberId);
      o.items = exists
        ? o.items.map((it) => (it.memberId === memberId ? newItem : it))
        : o.items.concat([newItem]);
      return o;
    });
    return st;
  });
}

function closeMealOrder(orderId) {
  return update((st) => {
    st.mealOrders = st.mealOrders.map((o) => (o.id === orderId && o.phase === "open" ? Object.assign({}, o, { phase: "buying" }) : o));
    return st;
  });
}

function billMealOrder(orderId, itemGoods, discountCents, deliveryCents) {
  return update((st) => {
    let ownerBonusId = null;
    st.mealOrders = st.mealOrders.map((o) => {
      if (o.id !== orderId) return o;
      const goodsList = o.items.map((it) => Math.max(0, Math.floor(Number(itemGoods[it.memberId]) || 0)));
      const sumGoods = goodsList.reduce((acc, g) => acc + g, 0);
      const safeDiscount = Math.max(0, Math.min(sumGoods, Math.floor(Number(discountCents) || 0)));
      const safeDelivery = sumGoods > 0 ? Math.max(0, Math.floor(Number(deliveryCents) || 0)) : 0;
      const discShares = logic.allocateProportionally(goodsList, safeDiscount);
      const delivShares = logic.allocateProportionally(goodsList, safeDelivery);
      const billedItems = o.items.map((it, idx) => {
        const g = goodsList[idx];
        const fin = g > 0 ? g - discShares[idx] + delivShares[idx] : 0;
        return Object.assign({}, it, {
          bought: g > 0,
          goodsCents: g,
          discountCents: discShares[idx],
          deliveryCents: delivShares[idx],
          finalCents: fin,
          payment: fin > 0 && it.memberId !== o.ownerId ? "due" : "self"
        });
      });
      if (sumGoods > 0) ownerBonusId = o.ownerId;
      return Object.assign({}, o, {
        phase: "billed",
        discountCents: safeDiscount,
        deliveryCents: safeDelivery,
        totalCents: sumGoods - safeDiscount + safeDelivery,
        items: billedItems
      });
    });
    if (ownerBonusId) {
      st.members = st.members.map((m) => (m.id === ownerBonusId ? Object.assign({}, m, { merit: m.merit + 5 }) : m));
    }
    return st;
  });
}

function updateMealPayment(orderId, memberId, nextStatus) {
  return update((st) => {
    st.mealOrders = st.mealOrders.map((o) => {
      if (o.id !== orderId) return o;
      o.items = o.items.map((it) => (it.memberId === memberId ? Object.assign({}, it, { payment: nextStatus }) : it));
      return o;
    });
    return st;
  });
}

// ===== Shared AA Expenses =====

function addExpense(title, category, totalCents, payerId, participantIds, note) {
  return update((st) => {
    const payer = st.members.find((m) => m.id === payerId);
    if (!payer) return st;
    const uniqueIds = Array.from(new Set(participantIds)).filter((id) => st.members.some((m) => m.id === id));
    if (uniqueIds.length === 0 || totalCents <= 0) return st;
    const parts = logic.equalSplit(totalCents, uniqueIds.length);
    const shares = uniqueIds.map((id, idx) => {
      const m = st.members.find((x) => x.id === id);
      return {
        memberId: id,
        memberName: m.name,
        cents: parts[idx],
        status: id === payerId || parts[idx] === 0 ? "self" : "due"
      };
    });
    st.expenses.unshift({
      id: logic.newId("exp"),
      title: String(title || "").trim().slice(0, 36),
      category: category || "水电费",
      payerId: payer.id,
      payerName: payer.name,
      totalCents,
      note: String(note || "").trim().slice(0, 60),
      shares,
      createdAt: Date.now()
    });
    return st;
  });
}

function updateExpenseShare(expenseId, memberId, nextStatus) {
  return update((st) => {
    st.expenses = st.expenses.map((e) => {
      if (e.id !== expenseId) return e;
      e.shares = e.shares.map((s) => (s.memberId === memberId ? Object.assign({}, s, { status: nextStatus }) : s));
      return e;
    });
    return st;
  });
}

function deleteExpense(expenseId) {
  return update((st) => {
    st.expenses = st.expenses.filter((e) => e.id !== expenseId);
    return st;
  });
}

// ===== Community: Health, Chores, Quiet, Reminders, AC, Items, Notices =====

function reportHealthLow(areaId) {
  return update((st) => {
    st.healthAreas = st.healthAreas.map((a) =>
      a.id === areaId ? Object.assign({}, a, { penalty: Math.min(100, (a.penalty || 0) + 35) }) : a
    );
    return st;
  });
}

function cleanHealthArea(areaId) {
  const st = getState();
  const me = st.members.find((m) => m.id === st.activeMemberId);
  const area = st.healthAreas.find((a) => a.id === areaId);
  if (!me || !area) return 0;
  const earned = logic.computeHealthHp(area) <= 85 ? area.merit : 0;
  update((cur) => {
    cur.healthAreas = cur.healthAreas.map((a) =>
      a.id === areaId ? Object.assign({}, a, { updatedAt: Date.now(), penalty: 0, lastByName: me.name }) : a
    );
    if (earned > 0) {
      cur.members = cur.members.map((m) => (m.id === me.id ? Object.assign({}, m, { merit: m.merit + earned }) : m));
    }
    return cur;
  });
  return earned;
}

function completeChore() {
  const st = getState();
  const me = st.members.find((m) => m.id === st.activeMemberId);
  if (!me) return 0;
  const rot = st.chores.rotation && st.chores.rotation.length ? st.chores.rotation : st.members.map((m) => m.id);
  const curIdx = ((st.chores.index % rot.length) + rot.length) % rot.length;
  const assignedId = rot[curIdx];
  const assigned = st.members.find((m) => m.id === assignedId);
  const earned = me.id !== assignedId ? 20 : 15;
  const log = {
    id: logic.newId("chore"),
    byName: me.name,
    helpedName: me.id !== assignedId ? (assigned ? assigned.name : "") : "",
    at: Date.now()
  };
  update((cur) => {
    cur.chores.rotation = rot;
    cur.chores.index = (curIdx + 1) % rot.length;
    cur.chores.logs = [log].concat(cur.chores.logs || []).slice(0, 15);
    cur.members = cur.members.map((m) => (m.id === me.id ? Object.assign({}, m, { merit: m.merit + earned }) : m));
    return cur;
  });
  return earned;
}

function swapChoreWith(targetId) {
  return update((st) => {
    const rot = st.chores.rotation && st.chores.rotation.length ? [...st.chores.rotation] : st.members.map((m) => m.id);
    const i = rot.indexOf(st.activeMemberId);
    const j = rot.indexOf(targetId);
    if (i < 0 || j < 0 || i === j) return st;
    const tmp = rot[i];
    rot[i] = rot[j];
    rot[j] = tmp;
    st.chores.rotation = rot;
    return st;
  });
}

function saveQuietRule(start, end) {
  return update((st) => {
    st.quietRule = {
      start: String(start || "23:30").trim(),
      end: String(end || "07:00").trim(),
      confirmedIds: [st.activeMemberId],
      lastRemindAt: st.quietRule.lastRemindAt || 0
    };
    return st;
  });
}

function confirmQuietRule() {
  return update((st) => {
    const set = new Set(st.quietRule.confirmedIds || []);
    set.add(st.activeMemberId);
    st.quietRule.confirmedIds = Array.from(set);
    return st;
  });
}

function sendSoftReminder(tpl) {
  return update((st) => {
    const item = {
      id: logic.newId("rem"),
      templateId: tpl.id,
      icon: tpl.icon,
      title: tpl.title,
      text: tpl.text,
      at: Date.now()
    };
    st.reminders = [item].concat(st.reminders || []).slice(0, 8);
    return st;
  });
}

function dismissLatestReminder() {
  return update((st) => {
    st.reminders = (st.reminders || []).slice(1);
    return st;
  });
}

function voteAc(minTemp, maxTemp) {
  return update((st) => {
    const me = st.members.find((m) => m.id === st.activeMemberId);
    if (!me) return st;
    st.acVotes = (st.acVotes || []).filter((v) => v.memberId !== me.id).concat([
      { memberId: me.id, memberName: me.name, minTemp, maxTemp }
    ]);
    return st;
  });
}

function clearAcVotes() {
  return update((st) => {
    st.acVotes = [];
    return st;
  });
}

function addSharedItem(name, note) {
  return update((st) => {
    const me = st.members.find((m) => m.id === st.activeMemberId);
    if (!me) return st;
    st.sharedItems.unshift({
      id: logic.newId("item"),
      name: String(name || "").trim().slice(0, 24),
      note: String(note || "").trim().slice(0, 36),
      ownerId: me.id,
      ownerName: me.name,
      borrowerId: null,
      borrowerName: ""
    });
    return st;
  });
}

function toggleBorrowItem(itemId) {
  return update((st) => {
    const me = st.members.find((m) => m.id === st.activeMemberId);
    if (!me) return st;
    st.sharedItems = st.sharedItems.map((it) => {
      if (it.id !== itemId) return it;
      if (!it.borrowerId) return Object.assign({}, it, { borrowerId: me.id, borrowerName: me.name });
      return Object.assign({}, it, { borrowerId: null, borrowerName: "" });
    });
    return st;
  });
}

function removeSharedItem(itemId) {
  return update((st) => {
    st.sharedItems = st.sharedItems.filter((it) => it.id !== itemId);
    return st;
  });
}

function addNotice(text) {
  return update((st) => {
    const me = st.members.find((m) => m.id === st.activeMemberId);
    if (!me) return st;
    st.notices = [
      { id: logic.newId("ntc"), text: String(text || "").trim().slice(0, 80), authorName: me.name, at: Date.now() }
    ].concat(st.notices || []).slice(0, 8);
    return st;
  });
}

function removeNotice(id) {
  return update((st) => {
    st.notices = st.notices.filter((n) => n.id !== id);
    return st;
  });
}

// ===== Merit, Shields & 「天选打工人」 Fair Draw =====

function buyShield() {
  const st = getState();
  const me = st.members.find((m) => m.id === st.activeMemberId);
  if (!me) return "未找到当前成员";
  if (me.merit < logic.SHIELD_COST) return `功德分不足（需 ${logic.SHIELD_COST} 分）`;
  update((cur) => {
    cur.members = cur.members.map((m) =>
      m.id === me.id ? Object.assign({}, m, { merit: m.merit - logic.SHIELD_COST, shields: m.shields + 1 }) : m
    );
    return cur;
  });
  return null;
}

function runFairDraw(activityName, count, fairMode, entrantIds, excuses) {
  const st = getState();
  const valid = Array.from(new Set(entrantIds)).filter((id) => st.members.some((m) => m.id === id));
  const need = Math.max(2, count);
  if (valid.length < need) {
    return { ok: false, error: `至少需要 ${need} 位候选室友` };
  }
  const weights = logic.computeFairWeights(valid, st.drawRounds, fairMode);
  const winners = logic.weightedSample(valid, weights, Math.max(1, Math.min(count, valid.length)));
  const me = st.members.find((m) => m.id === st.activeMemberId);
  const taskStatuses = {};
  winners.forEach((w) => {
    taskStatuses[w] = "offered";
  });
  const round = {
    id: logic.newId("draw"),
    name: String(activityName || "").trim().slice(0, 36),
    fairMode: !!fairMode,
    count: winners.length,
    rewardMerit: 20,
    creatorName: me ? me.name : "室友",
    entrantIds: valid,
    excuses: excuses || {},
    winnerIds: winners,
    taskStatuses,
    shieldLogs: [],
    drawnAt: Date.now()
  };
  update((cur) => {
    cur.drawRounds = [round].concat(cur.drawRounds || []).slice(0, 20);
    return cur;
  });
  return { ok: true, round };
}

function useShieldOnDraw(roundId, winnerId) {
  const st = getState();
  const round = (st.drawRounds || []).find((r) => r.id === roundId);
  if (!round) return "找不到抽签记录";
  const member = st.members.find((m) => m.id === winnerId);
  if (!member) return "找不到成员";
  if (member.shields < 1) return `${member.name} 当前没有免死金牌`;
  const remaining = round.entrantIds.filter((id) => !round.winnerIds.includes(id));
  if (remaining.length === 0) return "没有其他候选室友可供替补";

  const weights = logic.computeFairWeights(remaining, st.drawRounds, round.fairMode);
  const replacement = logic.weightedSample(remaining, weights, 1)[0];
  const repMember = st.members.find((m) => m.id === replacement);
  const log = {
    byName: member.name,
    replacementName: repMember ? repMember.name : "室友",
    at: Date.now()
  };
  update((cur) => {
    cur.members = cur.members.map((m) => (m.id === member.id ? Object.assign({}, m, { shields: m.shields - 1 }) : m));
    cur.drawRounds = cur.drawRounds.map((r) => {
      if (r.id !== roundId) return r;
      const nextWinners = r.winnerIds.filter((id) => id !== winnerId).concat([replacement]);
      const nextTasks = Object.assign({}, r.taskStatuses);
      delete nextTasks[winnerId];
      nextTasks[replacement] = "offered";
      return Object.assign({}, r, {
        winnerIds: nextWinners,
        taskStatuses: nextTasks,
        shieldLogs: (r.shieldLogs || []).concat([log])
      });
    });
    return cur;
  });
  return null;
}

function updateDrawTask(roundId, winnerId, nextStatus) {
  let earned = 0;
  update((cur) => {
    const round = (cur.drawRounds || []).find((r) => r.id === roundId);
    if (!round) return cur;
    const prev = round.taskStatuses[winnerId] || "offered";
    if (nextStatus === "done" && prev !== "done") {
      earned = round.rewardMerit || 20;
    }
    cur.drawRounds = cur.drawRounds.map((r) => {
      if (r.id !== roundId) return r;
      const nextTasks = Object.assign({}, r.taskStatuses, { [winnerId]: nextStatus });
      return Object.assign({}, r, { taskStatuses: nextTasks });
    });
    if (earned > 0) {
      cur.members = cur.members.map((m) => (m.id === winnerId ? Object.assign({}, m, { merit: m.merit + earned }) : m));
    }
    return cur;
  });
  return earned;
}

function saveLadyRule(rank, title, desc) {
  return update((st) => {
    st.ladyRules[rank] = {
      rank,
      title: String(title || "").trim().slice(0, 16),
      desc: String(desc || "").trim().slice(0, 80)
    };
    return st;
  });
}

function recordGame(gameName, summary) {
  return update((st) => {
    st.gameHistory = [
      { id: logic.newId("gm"), gameName, summary, at: Date.now() }
    ].concat(st.gameHistory || []).slice(0, 20);
    st.members = st.members.map((m) => (m.id === st.activeMemberId ? Object.assign({}, m, { merit: m.merit + 5 }) : m));
    return st;
  });
}

module.exports = {
  getState,
  isOnboarded,
  setupDorm,
  resetToEmpty,
  resetToSeed,
  resetBlankDorm,
  exportJson,
  importJson,
  toggleDarkMode,
  setDarkMode,
  renameDorm,
  addMember,
  removeMember,
  switchActiveMember,
  setMyStatus,
  createMealOrder,
  upsertMealDish,
  closeMealOrder,
  billMealOrder,
  updateMealPayment,
  addExpense,
  updateExpenseShare,
  deleteExpense,
  reportHealthLow,
  cleanHealthArea,
  completeChore,
  swapChoreWith,
  saveQuietRule,
  confirmQuietRule,
  sendSoftReminder,
  dismissLatestReminder,
  voteAc,
  clearAcVotes,
  addSharedItem,
  toggleBorrowItem,
  removeSharedItem,
  addNotice,
  removeNotice,
  buyShield,
  runFairDraw,
  useShieldOnDraw,
  updateDrawTask,
  saveLadyRule,
  recordGame
};
