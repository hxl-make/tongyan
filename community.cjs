"use strict";

const { randomUUID } = require("node:crypto");

const halfHour = 30 * 60 * 1000;
const remindCooldown = 15 * 60 * 1000;
const hhmm = /^([01]\d|2[0-3]):[0-5]\d$/;
const timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone || "服务器本地时区";

const STATUS_PRESETS = [
  { id: "in_dorm", icon: "🟢", label: "在寝摸鱼" },
  { id: "headphones", icon: "🎧", label: "戴耳机勿扰" },
  { id: "sleeping", icon: "😴", label: "补觉请轻声" },
  { id: "canteen", icon: "🍜", label: "食堂可带饭" },
  { id: "library", icon: "📚", label: "图书馆学习" },
  { id: "parcel", icon: "📦", label: "拿快递中" },
  { id: "out", icon: "🚶", label: "外出不在" }
];

const SOFT_REMINDERS = [
  { id: "quiet_night", icon: "🌙", title: "夜间静音结界", text: "寝室夜间静音结界已激活，建议佩戴耳机保护大家的早八灵魂。" },
  { id: "trash_full", icon: "🗑️", title: "垃圾桶告急", text: "垃圾桶血条已见底，急需一位顺手英雄前来拯救。" },
  { id: "alarm_ring", icon: "⏰", title: "闹钟呼唤", text: "有只勤劳的小闹钟一直在响，主人快来看看呀。" },
  { id: "laundry_done", icon: "🧺", title: "洗衣机提醒", text: "洗衣机可能已经洗完啦，记得及时取出晾晒哦。" },
  { id: "window_air", icon: "🌬️", title: "开窗通风", text: "寝室空气有点闷，方便的话一起开窗透透气吧。" }
];

function refuse(message, status = 400) {
  throw Object.assign(new Error(message), { status });
}

function readText(value, max, label, optional = false) {
  if (value == null && optional) return "";
  if (typeof value !== "string") refuse("请填写" + label);
  const t = value.trim();
  if ((!t && !optional) || [...t].length > max) {
    refuse(label + "请填写 " + (optional ? "0" : "1") + " 至 " + max + " 个字");
  }
  return t;
}

function minutes(time) {
  return Number(time.slice(0, 2)) * 60 + Number(time.slice(3));
}

function inWindow(q, now) {
  const date = new Date(now);
  const minute = date.getHours() * 60 + date.getMinutes();
  const start = minutes(q.start);
  const end = minutes(q.end);
  return start < end ? start <= minute && minute < end : minute >= start || minute < end;
}

function active(db, q) {
  return db.members.length > 0 && db.members.every(m => q.confirmed.includes(m.id));
}

function isMember(db, actor) {
  return actor?.kind === "member" && db.members.some(m => m.id === actor.id);
}

function quietView(db, actor, now) {
  const q = db.quiet;
  if (!q) return null;
  const agreed = active(db, q);
  const within = inWindow(q, now);
  const muted = q.muted.includes(actor.id);
  const recent = q.lastReminder !== null && now >= q.lastReminder && now - q.lastReminder < halfHour;
  return {
    version: q.version,
    start: q.start,
    end: q.end,
    serverTimeZone: timeZone,
    confirmed: db.members.filter(m => q.confirmed.includes(m.id)).map(m => m.id),
    active: agreed,
    inWindow: within,
    myMuted: muted,
    noticeAt: agreed && within && !muted && recent ? q.lastReminder : null
  };
}

function computeHp(item, now) {
  const elapsedHours = Math.max(0, (now - (item.updatedAt || now)) / 3600000);
  const timeDrop = Math.round((elapsedHours / Math.max(1, item.decayHours || 48)) * 100);
  return Math.max(0, Math.min(100, 100 - timeDrop - Number(item.penalty || 0)));
}

function computeAc(db, actor) {
  const votes = db.acVotes || {};
  const entries = db.members
    .filter(m => votes[m.id])
    .map(m => ({ memberId: m.id, name: m.name, min: votes[m.id].min, max: votes[m.id].max }));
  if (!entries.length) {
    return { count: 0, suggested: null, overlap: false, myVote: votes[actor.id] || null, voters: [] };
  }
  const maxMin = Math.max(...entries.map(e => e.min));
  const minMax = Math.min(...entries.map(e => e.max));
  let suggested;
  let overlap = false;
  if (maxMin <= minMax) {
    overlap = true;
    suggested = Math.round((maxMin + minMax) / 2);
  } else {
    const mids = entries.map(e => (e.min + e.max) / 2).sort((a, b) => a - b);
    const mid = mids.length % 2
      ? mids[(mids.length - 1) / 2]
      : (mids[mids.length / 2 - 1] + mids[mids.length / 2]) / 2;
    suggested = Math.round(mid);
  }
  return {
    count: entries.length,
    suggested,
    overlap,
    overlapRange: overlap ? [maxMin, minMax] : null,
    myVote: votes[actor.id] || null,
    voters: entries.map(e => e.name)
  };
}

function view(db, actor) {
  if (!isMember(db, actor)) {
    return { quiet: null, reminders: [], statuses: {}, health: [], chores: null, ac: null, items: [], notices: [] };
  }
  const now = Date.now();
  const memberIds = new Set(db.members.map(m => m.id));
  const rotation = (db.chores?.rotation || []).filter(id => memberIds.has(id));
  for (const m of db.members) {
    if (!rotation.includes(m.id)) rotation.push(m.id);
  }
  const currentIdx = rotation.length ? ((db.chores?.index || 0) % rotation.length + rotation.length) % rotation.length : 0;
  const recentReminders = (db.reminders || [])
    .filter(r => now - r.at < 2 * 60 * 60 * 1000)
    .slice(0, 6);

  return {
    quiet: quietView(db, actor, now),
    reminders: recentReminders,
    statuses: db.statuses || {},
    health: (db.health || []).map(item => ({
      ...item,
      hp: computeHp(item, now),
      lastByName: db.members.find(m => m.id === item.lastBy)?.name || ""
    })),
    chores: {
      tasks: db.chores?.tasks || ["倒垃圾", "扫地拖地", "清理洗手台"],
      rotation,
      index: currentIdx,
      currentId: rotation[currentIdx] || null,
      logs: (db.chores?.logs || []).slice(0, 10)
    },
    ac: computeAc(db, actor),
    items: (db.items || []).map(i => ({ ...i })),
    notices: (db.notices || []).slice(0, 8)
  };
}

function quietCommand(db, actor, op, args) {
  const q = db.quiet;
  if (args.version !== (q?.version ?? 0)) refuse("约定刚刚变更，请查看新时段后再操作。", 409);
  if (op === "quiet.propose") {
    const { start, end } = args;
    if (typeof start !== "string" || typeof end !== "string" || !hhmm.test(start) || !hhmm.test(end) || start === end) {
      refuse("请选择两个不同的有效时间。");
    }
    if (q && q.start === start && q.end === end) refuse("时段与当前版本相同。");
    db.quiet = {
      version: (q?.version ?? 0) + 1,
      start,
      end,
      confirmed: [],
      muted: q ? [...q.muted] : [],
      lastReminder: null
    };
    return { version: db.quiet.version };
  }
  if (!q) refuse("请先发起一份安静约定。", 409);
  switch (op) {
    case "quiet.agree":
      if (!q.confirmed.includes(actor.id)) q.confirmed.push(actor.id);
      return { active: active(db, q) };
    case "quiet.mute":
      if (typeof args.muted !== "boolean") refuse("请选择是否静音。");
      q.muted = q.muted.filter(id => id !== actor.id);
      if (args.muted) q.muted.push(actor.id);
      return { muted: args.muted };
    case "quiet.remind": {
      if (!active(db, q)) refuse("全体当前成员都确认后才可提醒。", 409);
      const now = Date.now();
      if (!inWindow(q, now)) refuse("现在不在约定时段，暂时不能发送。", 409);
      const merged = q.lastReminder !== null && now - q.lastReminder < halfHour;
      if (!merged) q.lastReminder = now;
      return { merged };
    }
    default:
      refuse("未知约定操作。", 404);
  }
}

function command(db, actor, op, args = {}) {
  if (!isMember(db, actor)) refuse("请以本寝室成员身份操作。", 403);
  if (!args || typeof args !== "object") refuse("请求内容有误。");

  if (op.startsWith("quiet.")) return quietCommand(db, actor, op, args);

  if (op === "status.set") {
    const preset = STATUS_PRESETS.find(s => s.id === args.status);
    if (!preset) refuse("请选择有效的寝室状态。");
    const note = readText(args.note, 20, "状态短签", true);
    db.statuses[actor.id] = {
      id: preset.id,
      icon: preset.icon,
      label: preset.label,
      note,
      updatedAt: Date.now()
    };
    return { status: preset.id };
  }

  if (op === "health.report" || op === "health.clean") {
    const area = (db.health || []).find(h => h.id === args.id);
    if (!area) refuse("找不到该卫生区域。", 404);
    const now = Date.now();
    if (op === "health.report") {
      area.penalty = Math.min(100, Number(area.penalty || 0) + 35);
      return { hp: computeHp(area, now) };
    }
    const prevHp = computeHp(area, now);
    const earned = prevHp <= 85 ? Number(area.merit || 10) : 0;
    area.updatedAt = now;
    area.penalty = 0;
    area.lastBy = actor.id;
    if (earned > 0) {
      db.merit[actor.id] = Number(db.merit[actor.id] || 0) + earned;
    }
    return { hp: 100, earned };
  }

  if (op === "chore.done") {
    const memberIds = new Set(db.members.map(m => m.id));
    let rotation = (db.chores?.rotation || []).filter(id => memberIds.has(id));
    for (const m of db.members) if (!rotation.includes(m.id)) rotation.push(m.id);
    if (!rotation.length) refuse("暂无值日成员。", 409);
    const idx = ((db.chores.index || 0) % rotation.length + rotation.length) % rotation.length;
    const assignedId = rotation[idx];
    const assignedName = db.members.find(m => m.id === assignedId)?.name || "";
    const note = readText(args.note, 40, "值日备注", true);
    db.chores.rotation = rotation;
    db.chores.index = (idx + 1) % rotation.length;
    db.chores.logs.unshift({
      id: randomUUID(),
      byId: actor.id,
      byName: actor.name,
      assignedName,
      helped: actor.id !== assignedId,
      note,
      at: Date.now()
    });
    db.chores.logs = db.chores.logs.slice(0, 20);
    const earned = actor.id !== assignedId ? 20 : 15;
    db.merit[actor.id] = Number(db.merit[actor.id] || 0) + earned;
    return { earned, nextId: rotation[db.chores.index] };
  }

  if (op === "chore.swap") {
    const targetId = args.targetId;
    if (!db.members.some(m => m.id === targetId) || targetId === actor.id) refuse("请选择另一位室友互换排班。");
    const memberIds = new Set(db.members.map(m => m.id));
    const rotation = (db.chores?.rotation || []).filter(id => memberIds.has(id));
    for (const m of db.members) if (!rotation.includes(m.id)) rotation.push(m.id);
    const i = rotation.indexOf(actor.id);
    const j = rotation.indexOf(targetId);
    if (i < 0 || j < 0) refuse("排班名单已变更，请刷新。", 409);
    [rotation[i], rotation[j]] = [rotation[j], rotation[i]];
    db.chores.rotation = rotation;
    return { rotation };
  }

  if (op === "chore.config") {
    if (!Array.isArray(args.tasks) || !args.tasks.length || args.tasks.length > 8) refuse("请保留 1 至 8 项值日内容。");
    const cleaned = args.tasks.map(t => readText(t, 20, "值日内容"));
    db.chores.tasks = cleaned;
    return { tasks: cleaned };
  }

  if (op === "remind.send") {
    const tpl = SOFT_REMINDERS.find(r => r.id === args.templateId);
    if (!tpl) refuse("请选择预设温和提醒卡片。");
    const now = Date.now();
    const recent = (db.reminders || []).find(r => r.templateId === tpl.id && now - r.at < remindCooldown);
    if (recent) return { merged: true };
    db.reminders.unshift({
      id: randomUUID(),
      templateId: tpl.id,
      icon: tpl.icon,
      title: tpl.title,
      text: tpl.text,
      at: now
    });
    db.reminders = db.reminders.slice(0, 12);
    return { merged: false };
  }

  if (op === "ac.vote") {
    const min = Number(args.min);
    const max = Number(args.max);
    if (!Number.isInteger(min) || !Number.isInteger(max) || min < 16 || max > 30 || min > max) {
      refuse("请选择 16℃ 至 30℃ 之间的合理温度区间。");
    }
    db.acVotes[actor.id] = { min, max, updatedAt: Date.now() };
    return computeAc(db, actor);
  }

  if (op === "ac.clear") {
    db.acVotes = {};
    return { cleared: true };
  }

  if (op === "item.add") {
    const name = readText(args.name, 24, "物品名称");
    const note = readText(args.note, 40, "存放位置/备注", true);
    if ((db.items || []).length >= 30) refuse("共享物登记已达上限（30件）。", 409);
    const item = {
      id: randomUUID(),
      name,
      note,
      ownerId: actor.id,
      ownerName: actor.name,
      borrowerId: null,
      borrowerName: "",
      borrowedAt: null
    };
    db.items.unshift(item);
    return { id: item.id };
  }

  if (op === "item.borrow" || op === "item.return" || op === "item.remove") {
    const idx = (db.items || []).findIndex(i => i.id === args.id);
    if (idx < 0) refuse("找不到这件共享物品。", 404);
    const item = db.items[idx];
    if (op === "item.borrow") {
      if (item.borrowerId) refuse("这件物品正在由 " + item.borrowerName + " 使用中。", 409);
      item.borrowerId = actor.id;
      item.borrowerName = actor.name;
      item.borrowedAt = Date.now();
      return { id: item.id };
    }
    if (op === "item.return") {
      if (!item.borrowerId) return { id: item.id };
      if (item.borrowerId !== actor.id && item.ownerId !== actor.id) refuse("仅借用人或物品主人可登记归还。", 403);
      item.borrowerId = null;
      item.borrowerName = "";
      item.borrowedAt = null;
      return { id: item.id };
    }
    if (item.ownerId !== actor.id) refuse("仅物品主人可移出共享列表。", 403);
    db.items.splice(idx, 1);
    return { removed: true };
  }

  if (op === "notice.add") {
    const text = readText(args.text, 80, "公告内容");
    db.notices.unshift({
      id: randomUUID(),
      text,
      authorId: actor.id,
      authorName: actor.name,
      at: Date.now()
    });
    db.notices = db.notices.slice(0, 8);
    return { id: db.notices[0].id };
  }

  if (op === "notice.remove") {
    const idx = (db.notices || []).findIndex(n => n.id === args.id);
    if (idx < 0) refuse("找不到这条公告。", 404);
    db.notices.splice(idx, 1);
    return { removed: true };
  }

  refuse("未知寝室协作操作。", 404);
}

module.exports = { view, command, STATUS_PRESETS, SOFT_REMINDERS };
