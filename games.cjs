"use strict";

const { randomBytes, randomInt, randomUUID } = require("node:crypto");

const SHIELD_COST = 30;

const SUITS = [
  { code: "S", symbol: "♠", color: "black" },
  { code: "H", symbol: "♥", color: "red" },
  { code: "C", symbol: "♣", color: "black" },
  { code: "D", symbol: "♦", color: "red" }
];

const RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"];

const DEFAULT_LADY_RULES = {
  A: { title: "指定牌", desc: "指定在座任意一人接受本轮惩罚（喝一口/大冒险）" },
  "2": { title: "小姐牌（陪喝）", desc: "成为本局陪喝小姐并先自罚；此后任何人受罚都需叫TA一起陪喝，忘叫者翻倍！" },
  "3": { title: "逛三园", desc: "发起“逛三园”接龙（水果园/动物园/食堂菜园等），卡壳或重复者受罚" },
  "4": { title: "摸鼻子", desc: "留作暗牌：之后随时悄悄摸鼻子，全场最后发现并跟着摸鼻子的人受罚" },
  "5": { title: "照相机", desc: "留作暗牌：随时大喊“照相机！”，全场瞬间定格，先动或笑场者受罚" },
  "6": { title: "扭一扭", desc: "发起“一棵柳树扭一扭”递增接龙，动作或台词出错者受罚" },
  "7": { title: "逢七过", desc: "从自己开始报数，逢含 7 或 7 的倍数拍手喊“过”，喊错者受罚" },
  "8": { title: "厕所牌", desc: "全场硬通货！只有持有厕所牌的人才能离席去洗手间，他人需征得同意" },
  "9": { title: "自罚牌", desc: "最干脆的牌——抽中者爽快自罚一杯/一口" },
  "10": { title: "神经病牌", desc: "大喊“我是神经病”！直到下一张 10 出现前，任何人搭理TA都将犯规受罚" },
  J: { title: "左边喝", desc: "抽牌者左手边的邻座室友接受惩罚" },
  Q: { title: "右边喝", desc: "抽牌者右手边的邻座室友接受惩罚" },
  K: { title: "埋地雷（公杯）", desc: "前 3 张 K 往公杯里加酒/加饮料或定规矩，第 4 张 K 抽中者一锅端！" }
};

const UNDERCOVER_PAIRS = [
  ["早八", "满课"], ["食堂打饭", "点外卖"], ["宿管阿姨", "辅导员"], ["图书馆", "自习室"],
  ["空调", "电风扇"], ["期末考试", "四六级"], ["奶茶", "咖啡"], ["熬夜赶DDL", "通宵开黑"],
  ["蓝牙耳机", "头戴耳机"], ["泡面", "螺蛳粉"], ["雨伞", "雨衣"], ["自行车", "共享电单车"],
  ["床帘", "眼罩"], ["微信群", "QQ群"], ["社团纳新", "学生会面试"], ["火锅", "烤肉"],
  ["西瓜", "哈密瓜"], ["可乐", "雪碧"], ["拖鞋", "洞洞鞋"], ["洗发水", "沐浴露"],
  ["健身房", "操场夜跑"], ["快递驿站", "外卖柜"], ["剧本杀", "密室逃脱"], ["考研", "考公"],
  ["PPT", "Word"], ["平板", "笔记本电脑"], ["薯片", "锅巴"], ["蓝牙音箱", "小台灯"]
];

const MOST_LIKELY_PROMPTS = [
  "谁最可能在早八开课前 3 分钟才从床上弹射起步？",
  "谁点外卖时的忌口备注最像写论文？",
  "谁最有可能半夜三点还在被窝里憋笑刷手机？",
  "谁最容易借了东西转身就忘放哪儿了？",
  "谁最有可能在期末周前一天才开始从头预习整本书？",
  "谁的手机闹钟响五遍能叫醒全寝室唯独叫不醒自己？",
  "谁去食堂最容易陷入“今天吃什么”的世纪纠结？",
  "谁最有可能突然买一堆奇怪但可爱的宿舍小摆件？",
  "谁在酒局/聚餐时嘴上说“我就喝一口”，结果气氛最嗨？",
  "谁最有可能毕业十年后还是寝室群里最爱发表情包的人？",
  "谁最容易一逛超市顺手就买回一堆零食？",
  "谁最有可能成为本寝室第一个脱单（或最稳的恋爱军师）？",
  "谁最怕热，夏天恨不得把空调开到 18 度？",
  "谁最有可能在 KTV 抢麦停不下来？",
  "谁表面最淡定，其实玩谁是卧底时演技最深？",
  "谁最有可能把垃圾桶堆成“俄罗斯方块”大师级建筑？",
  "谁最热心，顺路回寝总能帮全寝把快递和饭都拎回来？",
  "谁的口头禅最容易传染给全寝室？"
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

function shuffle(arr) {
  const a = [...arr];
  for (let i = a.length - 1; i > 0; i--) {
    const j = randomInt(i + 1);
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
}

function createDeck() {
  const deck = [];
  for (const s of SUITS) {
    for (let i = 0; i < RANKS.length; i++) {
      deck.push({ rank: RANKS[i], val: i === 0 ? 14 : i + 1, suit: s.code, symbol: s.symbol, color: s.color });
    }
  }
  return shuffle(deck);
}

function weightedSample(candidates, weightsMap, count) {
  const pool = [...candidates];
  const chosen = [];
  for (let k = 0; k < count && pool.length > 0; k++) {
    const total = pool.reduce((sum, id) => sum + Math.max(1, weightsMap[id] || 100), 0);
    let r = randomInt(total);
    let pickIdx = 0;
    for (let i = 0; i < pool.length; i++) {
      r -= Math.max(1, weightsMap[pool[i]] || 100);
      if (r < 0) {
        pickIdx = i;
        break;
      }
    }
    chosen.push(pool[pickIdx]);
    pool.splice(pickIdx, 1);
  }
  return chosen;
}

function computeFairWeights(db, entrants, fairMode) {
  const recent = (db.draws || []).filter(d => d.status === "drawn").slice(0, 10);
  const hits = {};
  for (const id of entrants) hits[id] = 0;
  for (const d of recent) {
    const ws = Array.isArray(d.winners) ? d.winners : (d.winner ? [d.winner] : []);
    for (const w of ws) {
      if (hits[w] !== undefined) hits[w]++;
    }
  }
  const weights = {};
  for (const id of entrants) {
    weights[id] = fairMode ? Math.max(10, Math.round(100 / Math.pow(2, hits[id]))) : 100;
  }
  return { weights, hits };
}

function evaluateZjhHand(cards) {
  const vals = cards.map(c => c.val).sort((a, b) => b - a);
  const flush = cards[0].suit === cards[1].suit && cards[1].suit === cards[2].suit;
  const isA23 = vals[0] === 14 && vals[1] === 3 && vals[2] === 2;
  const straight = isA23 || (vals[0] === vals[1] + 1 && vals[1] === vals[2] + 1);
  const straightTop = isA23 ? [3, 2, 1] : vals;
  const is235 = !flush && vals[0] === 5 && vals[1] === 3 && vals[2] === 2;

  if (vals[0] === vals[1] && vals[1] === vals[2]) {
    return { cat: 6, label: "豹子", score: [6, vals[0], vals[1], vals[2]], is235: false };
  }
  if (flush && straight) {
    return { cat: 5, label: "顺金", score: [5, ...straightTop], is235: false };
  }
  if (flush) {
    return { cat: 4, label: "金花", score: [4, ...vals], is235: false };
  }
  if (straight) {
    return { cat: 3, label: "顺子", score: [3, ...straightTop], is235: false };
  }
  if (vals[0] === vals[1] || vals[1] === vals[2]) {
    const pair = vals[1];
    const kicker = vals[0] === vals[1] ? vals[2] : vals[0];
    return { cat: 2, label: "对子", score: [2, pair, kicker, 0], is235: false };
  }
  return { cat: 1, label: is235 ? "235单牌" : "单牌", score: [1, ...vals], is235 };
}

function compareZjh(cardsA, cardsB, rule235 = true) {
  const a = evaluateZjhHand(cardsA);
  const b = evaluateZjhHand(cardsB);
  if (rule235) {
    if (a.is235 && b.cat === 6) return 1;
    if (b.is235 && a.cat === 6) return -1;
  }
  for (let i = 0; i < 4; i++) {
    if (a.score[i] !== b.score[i]) return a.score[i] > b.score[i] ? 1 : -1;
  }
  return 0;
}

function isMember(db, actor) {
  return actor?.kind === "member" && db.members.some(m => m.id === actor.id);
}

function findShare(db, code) {
  if (typeof code !== "string" || !code) return null;
  return (db.gameRooms || []).find(r => r.shareCode === code) || null;
}

function inRoomScope(actor, room) {
  return actor?.kind === "member" || (actor?.kind === "party" && actor.partyRoomId === room.id);
}

function sanitizeRoom(room, actor) {
  const base = {
    id: room.id,
    type: room.type,
    title: room.title,
    hostId: room.hostId,
    hostName: room.hostName,
    penaltyMode: room.penaltyMode,
    stake: room.stake,
    status: room.status,
    shareCode: actor.kind === "member" ? room.shareCode : undefined,
    players: room.players.map(p => ({ id: p.id, name: p.name, guest: !!p.guest })),
    createdAt: room.createdAt,
    updatedAt: room.updatedAt,
    isHost: room.hostId === actor.id,
    joined: room.players.some(p => p.id === actor.id)
  };

  if (room.type === "lady") {
    const s = room.state;
    return {
      ...base,
      state: {
        remaining: s.deck.length,
        drawnCount: s.history.length,
        rules: s.rules,
        queen: s.queen,
        toilets: s.toilets,
        crazy: s.crazy,
        kingsDrawn: s.kingsDrawn,
        kingAlert: s.kingAlert,
        lastCard: s.lastCard,
        history: s.history.slice(0, 12)
      }
    };
  }

  if (room.type === "zhajinhua") {
    const s = room.state;
    const settled = s.phase === "settled";
    return {
      ...base,
      state: {
        phase: s.phase,
        roundNo: s.roundNo,
        unit: s.unit,
        ante: s.ante,
        currentBet: s.currentBet,
        pot: s.pot,
        turnId: s.turnId,
        rule235: s.rule235,
        winnerId: s.winnerId,
        winnerName: s.winnerName,
        logs: s.logs.slice(0, 14),
        seats: s.seats.map(seat => {
          const revealCards = settled || (seat.id === actor.id && seat.seen);
          return {
            id: seat.id,
            name: seat.name,
            chips: seat.chips,
            bet: seat.bet,
            seen: seat.seen,
            folded: seat.folded,
            cards: revealCards ? seat.cards : null,
            handLabel: revealCards && seat.cards ? evaluateZjhHand(seat.cards).label : ""
          };
        })
      }
    };
  }

  if (room.type === "dice") {
    const s = room.state;
    let totals = null;
    if (s.revealed) {
      totals = { raw: [0, 0, 0, 0, 0, 0, 0], withWild: [0, 0, 0, 0, 0, 0, 0] };
      for (const pl of room.players) {
        for (const v of (s.cups[pl.id] || [])) {
          totals.raw[v]++;
        }
      }
      for (let f = 1; f <= 6; f++) {
        totals.withWild[f] = f === 1 ? totals.raw[1] : totals.raw[f] + totals.raw[1];
      }
    }
    return {
      ...base,
      state: {
        roundNo: s.roundNo,
        wildOne: s.wildOne,
        revealed: s.revealed,
        revealedBy: s.revealedBy,
        totals,
        cups: room.players.map(pl => ({
          id: pl.id,
          name: pl.name,
          rolled: Array.isArray(s.cups[pl.id]) && s.cups[pl.id].length === 5,
          dice: (s.revealed || pl.id === actor.id) ? (s.cups[pl.id] || []) : null
        }))
      }
    };
  }

  if (room.type === "undercover") {
    const s = room.state;
    const ended = s.phase === "ended";
    const myRole = s.roles?.[actor.id] || null;
    return {
      ...base,
      state: {
        phase: s.phase,
        roundNo: s.roundNo,
        myWord: s.words?.[actor.id] || "",
        myRole: ended ? myRole : null,
        alive: s.alive,
        eliminated: s.eliminated,
        votesCount: Object.keys(s.votes || {}).length,
        myVote: s.votes?.[actor.id] || null,
        winnerSide: s.winnerSide,
        civilianWord: ended ? s.civilianWord : null,
        undercoverWord: ended ? s.undercoverWord : null,
        undercoverIds: ended ? s.undercoverIds : [],
        logs: s.logs.slice(0, 12)
      }
    };
  }

  if (room.type === "mostlikely") {
    const s = room.state;
    const tally = {};
    if (s.revealed) {
      for (const targetId of Object.values(s.votes || {})) {
        tally[targetId] = (tally[targetId] || 0) + 1;
      }
    }
    return {
      ...base,
      state: {
        roundNo: s.roundNo,
        prompt: s.prompt,
        revealed: s.revealed,
        votesCount: Object.keys(s.votes || {}).length,
        myVote: s.votes?.[actor.id] || null,
        tally: s.revealed ? tally : null,
        topIds: s.revealed ? s.topIds : []
      }
    };
  }

  return base;
}

function view(db, actor) {
  if (!actor) {
    return { draws: [], gameRooms: [], gameHistory: [], merit: {}, shields: {}, myMerit: 0, myShields: 0 };
  }
  const rooms = (db.gameRooms || [])
    .filter(r => inRoomScope(actor, r) && r.status !== "archived")
    .slice(0, 12)
    .map(r => sanitizeRoom(r, actor));

  if (actor.kind === "party") {
    return { draws: [], gameRooms: rooms, gameHistory: [], merit: {}, shields: {}, myMerit: 0, myShields: 0 };
  }

  const draws = (db.draws || []).slice(0, 20).map(d => ({
    ...d,
    entrants: [...d.entrants],
    winners: Array.isArray(d.winners) ? [...d.winners] : (d.winner ? [d.winner] : []),
    excuses: { ...(d.excuses || {}) },
    tasks: { ...(d.tasks || {}) },
    shieldLogs: [...(d.shieldLogs || [])]
  }));

  return {
    draws,
    gameRooms: rooms,
    gameHistory: (db.gameHistory || []).slice(0, 20),
    merit: { ...(db.merit || {}) },
    shields: { ...(db.shields || {}) },
    myMerit: Number(db.merit?.[actor.id] || 0),
    myShields: Number(db.shields?.[actor.id] || 0),
    shieldCost: SHIELD_COST
  };
}

function drawCommand(db, actor, op, args) {
  if (!isMember(db, actor)) refuse("请以寝室成员身份参与天选打工人抽签。", 403);

  if (op === "draw.create") {
    if (db.draws.some(d => d.status === "open")) refuse("已有一轮正在准备中的抽签，请先完成或取消。", 409);
    if ((args.after ?? null) !== (db.draws[0]?.id ?? null)) refuse("抽签记录刚刚变更，请刷新后再发起。", 409);
    const name = readText(args.name, 40, "活动或任务名称");
    const mode = args.mode === "voluntary" ? "voluntary" : "all";
    const fairMode = args.fairMode !== false;
    const count = Number.isInteger(args.count) && args.count >= 1 && args.count <= 3 ? args.count : 1;
    const rewardMerit = Number.isInteger(args.rewardMerit) && args.rewardMerit >= 0 && args.rewardMerit <= 50 ? args.rewardMerit : 20;
    const entrants = mode === "all" ? db.members.map(m => m.id) : [actor.id];
    const id = randomUUID();
    db.draws.unshift({
      id,
      name,
      mode,
      fairMode,
      count,
      rewardMerit,
      creator: actor.id,
      entrants,
      excuses: {},
      rev: 1,
      status: "open",
      startedAt: Date.now(),
      endedAt: null,
      winner: null,
      winners: [],
      weights: null,
      tasks: {},
      task: null,
      shieldLogs: []
    });
    return { id };
  }

  const d = db.draws.find(item => item.id === args.id);
  if (!d) refuse("找不到这轮抽签。", 404);

  if (op === "draw.task") {
    const winners = Array.isArray(d.winners) ? d.winners : (d.winner ? [d.winner] : []);
    if (d.status !== "drawn" || !winners.includes(actor.id)) refuse("只可处理自己抽中的任务。", 403);
    const next = args.next;
    if (!["accepted", "skipped", "done"].includes(next)) refuse("无效的任务状态。");
    d.tasks ??= {};
    const cur = d.tasks[actor.id] || d.task || "offered";
    if (cur === next) return { task: next };
    if (!(cur === "offered" && (next === "accepted" || next === "skipped")) && !(cur === "accepted" && next === "done")) {
      refuse("任务状态已变更，请查看当前记录。", 409);
    }
    d.tasks[actor.id] = next;
    if (d.winner === actor.id) d.task = next;
    if (next === "done" && d.rewardMerit > 0) {
      db.merit[actor.id] = Number(db.merit[actor.id] || 0) + d.rewardMerit;
    }
    return { task: next, earned: next === "done" ? d.rewardMerit : 0 };
  }

  if (op === "draw.shield") {
    const winners = Array.isArray(d.winners) ? d.winners : (d.winner ? [d.winner] : []);
    if (d.status !== "drawn" || !winners.includes(actor.id)) refuse("只有本轮中签人可使用免死金牌。", 403);
    const curTask = d.tasks?.[actor.id] || d.task || "offered";
    if (curTask !== "offered") refuse("任务已确认处理，无法再使用免死金牌。", 409);
    if (Number(db.shields?.[actor.id] || 0) < 1) refuse("你当前没有免死金牌，可用 30 功德分兑换。", 409);
    const remaining = d.entrants.filter(id => !winners.includes(id));
    if (!remaining.length) refuse("没有其他未中签的候选室友可供替补重抽。", 409);
    const { weights } = computeFairWeights(db, remaining, d.fairMode !== false);
    const [replacement] = weightedSample(remaining, weights, 1);
    db.shields[actor.id] = Number(db.shields[actor.id]) - 1;
    const nextWinners = winners.filter(id => id !== actor.id).concat(replacement);
    d.winners = nextWinners;
    d.winner = nextWinners[0];
    delete d.tasks[actor.id];
    d.tasks[replacement] = "offered";
    d.task = d.tasks[d.winner];
    d.shieldLogs ??= [];
    const repName = db.members.find(m => m.id === replacement)?.name || "室友";
    d.shieldLogs.push({
      byId: actor.id,
      byName: actor.name,
      replacementId: replacement,
      replacementName: repName,
      at: Date.now()
    });
    return { replacement, winners: nextWinners };
  }

  if (op === "draw.pick" && d.status === "drawn" && actor.id === d.creator) {
    return { winner: d.winner, winners: d.winners };
  }

  if (d.status !== "open") refuse("本轮抽签已结束，结果已永久存证不可重抽。", 409);

  if (op === "draw.enrol") {
    if (typeof args.joined !== "boolean") refuse("请选择参与或请假豁免。");
    const excuse = readText(args.excuse, 30, "请假理由", true);
    const has = d.entrants.includes(actor.id);
    if (args.joined !== has) {
      d.entrants = args.joined ? [...d.entrants, actor.id] : d.entrants.filter(id => id !== actor.id);
      d.rev++;
    }
    d.excuses ??= {};
    if (args.joined) delete d.excuses[actor.id];
    else d.excuses[actor.id] = excuse || "本轮请假";
    return { joined: args.joined };
  }

  if (actor.id !== d.creator) refuse("此操作由本轮发起人完成。", 403);

  if (op === "draw.cancel") {
    d.status = "cancelled";
    d.endedAt = Date.now();
    return { id: d.id };
  }

  if (op !== "draw.pick") refuse("未知抽签操作。", 404);
  if (args.rev !== d.rev) refuse("候选名单刚刚变更，请核对后再开奖。", 409);
  const need = Math.max(2, d.count || 1);
  if (d.entrants.length < need) refuse("至少需要 " + need + " 位候选室友才可开奖。", 409);

  const { weights } = computeFairWeights(db, d.entrants, d.fairMode !== false);
  const picked = weightedSample(d.entrants, weights, Math.min(d.count || 1, d.entrants.length));
  d.winners = picked;
  d.winner = picked[0];
  d.weights = weights;
  d.status = "drawn";
  d.tasks = {};
  for (const wid of picked) d.tasks[wid] = "offered";
  d.task = "offered";
  d.endedAt = Date.now();
  return { winner: d.winner, winners: d.winners };
}

function createRoomState(type, host, players, args) {
  if (type === "lady") {
    const rules = structuredClone(DEFAULT_LADY_RULES);
    if (args.rules && typeof args.rules === "object") {
      for (const r of RANKS) {
        if (args.rules[r]?.title) rules[r].title = readText(args.rules[r].title, 16, r + "规则名");
        if (args.rules[r]?.desc) rules[r].desc = readText(args.rules[r].desc, 80, r + "规则说明");
      }
    }
    return {
      deck: createDeck(),
      rules,
      queen: null,
      toilets: [],
      crazy: null,
      kingsDrawn: 0,
      kingAlert: false,
      lastCard: null,
      history: []
    };
  }
  if (type === "zhajinhua") {
    const allowedUnits = ["口饮料", "杯酒", "积分筹码", "功德分"];
    const unit = allowedUnits.includes(args.unit) ? args.unit : "口饮料";
    return {
      phase: "lobby",
      roundNo: 0,
      unit,
      ante: 1,
      currentBet: 1,
      pot: 0,
      turnId: null,
      rule235: args.rule235 !== false,
      winnerId: null,
      winnerName: "",
      logs: ["房间已开启（纯娱乐零真钱模式，单位：" + unit + "）"],
      seats: players.map(p => ({ id: p.id, name: p.name, chips: 50, bet: 0, seen: false, folded: false, cards: null }))
    };
  }
  if (type === "dice") {
    return {
      roundNo: 1,
      wildOne: true,
      revealed: false,
      revealedBy: "",
      cups: {}
    };
  }
  if (type === "undercover") {
    return {
      phase: "lobby",
      roundNo: 0,
      civilianWord: "",
      undercoverWord: "",
      undercoverIds: [],
      words: {},
      roles: {},
      alive: [],
      eliminated: [],
      votes: {},
      winnerSide: null,
      logs: ["等待室友加入后由房主发词开局"]
    };
  }
  if (type === "mostlikely") {
    const prompt = args.prompt ? readText(args.prompt, 60, "题目") : MOST_LIKELY_PROMPTS[randomInt(MOST_LIKELY_PROMPTS.length)];
    return {
      roundNo: 1,
      prompt,
      revealed: false,
      votes: {},
      topIds: []
    };
  }
  refuse("不支持的游戏类型。");
}

function advanceZjhTurn(s, fromId) {
  const activeSeats = s.seats.filter(seat => !seat.folded);
  if (activeSeats.length <= 1) {
    s.phase = "settled";
    const win = activeSeats[0] || s.seats[0];
    s.winnerId = win.id;
    s.winnerName = win.name;
    win.chips += s.pot;
    s.turnId = null;
    s.logs.unshift("🏆 本轮胜者：" + win.name + "，拿下底池 " + s.pot + " " + s.unit + "！");
    return;
  }
  const idx = s.seats.findIndex(seat => seat.id === fromId);
  for (let step = 1; step <= s.seats.length; step++) {
    const candidate = s.seats[(idx + step) % s.seats.length];
    if (!candidate.folded) {
      s.turnId = candidate.id;
      return;
    }
  }
}

function gameCommand(db, actor, op, args) {
  if (op === "game.create") {
    if (!isMember(db, actor)) refuse("仅寝室成员可创建联机游戏房。", 403);
    const type = args.type;
    if (!["lady", "zhajinhua", "dice", "undercover", "mostlikely"].includes(type)) refuse("请选择有效的游戏类型。");
    const defaultTitles = {
      lady: "小姐牌 · 酒桌局",
      zhajinhua: "趣味炸金花 · 娱乐桌",
      dice: "电子大话骰 · 联机盅",
      undercover: "谁是卧底 · 卧谈局",
      mostlikely: "谁最可能 · 默契局"
    };
    const title = readText(args.title || defaultTitles[type], 32, "房间名");
    const penaltyMode = ["tipsy", "soft", "dare"].includes(args.penaltyMode) ? args.penaltyMode : "soft";
    const stake = readText(args.stake, 40, "现实赌注", true);
    const autoJoinAll = args.autoJoinAll === true;
    const players = autoJoinAll
      ? db.members.map(m => ({ id: m.id, name: m.name, guest: false }))
      : [{ id: actor.id, name: actor.name, guest: false }];
    const room = {
      id: randomUUID(),
      type,
      title,
      hostId: actor.id,
      hostName: actor.name,
      penaltyMode,
      stake,
      status: "active",
      shareCode: randomBytes(16).toString("base64url"),
      players,
      state: createRoomState(type, actor, players, args),
      createdAt: Date.now(),
      updatedAt: Date.now()
    };
    db.gameRooms.unshift(room);
    db.gameRooms = db.gameRooms.slice(0, 16);
    return { id: room.id, shareCode: room.shareCode };
  }

  const room = (db.gameRooms || []).find(r => r.id === args.roomId);
  if (!room || !inRoomScope(actor, room)) refuse("找不到这个游戏房间。", 404);
  if (room.status === "ended" && op !== "game.archive") refuse("本场游戏已结束。", 409);

  room.updatedAt = Date.now();

  if (op === "game.join") {
    if (!room.players.some(p => p.id === actor.id)) {
      if (room.players.length >= 8) refuse("房间已满 8 人。", 409);
      room.players.push({ id: actor.id, name: actor.name, guest: actor.kind === "party" });
      if (room.type === "zhajinhua" && room.state.phase === "lobby") {
        room.state.seats.push({ id: actor.id, name: actor.name, chips: 50, bet: 0, seen: false, folded: false, cards: null });
      }
    }
    return { joined: true };
  }

  if (op === "game.end") {
    if (room.hostId !== actor.id && actor.kind !== "member") refuse("仅房主或寝室成员可结束房间。", 403);
    room.status = "ended";
    const summary = readText(args.summary || (room.title + " 已圆满散场"), 60, "结算摘要");
    db.gameHistory.unshift({
      id: randomUUID(),
      type: room.type,
      title: room.title,
      stake: room.stake,
      summary,
      players: room.players.map(p => p.name),
      at: Date.now()
    });
    db.gameHistory = db.gameHistory.slice(0, 30);
    for (const pl of room.players) {
      if (db.members.some(m => m.id === pl.id)) {
        db.merit[pl.id] = Number(db.merit[pl.id] || 0) + 5;
      }
    }
    return { ended: true };
  }

  if (op === "game.archive") {
    if (!isMember(db, actor)) refuse("仅寝室成员可关闭历史房间。", 403);
    room.status = "archived";
    return { archived: true };
  }

  if (!room.players.some(p => p.id === actor.id)) {
    if (room.players.length >= 8) refuse("房间已满 8 人。", 409);
    room.players.push({ id: actor.id, name: actor.name, guest: actor.kind === "party" });
  }

  // --- 1. 小姐牌 ---
  if (room.type === "lady") {
    const s = room.state;
    if (op === "game.lady.rules") {
      if (room.hostId !== actor.id) refuse("仅房主可修改 A~K 牌面规则。", 403);
      if (!args.rules || typeof args.rules !== "object") refuse("规则格式无效。");
      for (const r of RANKS) {
        if (args.rules[r]?.title) s.rules[r].title = readText(args.rules[r].title, 16, r + "规则名");
        if (args.rules[r]?.desc) s.rules[r].desc = readText(args.rules[r].desc, 80, r + "规则说明");
      }
      return { updated: true };
    }
    if (op === "game.lady.reset") {
      s.deck = createDeck();
      s.queen = null;
      s.toilets = [];
      s.crazy = null;
      s.kingsDrawn = 0;
      s.kingAlert = false;
      s.lastCard = null;
      s.history = [];
      return { remaining: 52 };
    }
    if (op === "game.lady.draw") {
      if (!s.deck.length) refuse("52 张牌已全部抽完，请点击“重新洗牌”再来一局！", 409);
      const card = s.deck.pop();
      const rule = s.rules[card.rank] || DEFAULT_LADY_RULES[card.rank];
      let special = "";
      s.kingAlert = false;
      if (card.rank === "2") {
        const prev = s.queen?.name;
        s.queen = { id: actor.id, name: actor.name };
        special = prev && prev !== actor.name
          ? "👑 陪喝小姐交接！" + actor.name + " 接替 " + prev + "（记得喝交接杯！）"
          : "👑 " + actor.name + " 成为本局陪喝小姐！";
      } else if (card.rank === "8") {
        s.toilets.push({ id: actor.id, name: actor.name });
        special = "🚻 " + actor.name + " 获得一张硬通货厕所牌！";
      } else if (card.rank === "10") {
        s.crazy = { id: actor.id, name: actor.name };
        special = "🤪 " + actor.name + " 变身神经病，谁搭理TA谁受罚！";
      } else if (card.rank === "K") {
        s.kingsDrawn++;
        if (s.kingsDrawn >= 4) {
          s.kingAlert = true;
          special = "💣 第 4 张 K 爆雷！" + actor.name + " 请喝光公杯地雷！";
        } else {
          special = "💣 已翻出第 " + s.kingsDrawn + " / 4 张 K，往公杯加料！";
        }
      }
      const entry = {
        ...card,
        byId: actor.id,
        byName: actor.name,
        ruleTitle: rule.title,
        ruleDesc: rule.desc,
        special,
        at: Date.now()
      };
      s.lastCard = entry;
      s.history.unshift(entry);
      return { card: entry, remaining: s.deck.length };
    }
    refuse("未知的小姐牌操作。", 404);
  }

  // --- 2. 趣味炸金花（纯娱乐积分/饮品版）---
  if (room.type === "zhajinhua") {
    const s = room.state;
    if (op === "game.zjh.start") {
      if (room.players.length < 2) refuse("至少需要 2 位玩家加入才能发牌。", 409);
      const deck = createDeck();
      const prevChips = new Map(s.seats.map(x => [x.id, x.chips]));
      s.roundNo++;
      s.phase = "playing";
      s.currentBet = s.ante;
      s.pot = 0;
      s.winnerId = null;
      s.winnerName = "";
      s.seats = room.players.map(p => {
        const chips = prevChips.get(p.id) ?? 50;
        s.pot += s.ante;
        return {
          id: p.id,
          name: p.name,
          chips: chips - s.ante,
          bet: s.ante,
          seen: false,
          folded: false,
          cards: [deck.pop(), deck.pop(), deck.pop()]
        };
      });
      s.turnId = s.seats[(s.roundNo - 1) % s.seats.length].id;
      s.logs.unshift("🎴 第 " + s.roundNo + " 局开始，全员下底注 " + s.ante + " " + s.unit + "，轮到 " + s.seats.find(x => x.id === s.turnId).name);
      return { roundNo: s.roundNo };
    }

    if (s.phase !== "playing") refuse("请先开始新的一局发牌。", 409);
    const me = s.seats.find(x => x.id === actor.id);
    if (!me || me.folded) refuse("你未参与本局或已弃牌。", 409);

    if (op === "game.zjh.peek") {
      me.seen = true;
      s.logs.unshift("👀 " + me.name + " 看牌了");
      return { cards: me.cards, handLabel: evaluateZjhHand(me.cards).label };
    }

    if (s.turnId !== actor.id) refuse("还没轮到你的回合。", 409);

    if (op === "game.zjh.fold") {
      me.folded = true;
      s.logs.unshift("🏳️ " + me.name + " 选择弃牌");
      advanceZjhTurn(s, actor.id);
      return { folded: true };
    }

    if (op === "game.zjh.call" || op === "game.zjh.raise") {
      if (op === "game.zjh.raise") {
        const step = Number(args.step) === 2 ? 2 : 1;
        s.currentBet = Math.min(10, s.currentBet + step);
      }
      const cost = me.seen ? s.currentBet * 2 : s.currentBet;
      me.chips -= cost;
      me.bet += cost;
      s.pot += cost;
      s.logs.unshift((op === "game.zjh.raise" ? "🔥 " : "🪙 ") + me.name + (me.seen ? " 明注" : " 闷注") + (op === "game.zjh.raise" ? "加注 " : "跟注 ") + cost + " " + s.unit);
      advanceZjhTurn(s, actor.id);
      return { pot: s.pot };
    }

    if (op === "game.zjh.compare") {
      const target = s.seats.find(x => x.id === args.targetId && !x.folded && x.id !== actor.id);
      if (!target) refuse("请选择一位未弃牌的对手比牌。");
      const cost = me.seen ? s.currentBet * 2 : s.currentBet;
      me.chips -= cost;
      me.bet += cost;
      s.pot += cost;
      const cmp = compareZjh(me.cards, target.cards, s.rule235);
      if (cmp > 0) {
        target.folded = true;
        s.logs.unshift("⚔️ " + me.name + " 找 " + target.name + " 比牌胜出，" + target.name + " 出局！");
      } else {
        me.folded = true;
        s.logs.unshift("⚔️ " + me.name + " 找 " + target.name + " 比牌落败，" + me.name + " 出局！");
      }
      advanceZjhTurn(s, actor.id);
      return { won: cmp > 0, pot: s.pot };
    }
    refuse("未知的炸金花操作。", 404);
  }

  // --- 3. 电子大话骰（联机骰盅）---
  if (room.type === "dice") {
    const s = room.state;
    if (op === "game.dice.roll") {
      if (s.revealed) refuse("本轮已开盅，请先开启下一轮再摇骰。", 409);
      s.cups[actor.id] = Array.from({ length: 5 }, () => randomInt(1, 7));
      return { dice: s.cups[actor.id] };
    }
    if (op === "game.dice.wild") {
      s.wildOne = !s.wildOne;
      return { wildOne: s.wildOne };
    }
    if (op === "game.dice.reveal") {
      const rolledCount = room.players.filter(p => (s.cups[p.id] || []).length === 5).length;
      if (rolledCount < 1) refuse("还没有人摇骰子哦。", 409);
      s.revealed = true;
      s.revealedBy = actor.name;
      return { revealed: true };
    }
    if (op === "game.dice.next") {
      s.roundNo++;
      s.revealed = false;
      s.revealedBy = "";
      s.cups = {};
      return { roundNo: s.roundNo };
    }
    refuse("未知的大话骰操作。", 404);
  }

  // --- 4. 谁是卧底 ---
  if (room.type === "undercover") {
    const s = room.state;
    if (op === "game.uc.start") {
      if (room.hostId !== actor.id) refuse("仅房主可发词开局。", 403);
      if (room.players.length < 3) refuse("谁是卧底至少需要 3 人加入房间。", 409);
      let civWord;
      let spyWord;
      if (args.civilianWord && args.undercoverWord) {
        civWord = readText(args.civilianWord, 12, "平民词");
        spyWord = readText(args.undercoverWord, 12, "卧底词");
        if (civWord === spyWord) refuse("平民词和卧底词不能相同。");
      } else {
        const pair = UNDERCOVER_PAIRS[randomInt(UNDERCOVER_PAIRS.length)];
        const flip = randomInt(2) === 1;
        civWord = flip ? pair[1] : pair[0];
        spyWord = flip ? pair[0] : pair[1];
      }
      const spyCount = room.players.length >= 6 ? 2 : 1;
      const shuffledIds = shuffle(room.players.map(p => p.id));
      const spies = shuffledIds.slice(0, spyCount);
      s.phase = "playing";
      s.roundNo = 1;
      s.civilianWord = civWord;
      s.undercoverWord = spyWord;
      s.undercoverIds = spies;
      s.words = {};
      s.roles = {};
      for (const pl of room.players) {
        const isSpy = spies.includes(pl.id);
        s.words[pl.id] = isSpy ? spyWord : civWord;
        s.roles[pl.id] = isSpy ? "undercover" : "civilian";
      }
      s.alive = room.players.map(p => p.id);
      s.eliminated = [];
      s.votes = {};
      s.winnerSide = null;
      s.logs = ["🕵️ 已秘密发词（" + room.players.length + " 人局，" + spyCount + " 名卧底），请轮流口头描述后投票！"];
      return { started: true };
    }

    if (s.phase !== "playing") refuse("游戏尚未开局或已结束。", 409);

    if (op === "game.uc.vote") {
      if (!s.alive.includes(actor.id)) refuse("你已出局，请耐心观战。", 409);
      if (!s.alive.includes(args.targetId) || args.targetId === actor.id) refuse("请投票给另一位存活玩家。");
      s.votes[actor.id] = args.targetId;
      return { voted: true };
    }

    if (op === "game.uc.settle") {
      if (room.hostId !== actor.id) refuse("由房主点击结算本轮投票。", 403);
      const tally = {};
      for (const target of Object.values(s.votes)) tally[target] = (tally[target] || 0) + 1;
      const entries = Object.entries(tally).sort((a, b) => b[1] - a[1]);
      if (!entries.length) refuse("还没有人投票，请大家先选出怀疑对象。", 409);
      if (entries.length > 1 && entries[0][1] === entries[1][1]) {
        s.votes = {};
        s.logs.unshift("⚖️ 第 " + s.roundNo + " 轮出现平票，无人出局，请重新描述并投票！");
        s.roundNo++;
        return { tie: true };
      }
      const outId = entries[0][0];
      const outPlayer = room.players.find(p => p.id === outId);
      const outRole = s.roles[outId];
      s.alive = s.alive.filter(id => id !== outId);
      s.eliminated.push({ id: outId, name: outPlayer.name, role: outRole, round: s.roundNo });
      s.votes = {};
      s.logs.unshift("🗳️ 第 " + s.roundNo + " 轮：" + outPlayer.name + " 最高票出局（身份：" + (outRole === "undercover" ? "卧底" : "平民") + "）");
      const spiesLeft = s.alive.filter(id => s.undercoverIds.includes(id)).length;
      if (spiesLeft === 0) {
        s.phase = "ended";
        s.winnerSide = "civilian";
        s.logs.unshift("🎉 卧底全部出局，平民阵营获胜！");
      } else if (s.alive.length <= spiesLeft + 1) {
        s.phase = "ended";
        s.winnerSide = "undercover";
        s.logs.unshift("🕶️ 卧底成功潜伏到最后，卧底阵营获胜！");
      } else {
        s.roundNo++;
      }
      return { outId, phase: s.phase, winnerSide: s.winnerSide };
    }
    refuse("未知的谁是卧底操作。", 404);
  }

  // --- 5. “谁最可能…”默契盲投 ---
  if (room.type === "mostlikely") {
    const s = room.state;
    if (op === "game.ml.vote") {
      if (s.revealed) refuse("本题已揭晓，请切下一题。", 409);
      if (!room.players.some(p => p.id === args.targetId)) refuse("请选择房间内的一位成员。");
      s.votes[actor.id] = args.targetId;
      return { voted: true };
    }
    if (op === "game.ml.reveal") {
      if (!Object.keys(s.votes).length) refuse("还没有人投票哦。", 409);
      const tally = {};
      for (const tid of Object.values(s.votes)) tally[tid] = (tally[tid] || 0) + 1;
      const maxVotes = Math.max(...Object.values(tally));
      s.topIds = Object.keys(tally).filter(id => tally[id] === maxVotes);
      s.revealed = true;
      return { topIds: s.topIds };
    }
    if (op === "game.ml.next") {
      s.roundNo++;
      s.prompt = args.prompt ? readText(args.prompt, 60, "题目") : MOST_LIKELY_PROMPTS[randomInt(MOST_LIKELY_PROMPTS.length)];
      s.revealed = false;
      s.votes = {};
      s.topIds = [];
      return { prompt: s.prompt };
    }
    refuse("未知的默契盲投操作。", 404);
  }

  refuse("未知的游戏操作。", 404);
}

function command(db, actor, op, args = {}) {
  if (!actor) refuse("请先取得参与身份。", 401);
  if (!args || typeof args !== "object") refuse("请求参数无效。");

  if (op === "merit.buyShield") {
    if (!isMember(db, actor)) refuse("仅寝室成员可兑换免死金牌。", 403);
    const cur = Number(db.merit?.[actor.id] || 0);
    if (cur < SHIELD_COST) refuse("功德分不足（需要 " + SHIELD_COST + " 分，当前 " + cur + " 分）。", 409);
    db.merit[actor.id] = cur - SHIELD_COST;
    db.shields[actor.id] = Number(db.shields?.[actor.id] || 0) + 1;
    return { merit: db.merit[actor.id], shields: db.shields[actor.id] };
  }

  if (op.startsWith("draw.")) return drawCommand(db, actor, op, args);
  if (op.startsWith("game.")) return gameCommand(db, actor, op, args);
  refuse("未知操作。", 404);
}

module.exports = {
  view,
  command,
  findShare,
  DEFAULT_LADY_RULES,
  UNDERCOVER_PAIRS,
  MOST_LIKELY_PROMPTS,
  evaluateZjhHand,
  compareZjh
};
