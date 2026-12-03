"use strict";

const { randomUUID } = require("node:crypto");

const CATEGORIES = ["水电费", "日用耗材", "聚餐酒水", "网费/桶装水", "其他AA"];

function reject(message, status = 400) {
  throw Object.assign(new Error(message), { status });
}

function readText(value, max, label, optional = false) {
  if (value == null && optional) return "";
  if (typeof value !== "string") reject("请填写" + label);
  const trimmed = value.trim();
  if ((!trimmed && !optional) || [...trimmed].length > max) {
    reject(label + "请填写 " + (optional ? "0" : "1") + " 至 " + max + " 个字");
  }
  return trimmed;
}

function readCents(value, label) {
  if (!Number.isSafeInteger(value) || value <= 0 || value > 99999999) {
    reject(label + "须为大于 0 的有效金额");
  }
  return value;
}

function equalSplit(totalCents, count) {
  const base = Math.floor(totalCents / count);
  const rem = totalCents - base * count;
  return Array.from({ length: count }, (_, idx) => base + (idx < rem ? 1 : 0));
}

function simplifyDebts(db) {
  const memberMap = new Map(db.members.map(m => [m.id, m.name]));
  const balances = new Map(db.members.map(m => [m.id, 0]));

  for (const exp of db.expenses || []) {
    if (exp.cancelled) continue;
    for (const share of exp.shares || []) {
      if (share.status === "done" || share.status === "self" || !share.cents) continue;
      if (balances.has(exp.payerId) && balances.has(share.memberId)) {
        balances.set(exp.payerId, balances.get(exp.payerId) + share.cents);
        balances.set(share.memberId, balances.get(share.memberId) - share.cents);
      }
    }
  }

  for (const order of db.orders || []) {
    if (order.phase !== "billed") continue;
    for (const row of order.rows || []) {
      if (row.withdrawn || !row.bought || !row.amount) continue;
      if (row.payment === "done" || row.payment === "self") continue;
      if (balances.has(order.ownerId) && balances.has(row.memberId)) {
        balances.set(order.ownerId, balances.get(order.ownerId) + row.amount);
        balances.set(row.memberId, balances.get(row.memberId) - row.amount);
      }
    }
  }

  const debtors = [];
  const creditors = [];
  for (const [id, net] of balances.entries()) {
    if (net < 0) debtors.push({ id, name: memberMap.get(id), amount: -net });
    else if (net > 0) creditors.push({ id, name: memberMap.get(id), amount: net });
  }
  debtors.sort((a, b) => b.amount - a.amount);
  creditors.sort((a, b) => b.amount - a.amount);

  const transfers = [];
  let i = 0;
  let j = 0;
  while (i < debtors.length && j < creditors.length) {
    const pay = Math.min(debtors[i].amount, creditors[j].amount);
    if (pay > 0) {
      transfers.push({
        fromId: debtors[i].id,
        fromName: debtors[i].name,
        toId: creditors[j].id,
        toName: creditors[j].name,
        cents: pay
      });
    }
    debtors[i].amount -= pay;
    creditors[j].amount -= pay;
    if (debtors[i].amount === 0) i++;
    if (creditors[j].amount === 0) j++;
  }

  const netObj = {};
  for (const [id, val] of balances.entries()) netObj[id] = val;
  return { transfers, net: netObj };
}

function view(db, actor) {
  if (!actor || actor.kind !== "member") return { expenses: [], simplified: [], net: {} };
  const expenses = [...(db.expenses || [])]
    .filter(e => !e.cancelled)
    .reverse()
    .map(e => {
      const settled = e.shares.every(s => s.status === "self" || s.status === "done");
      return {
        ...e,
        isPayer: e.payerId === actor.id,
        settled,
        shares: e.shares.map(s => ({ ...s }))
      };
    });
  const { transfers, net } = simplifyDebts(db);
  return { expenses, simplified: transfers, net };
}

function createExpense(db, actor, args) {
  const title = readText(args.title, 40, "支出名称");
  const category = CATEGORIES.includes(args.category) ? args.category : "其他AA";
  const note = readText(args.note, 80, "备注", true);
  const totalCents = readCents(args.totalCents, "总金额");
  const payerId = typeof args.payerId === "string" && db.members.some(m => m.id === args.payerId)
    ? args.payerId
    : actor.id;
  const payer = db.members.find(m => m.id === payerId);

  const participantIds = Array.isArray(args.participants)
    ? [...new Set(args.participants.filter(id => db.members.some(m => m.id === id)))]
    : [];
  if (!participantIds.length) reject("至少选择一位参与分摊的室友");

  let shares;
  if (args.splitType === "custom" && Array.isArray(args.customShares)) {
    const map = new Map();
    for (const item of args.customShares) {
      if (!item || typeof item.memberId !== "string" || !Number.isSafeInteger(item.cents) || item.cents < 0) {
        reject("自定义分摊金额格式无效");
      }
      map.set(item.memberId, item.cents);
    }
    shares = participantIds.map(id => {
      const m = db.members.find(x => x.id === id);
      const val = map.get(id) ?? 0;
      return {
        memberId: id,
        name: m.name,
        cents: val,
        status: !val || id === payerId ? "self" : "due"
      };
    });
    const sum = shares.reduce((acc, s) => acc + s.cents, 0);
    if (sum !== totalCents) reject("各人分摊金额之和须等于总金额");
  } else {
    const parts = equalSplit(totalCents, participantIds.length);
    shares = participantIds.map((id, idx) => {
      const m = db.members.find(x => x.id === id);
      const val = parts[idx];
      return {
        memberId: id,
        name: m.name,
        cents: val,
        status: !val || id === payerId ? "self" : "due"
      };
    });
  }

  const record = {
    id: randomUUID(),
    title,
    category,
    note,
    payerId,
    payerName: payer.name,
    creatorId: actor.id,
    totalCents,
    splitType: args.splitType === "custom" ? "custom" : "equal",
    shares,
    created: Date.now(),
    cancelled: false
  };
  db.expenses.push(record);
  return { id: record.id };
}

function command(db, actor, op, args = {}) {
  if (!actor || actor.kind !== "member") reject("仅寝室成员可操作公共账本", 403);
  if (op === "ledger.create") return createExpense(db, actor, args);

  const exp = (db.expenses || []).find(e => e.id === args.id && !e.cancelled);
  if (!exp) reject("找不到这笔公共支出", 404);

  if (op === "ledger.sent") {
    const share = exp.shares.find(s => s.memberId === actor.id);
    if (!share || !["due", "sent", "done"].includes(share.status)) reject("没有需要你标记转账的分摊项", 409);
    if (share.status === "due") share.status = "sent";
    return { id: exp.id };
  }
  if (op === "ledger.received") {
    if (exp.payerId !== actor.id) reject("需由垫付人确认到账", 403);
    const share = exp.shares.find(s => s.memberId === args.memberId);
    if (!share || !["sent", "done"].includes(share.status)) reject("需由对方先标记已转账", 409);
    share.status = "done";
    return { id: exp.id };
  }
  if (op === "ledger.cancel") {
    if (exp.creatorId !== actor.id && exp.payerId !== actor.id) reject("仅发起人或垫付人可撤销未结清的账单", 403);
    if (exp.shares.some(s => s.status === "done")) reject("已有室友完成结账，无法直接撤销", 409);
    exp.cancelled = true;
    return { id: exp.id };
  }
  reject("未知的账本操作", 404);
}

module.exports = { view, command, CATEGORIES, simplifyDebts };
