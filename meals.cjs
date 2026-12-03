"use strict";

const { randomBytes, randomUUID } = require("node:crypto");

function reject(message, status = 400) {
  const error = new Error(message);
  error.status = status;
  throw error;
}

function text(value, max, label, optional = false) {
  if (value == null && optional) return "";
  if (typeof value !== "string") reject("请填写" + label);
  const result = value.trim();
  if ((!result && !optional) || [...result].length > max) {
    reject(label + "须为" + (optional ? "0" : "1") + " 至 " + max + " 个字");
  }
  return result;
}

function cents(value, label) {
  if (!Number.isSafeInteger(value) || value < 0 || value > 99999999) {
    reject(label + "超出可记录的金额范围");
  }
  return value;
}

function effectivePhase(order) {
  return order.phase === "open" && order.deadline <= Date.now() ? "buying" : order.phase;
}

function findShare(db, code) {
  if (typeof code !== "string" || !code) return null;
  return db.orders.find(order => order.shareCode === code) || null;
}

function inScope(actor, order) {
  return actor?.kind === "member" || (actor?.kind === "guest" && actor.orderId === order.id);
}

function memberRows(db, order) {
  const ranks = new Map(db.members.map((member, index) => [member.id, index]));
  return order.rows
    .filter(row => !row.withdrawn)
    .sort((a, b) =>
      (ranks.get(a.memberId) ?? Number.MAX_SAFE_INTEGER) - (ranks.get(b.memberId) ?? Number.MAX_SAFE_INTEGER)
    );
}

function view(db, actor) {
  if (!actor) return [];
  const result = [];
  for (const order of [...db.orders].reverse()) {
    if (!inScope(actor, order)) continue;
    const phase = effectivePhase(order);
    const rows = memberRows(db, order);
    const me = order.rows.find(row => row.memberId === actor.id);
    const mine = me && !me.withdrawn ? me : null;
    const isOwner = order.ownerId === actor.id;
    if (phase !== "open" && !isOwner && !mine) continue;
    const visible = isOwner ? rows : mine ? [mine] : [];
    const settled = visible.every(row => !["due", "sent"].includes(row.payment));
    result.push({
      id: order.id,
      title: order.title,
      ownerId: order.ownerId,
      ownerName: order.ownerName,
      deadline: order.deadline,
      phase,
      isOwner,
      count: rows.length,
      created: order.created,
      ...(isOwner ? { shareCode: order.shareCode } : {}),
      mine: mine ? { ...mine } : null,
      mineRev: me?.rev || 0,
      rows: visible.map(row => ({ ...row })),
      totals: isOwner && order.totals ? { ...order.totals } : null,
      billStatus: phase === "billed" ? (settled ? "已结清" : "未结清") : ""
    });
  }
  return result;
}

function create(db, actor, args) {
  if (actor.kind !== "member") reject("仅寝室成员可以发起带饭", 403);
  const title = text(args.title, 48, "带饭地点");
  if (!Number.isSafeInteger(args.deadline) || args.deadline <= Date.now() || args.deadline > 8640000000000000) {
    reject("请选择未来的截止时间");
  }
  const order = {
    id: randomUUID(),
    ownerId: actor.id,
    ownerName: actor.name,
    title,
    deadline: args.deadline,
    phase: "open",
    created: Date.now(),
    shareCode: randomBytes(24).toString("base64url"),
    rows: []
  };
  db.orders.push(order);
  return { id: order.id };
}

function editEntry(order, actor, args, withdraw) {
  if (effectivePhase(order) !== "open") reject("这单已经截止，请刷新清单", 409);
  const row = order.rows.find(item => item.memberId === actor.id);
  const rev = row?.rev || 0;
  if (!Number.isSafeInteger(args.revision) || args.revision !== rev) {
    reject("这份点餐已变化，请刷新后再修改", 409);
  }
  if (withdraw) {
    if (!row || row.withdrawn) reject("当前没有可以撤回的点餐", 409);
    Object.assign(row, { dish: "", note: "", withdrawn: true, rev: rev + 1 });
  } else {
    const dish = text(args.dish, 60, "菜品");
    const note = text(args.note, 100, "口味备注", true);
    const next = { memberId: actor.id, name: actor.name, dish, note, withdrawn: false, rev: rev + 1 };
    if (row) Object.assign(row, next);
    else order.rows.push(next);
  }
  return { id: order.id, revision: rev + 1 };
}

function fractions(amounts, total) {
  const sum = amounts.reduce((acc, value) => acc + BigInt(value), 0n);
  if (!sum) return amounts.map(() => 0);
  const ranks = amounts.map((value, i) => {
    const weight = BigInt(value) * BigInt(total);
    return { i, cents: Number(weight / sum), remainder: weight % sum };
  });
  const left = total - ranks.reduce((acc, item) => acc + item.cents, 0);
  const byRemainder = [...ranks].sort((a, b) =>
    a.remainder === b.remainder ? a.i - b.i : a.remainder > b.remainder ? -1 : 1
  );
  for (let i = 0; i < left; i++) byRemainder[i].cents++;
  return ranks.map(item => item.cents);
}

function issueBill(db, order, args) {
  const rows = memberRows(db, order);
  if (!Array.isArray(args.items) || args.items.length !== rows.length) {
    reject("每位点餐人的购得情况都需要核实");
  }
  const items = new Map();
  for (const item of args.items) {
    if (!item || typeof item.memberId !== "string" || typeof item.bought !== "boolean" || items.has(item.memberId)) {
      reject("每位点餐人只可核实一次");
    }
    const goods = cents(item.goods, "商品金额");
    if (item.bought !== (goods > 0)) reject("买到的商品请输入正数金额，缺货项金额填零");
    items.set(item.memberId, goods);
  }
  const amounts = rows.map(({ memberId }) => {
    if (!items.has(memberId)) reject("点餐名单不匹配，请刷新后核对");
    return items.get(memberId);
  });
  const goods = amounts.reduce((sum, value) => sum + value, 0);
  const discount = cents(args.discount, "整单优惠");
  const delivery = cents(args.delivery, "共同配送费");
  if (discount > goods || (!goods && delivery)) {
    reject("优惠不得超过商品额，全单缺货时费用应为零");
  }
  if (order.phase === "billed" || order.phase === "empty") {
    if (
      order.totals.discount === discount &&
      order.totals.delivery === delivery &&
      rows.every((row, i) => row.goods === amounts[i])
    ) {
      return { id: order.id };
    }
    reject("本单已核实并结束，不能再次修改实付", 409);
  }
  if (effectivePhase(order) !== "buying") reject("请先截单，再核实实付", 409);
  const discounts = fractions(amounts, discount);
  const fees = fractions(amounts, delivery);
  rows.forEach((row, i) => {
    const amount = amounts[i] - discounts[i] + fees[i];
    Object.assign(row, {
      bought: amounts[i] > 0,
      goods: amounts[i],
      discount: discounts[i],
      delivery: fees[i],
      amount,
      payment: amount && row.memberId !== order.ownerId ? "due" : "self"
    });
  });
  order.totals = { goods, discount, delivery, total: goods - discount + delivery };
  order.phase = goods ? "billed" : "empty";
  if (goods > 0 && db.merit) {
    db.merit[order.ownerId] = Number(db.merit[order.ownerId] || 0) + 5;
  }
  return { id: order.id };
}

function command(db, actor, op, args = {}) {
  if (!actor || !["guest", "member"].includes(actor.kind)) reject("请先取得本人的参与身份", 401);
  if (!args || typeof args !== "object" || Array.isArray(args)) reject("表单数据无效");
  if (op === "meal.create") return create(db, actor, args);
  const order = db.orders.find(item => item.id === args.id);
  if (!order || !inScope(actor, order)) reject("找不到这张带饭卡", 404);
  if (op === "meal.join" || op === "meal.withdraw") return editEntry(order, actor, args, op === "meal.withdraw");
  if (op === "meal.sent") {
    const row = order.rows.find(item => item.memberId === actor.id && !item.withdrawn);
    if (order.phase !== "billed" || !row || !["due", "sent", "done"].includes(row.payment)) {
      reject("没有可标记的本人付款", 409);
    }
    if (row.payment === "due") row.payment = "sent";
    return { id: order.id };
  }
  if (actor.id !== order.ownerId || actor.kind !== "member") reject("此操作需要本单代买人确认", 403);
  if (op === "meal.close") {
    if (order.phase === "open") order.phase = "buying";
  } else if (op === "meal.bill") {
    return issueBill(db, order, args);
  } else if (op === "meal.received") {
    const row = order.rows.find(item => item.memberId === args.memberId && !item.withdrawn);
    if (order.phase !== "billed" || !row || !["sent", "done"].includes(row.payment)) {
      reject("需由点餐人先标记已转账", 409);
    }
    row.payment = "done";
  } else {
    reject("未知的带饭操作");
  }
  return { id: order.id };
}

module.exports = { view, command, findShare, fractions };
