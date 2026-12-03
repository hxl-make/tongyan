"use strict";

const SHIELD_COST = 30;

function newId(prefix) {
  const rand = Math.random().toString(36).slice(2, 10);
  const ts = Date.now().toString(36);
  return (prefix ? prefix + "-" : "") + ts + "-" + rand;
}

function formatYuan(cents) {
  const num = Math.round(Number(cents) || 0);
  const sign = num < 0 ? "-" : "";
  const abs = Math.abs(num);
  const whole = Math.floor(abs / 100);
  const frac = String(abs % 100).padStart(2, "0");
  return `${sign}¥${whole}.${frac}`;
}

function parseYuanToCents(text) {
  const clean = String(text == null ? "" : text).trim();
  if (!clean) return 0;
  if (!/^\d{1,5}(?:\.\d{1,2})?$/.test(clean)) return null;
  const parts = clean.split(".");
  const whole = Number(parts[0]);
  const frac = parts.length > 1 ? Number(parts[1].padEnd(2, "0")) : 0;
  return whole * 100 + frac;
}

/** Exact largest-remainder integer proportional allocation (zero lost pennies). */
function allocateProportionally(weights, total) {
  const t = Math.floor(Number(total) || 0);
  if (t <= 0 || !Array.isArray(weights) || weights.length === 0) {
    return (weights || []).map(() => 0);
  }
  const cleanWeights = weights.map((w) => Math.max(0, Math.floor(Number(w) || 0)));
  const sum = cleanWeights.reduce((acc, w) => acc + w, 0);
  if (sum <= 0) return cleanWeights.map(() => 0);

  const hasBigInt = typeof BigInt === "function";
  const slots = cleanWeights.map((w, idx) => {
    if (hasBigInt) {
      const bw = BigInt(w);
      const bt = BigInt(t);
      const bs = BigInt(sum);
      const q = Number((bw * bt) / bs);
      const rem = (bw * bt) % bs;
      return { idx, cents: q, rem };
    }
    const num = w * t;
    return { idx, cents: Math.floor(num / sum), rem: num % sum };
  });

  const allocated = slots.reduce((acc, s) => acc + s.cents, 0);
  const leftover = Math.max(0, t - allocated);
  const sorted = [...slots].sort((a, b) => {
    if (a.rem !== b.rem) return b.rem > a.rem ? 1 : -1;
    return a.idx - b.idx;
  });
  for (let i = 0; i < leftover && i < sorted.length; i++) {
    sorted[i].cents += 1;
  }
  return slots.sort((a, b) => a.idx - b.idx).map((s) => s.cents);
}

function equalSplit(totalCents, count) {
  if (!count || count <= 0) return [];
  const t = Math.max(0, Math.floor(Number(totalCents) || 0));
  const base = Math.floor(t / count);
  const rem = t - base * count;
  const out = [];
  for (let i = 0; i < count; i++) {
    out.push(base + (i < rem ? 1 : 0));
  }
  return out;
}

/** Minimum-transfer debt settlement across unsettled meal orders and AA expenses. */
function simplifyDebts(members, orders, expenses) {
  const nameMap = {};
  const balances = {};
  (members || []).forEach((m) => {
    nameMap[m.id] = m.name;
    balances[m.id] = 0;
  });

  (expenses || []).forEach((exp) => {
    (exp.shares || []).forEach((share) => {
      if (share.status === "done" || share.status === "self" || share.cents <= 0) return;
      if (balances[exp.payerId] !== undefined && balances[share.memberId] !== undefined) {
        balances[exp.payerId] += share.cents;
        balances[share.memberId] -= share.cents;
      }
    });
  });

  (orders || []).forEach((order) => {
    if (order.phase !== "billed") return;
    (order.items || []).forEach((item) => {
      if (!item.bought || item.finalCents <= 0 || item.payment === "done" || item.payment === "self") return;
      if (balances[order.ownerId] !== undefined && balances[item.memberId] !== undefined) {
        balances[order.ownerId] += item.finalCents;
        balances[item.memberId] -= item.finalCents;
      }
    });
  });

  const debtors = Object.keys(balances)
    .filter((id) => balances[id] < 0)
    .map((id) => ({ id, amount: -balances[id] }))
    .sort((a, b) => b.amount - a.amount);
  const creditors = Object.keys(balances)
    .filter((id) => balances[id] > 0)
    .map((id) => ({ id, amount: balances[id] }))
    .sort((a, b) => b.amount - a.amount);

  const result = [];
  let i = 0;
  let j = 0;
  while (i < debtors.length && j < creditors.length) {
    const pay = Math.min(debtors[i].amount, creditors[j].amount);
    if (pay > 0) {
      result.push({
        fromId: debtors[i].id,
        fromName: nameMap[debtors[i].id] || "室友",
        toId: creditors[j].id,
        toName: nameMap[creditors[j].id] || "室友",
        cents: pay,
        amountText: formatYuan(pay)
      });
    }
    debtors[i].amount -= pay;
    creditors[j].amount -= pay;
    if (debtors[i].amount === 0) i++;
    if (creditors[j].amount === 0) j++;
  }
  return result;
}

function myLedgerTotals(meId, orders, expenses) {
  let incoming = 0;
  let outgoing = 0;
  (orders || []).forEach((o) => {
    if (o.phase !== "billed") return;
    (o.items || []).forEach((it) => {
      if (!it.bought || it.finalCents <= 0 || it.payment === "self" || it.payment === "done") return;
      if (o.ownerId === meId) incoming += it.finalCents;
      else if (it.memberId === meId) outgoing += it.finalCents;
    });
  });
  (expenses || []).forEach((e) => {
    (e.shares || []).forEach((s) => {
      if (s.cents <= 0 || s.status === "self" || s.status === "done") return;
      if (e.payerId === meId) incoming += s.cents;
      else if (s.memberId === meId) outgoing += s.cents;
    });
  });
  return { incoming, outgoing };
}

function computeHealthHp(area, nowMs) {
  const now = nowMs != null ? nowMs : Date.now();
  const elapsedHours = Math.max(0, (now - (area.updatedAt || now)) / 3600000);
  const decay = Math.max(1, area.decayHours || 48);
  const drop = Math.round((elapsedHours / decay) * 100);
  const hp = 100 - drop - (area.penalty || 0);
  return Math.max(0, Math.min(100, hp));
}

function computeAcConsensus(votes) {
  if (!Array.isArray(votes) || votes.length === 0) {
    return { suggested: null, overlap: false, overlapRange: null };
  }
  const maxMin = Math.max(...votes.map((v) => v.minTemp));
  const minMax = Math.min(...votes.map((v) => v.maxTemp));
  if (maxMin <= minMax) {
    return {
      suggested: Math.round((maxMin + minMax) / 2),
      overlap: true,
      overlapRange: [maxMin, minMax]
    };
  }
  const mids = votes.map((v) => (v.minTemp + v.maxTemp) / 2).sort((a, b) => a - b);
  const midIdx = Math.floor(mids.length / 2);
  const median = mids.length % 2 === 1 ? mids[midIdx] : (mids[midIdx - 1] + mids[midIdx]) / 2;
  return {
    suggested: Math.round(median),
    overlap: false,
    overlapRange: null
  };
}

function computeFairWeights(entrants, pastRounds, fairMode) {
  const weights = {};
  if (!fairMode) {
    (entrants || []).forEach((id) => {
      weights[id] = 100;
    });
    return weights;
  }
  const recent = (pastRounds || []).slice(0, 10);
  const hits = {};
  (entrants || []).forEach((id) => {
    hits[id] = 0;
  });
  recent.forEach((r) => {
    (r.winnerIds || []).forEach((w) => {
      if (hits[w] !== undefined) hits[w] += 1;
    });
  });
  (entrants || []).forEach((id) => {
    weights[id] = Math.max(10, Math.round(100 / Math.pow(2, hits[id])));
  });
  return weights;
}

function weightedSample(candidates, weights, count, rng) {
  const randFn = typeof rng === "function" ? rng : Math.random;
  const pool = [...(candidates || [])];
  const chosen = [];
  const limit = Math.min(count, pool.length);
  for (let k = 0; k < limit; k++) {
    const total = pool.reduce((sum, id) => sum + Math.max(1, weights[id] || 100), 0);
    let r = Math.floor(randFn() * total);
    let pickIdx = 0;
    for (let i = 0; i < pool.length; i++) {
      r -= Math.max(1, weights[pool[i]] || 100);
      if (r < 0) {
        pickIdx = i;
        break;
      }
    }
    chosen.push(pool.splice(pickIdx, 1)[0]);
  }
  return chosen;
}

// ===== Poker Engine (小姐牌 + 趣味炸金花) =====

const RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"];
const SUITS = [
  { code: "S", symbol: "♠", isRed: false },
  { code: "H", symbol: "♥", isRed: true },
  { code: "C", symbol: "♣", isRed: false },
  { code: "D", symbol: "♦", isRed: true }
];

function shuffleArray(list, rng) {
  const randFn = typeof rng === "function" ? rng : Math.random;
  const arr = [...list];
  for (let i = arr.length - 1; i > 0; i--) {
    const j = Math.floor(randFn() * (i + 1));
    const tmp = arr[i];
    arr[i] = arr[j];
    arr[j] = tmp;
  }
  return arr;
}

function shuffledDeck(rng) {
  const deck = [];
  SUITS.forEach((s) => {
    RANKS.forEach((rank, idx) => {
      deck.push({
        rank,
        value: idx === 0 ? 14 : idx + 1,
        suit: s.code,
        symbol: s.symbol,
        isRed: s.isRed
      });
    });
  });
  return shuffleArray(deck, rng);
}

function evaluateZjh(cards) {
  if (!Array.isArray(cards) || cards.length !== 3) {
    throw new Error("炸金花需要 3 张牌");
  }
  const vals = cards.map((c) => c.value).sort((a, b) => b - a);
  const flush = cards[0].suit === cards[1].suit && cards[1].suit === cards[2].suit;
  const isA23 = vals[0] === 14 && vals[1] === 3 && vals[2] === 2;
  const straight = isA23 || (vals[0] === vals[1] + 1 && vals[1] === vals[2] + 1);
  const straightTop = isA23 ? [3, 2, 1] : vals;
  const is235 = !flush && vals[0] === 5 && vals[1] === 3 && vals[2] === 2;

  if (vals[0] === vals[1] && vals[1] === vals[2]) {
    return { category: 6, label: "豹子", score: [6, vals[0], vals[1], vals[2]], is235: false };
  }
  if (flush && straight) {
    return { category: 5, label: "顺金", score: [5, ...straightTop], is235: false };
  }
  if (flush) {
    return { category: 4, label: "金花", score: [4, ...vals], is235: false };
  }
  if (straight) {
    return { category: 3, label: "顺子", score: [3, ...straightTop], is235: false };
  }
  if (vals[0] === vals[1] || vals[1] === vals[2]) {
    const pair = vals[1];
    const kicker = vals[0] === vals[1] ? vals[2] : vals[0];
    return { category: 2, label: "对子", score: [2, pair, kicker, 0], is235: false };
  }
  return { category: 1, label: is235 ? "235单牌" : "单牌", score: [1, ...vals], is235 };
}

function compareZjh(a, b, rule235 = true) {
  const ea = evaluateZjh(a);
  const eb = evaluateZjh(b);
  if (rule235) {
    if (ea.is235 && eb.category === 6) return 1;
    if (eb.is235 && ea.category === 6) return -1;
  }
  for (let i = 0; i < 4; i++) {
    if (ea.score[i] !== eb.score[i]) return ea.score[i] > eb.score[i] ? 1 : -1;
  }
  return 0;
}

module.exports = {
  SHIELD_COST,
  newId,
  formatYuan,
  parseYuanToCents,
  allocateProportionally,
  equalSplit,
  simplifyDebts,
  myLedgerTotals,
  computeHealthHp,
  computeAcConsensus,
  computeFairWeights,
  weightedSample,
  PokerEngine: {
    RANKS,
    SUITS,
    shuffleArray,
    shuffledDeck,
    evaluateZjh,
    compareZjh
  }
};
