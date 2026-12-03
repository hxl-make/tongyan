(() => {
  "use strict";

  const a = () => window.app;
  const data = () => a().data;
  const esc = v => a().esc(String(v ?? ""));
  const members = () => data().room?.members || [];
  const actor = () => data().actor;
  const person = id => esc(members().find(m => m.id === id)?.name || "原室友");
  const isMember = () => actor()?.kind === "member";

  // ===== Shared Constants & Data =====
  const PENALTY_MODES = {
    tipsy: { icon: "🍺", label: "微醺小酌", sip: "喝一口酒", half: "喝半杯酒", full: "干一杯酒" },
    soft: { icon: "🥤", label: "饮料无酒精", sip: "喝一大口饮料", half: "喝半杯饮料/水", full: "干一杯特调饮料" },
    dare: { icon: "🎭", label: "搞笑大冒险", sip: "做 5 个深蹲或夸右边室友 10 秒", half: "模仿一位室友的经典口头禅", full: "清唱一首副歌或发一条沙雕动态" }
  };

  const DRAW_PRESETS = ["凑人头听讲座", "派寝室代表开会", "下楼拿外卖", "搬大件快递", "给饮水机换水", "留守等查寝/维修"];

  const DEFAULT_LADY_RULES = {
    A: { title: "指定牌", desc: "指定在座任意一人接受本轮惩罚" },
    "2": { title: "小姐牌（陪喝）", desc: "成为本局陪喝小姐并先自罚；此后任何人受罚都需叫TA一起陪喝，忘叫者翻倍！" },
    "3": { title: "逛三园", desc: "发起“逛三园”接龙（水果园/动物园/食堂菜园），卡壳或重复者受罚" },
    "4": { title: "摸鼻子", desc: "留作暗牌：之后随时悄悄摸鼻子，全场最后发现跟着摸鼻子的人受罚" },
    "5": { title: "照相机", desc: "留作暗牌：随时大喊“照相机！”，全场瞬间定格，先动或笑场者受罚" },
    "6": { title: "扭一扭", desc: "发起“一棵柳树扭一扭”递增接龙，动作或台词出错者受罚" },
    "7": { title: "逢七过", desc: "从自己开始报数，逢含 7 或 7 的倍数拍手喊“过”，喊错者受罚" },
    "8": { title: "厕所牌", desc: "全场硬通货！只有持有厕所牌的人才能去洗手间，他人需征得同意" },
    "9": { title: "自罚牌", desc: "最干脆的牌——抽中者爽快自罚一份" },
    "10": { title: "神经病牌", desc: "大喊“我是神经病”！直到下一张 10 出现前，谁搭理TA谁犯规受罚" },
    J: { title: "左边喝", desc: "抽牌者左手边的邻座室友接受惩罚" },
    Q: { title: "右边喝", desc: "抽牌者右手边的邻座室友接受惩罚" },
    K: { title: "埋地雷（公杯）", desc: "前 3 张 K 往公杯加料或定规矩，第 4 张 K 抽中者一锅端！" }
  };

  const SUITS = [
    { code: "S", symbol: "♠", color: "black" },
    { code: "H", symbol: "♥", color: "red" },
    { code: "C", symbol: "♣", color: "black" },
    { code: "D", symbol: "♦", color: "red" }
  ];
  const RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"];

  const PARTY_CARDS = {
    named: [
      "{A} 选一个平时最想吐槽的寝室习惯，有这个习惯的人{sip}！",
      "{A} 和 {B} 立刻猜拳三局两胜，输的人{half}。",
      "全场所有今天刷短视频超过 1 小时的人，陪 {A} 一起{sip}！",
      "{A} 说出一个自己最近新学的梗，如果 {B} 听不懂，{B}{sip}；听懂了则 {A}{sip}。",
      "所有单身的朋友举杯，和 {A} 互相送上真诚祝福并{sip}！",
      "{A} 用 5 秒钟夸出 {B} 的三个优点，卡壳就{half}。",
      "此刻手机电量最低的人和 {A} 碰杯并{sip}（立刻亮屏检查！）。",
      "{A} 指定一首歌，{B} 接唱下一句，接不上则{half}。",
      "全场微信步数今天最少的人{sip}，最多的人指定 {A} 或 {B}{sip}。",
      "如果明天全寝中了 500 万，{A} 觉得 {B} 最先会买什么？{B} 觉得不准就让 {A}{sip}！"
    ],
    never: [
      "我从来没有在早八课上睡着过",
      "我从来没有点外卖为了凑满减多买根本不想吃的东西",
      "我从来没有忘记带寝室钥匙被锁在门外",
      "我从来没有在期末考试前一晚通宵突击",
      "我从来没有戴着耳机听歌却发现手机根本没连上蓝牙",
      "我从来没有半夜两点在宿舍悄悄吃泡面或零食",
      "我从来没有把闹钟关掉说“再睡五分钟”结果一觉睡到中午",
      "我从来没有跟室友借了东西结果忘在自己书包里超过一周",
      "我从来没有在食堂打完饭才发现饭卡/手机忘带",
      "我从来没有嘴上说今晚一定早睡结果熬到了两点"
    ],
    truth: [
      "【真心话】进大学以来，你做过最社死的一件事是什么？",
      "【真心话】第一次见到各位室友时，你的第一印象和现在反差最大的是谁？",
      "【真心话】你手机相册里最近一张截图是什么内容？口述一下！",
      "【真心话】在座各位里，如果流落荒岛只能带一个人，你选谁？为什么？",
      "【大冒险】用播音腔深情朗读你最近发出去的一条微信聊天记录。",
      "【大冒险】给左边室友起一个今晚专属尊称，接下来三轮必须这么叫。",
      "【大冒险】模仿你最常去的一家食堂窗口阿姨/叔叔打饭的语气说三句话。",
      "【大冒险】做一个 10 秒钟的“早八迟到惊醒”无实物表演。",
      "【真心话】说出你藏在购物车里最奇葩的一件商品。",
      "【大冒险】让右边室友选一张表情包，现场还原那个表情拍张照（仅自己留念）！"
    ]
  };

  const RHYTHM_TOPICS = [
    "食堂最容易踩雷的菜", "宿舍必备神器", "熬夜时的借口", "大学里的神仙选修课/必修课",
    "水果园（常见水果）", "动物园（带毛的动物）", "奶茶店热门单品", "校门口小吃摊美食",
    "手机里最常用的 App", "考试前必拜的锦鲤/玄学", "放假回家必做的事", "动漫/电影经典角色"
  ];

  const LOCAL_UC_PAIRS = [
    ["早八", "满课"], ["食堂打饭", "点外卖"], ["宿管阿姨", "辅导员"], ["图书馆", "自习室"],
    ["空调", "电风扇"], ["奶茶", "咖啡"], ["熬夜赶DDL", "通宵开黑"], ["泡面", "螺蛳粉"],
    ["火锅", "烤肉"], ["可乐", "雪碧"], ["拖鞋", "洞洞鞋"], ["床帘", "眼罩"],
    ["考研", "考公"], ["剧本杀", "密室逃脱"], ["微信群", "QQ群"], ["西瓜", "哈密瓜"]
  ];

  // ===== Local Persistent In-Memory State (survives background poll) =====
  const ui = {
    hubTab: "all",
    penaltyMode: "soft",
    drawSubTab: "online", // online | wheel | finger
    wheelNames: null,
    wheelAngle: 0,
    wheelSpinning: false,
    wheelWinner: "",
    extraGuests: [],
    ladyLocal: null,
    ladyEditRules: false,
    diceTab: "liar", // liar | 789 | high | custom
    diceLocal: {
      liar: [1, 3, 4, 5, 6],
      covered: false,
      rolling: false,
      d789: [2, 5],
      cup789: 0,
      msg789: "点击摇两颗骰子：7 加料，8 喝半杯，9 干杯！",
      highCount: 2,
      highVals: [4, 6],
      highHistory: [],
      customFaces: ["喝一口", "喝半杯", "指定一人", "讲个八卦", "安全免罚", "全场陪喝"],
      customIdx: 0
    },
    roulette: {
      mode: "revolver", // revolver | mines
      bullet: Math.floor(Math.random() * 6),
      step: 0,
      boom: false,
      mines: [],
      mineBoom: false,
      mineSafeCount: 0,
      msg: "扣动扳机，6 发弹巢里有 1 发彩蛋雷！"
    },
    bomb: {
      min: 1,
      max: 100,
      secret: Math.floor(Math.random() * 98) + 2,
      over: false,
      turns: 0,
      msg: "安全区间 1 ~ 100，轮流输入数字，猜中炸弹者受罚！"
    },
    tipsy: {
      deck: "named", // named | never | truth
      text: "点击下方抽卡，自动代入寝室成员真实名字！",
      tag: "实名派对卡"
    },
    rhythm: {
      mode: "garden", // garden | seven
      topic: RHYTHM_TOPICS[0],
      sevenNum: 1,
      seconds: 3,
      running: false,
      timerId: null
    },
    localUc: null,
    localZjh: null
  };

  function getPlayerNames() {
    const base = members().map(m => m.name);
    const all = [...base, ...ui.extraGuests];
    return all.length ? all : ["室友A", "室友B", "室友C", "室友D"];
  }

  function shuffle(arr) {
    const c = [...arr];
    for (let i = c.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [c[i], c[j]] = [c[j], c[i]];
    }
    return c;
  }

  function makeDeck() {
    const deck = [];
    for (const s of SUITS) {
      for (let i = 0; i < RANKS.length; i++) {
        deck.push({ rank: RANKS[i], val: i === 0 ? 14 : i + 1, suit: s.code, symbol: s.symbol, color: s.color });
      }
    }
    return shuffle(deck);
  }

  function initLocalLady() {
    ui.ladyLocal = {
      deck: makeDeck(),
      rules: JSON.parse(JSON.stringify(DEFAULT_LADY_RULES)),
      turnIdx: 0,
      queen: null,
      toilets: [],
      crazy: null,
      kingsDrawn: 0,
      kingAlert: false,
      lastCard: null,
      history: []
    };
  }

  function initMines() {
    const bombIdx = Math.floor(Math.random() * 16);
    ui.roulette.mines = Array.from({ length: 16 }, (_, i) => ({ idx: i, isBomb: i === bombIdx, opened: false }));
    ui.roulette.mineBoom = false;
    ui.roulette.mineSafeCount = 0;
  }
  initMines();

  function evalZjhLocal(cards) {
    const vals = cards.map(c => c.val).sort((a, b) => b - a);
    const flush = cards[0].suit === cards[1].suit && cards[1].suit === cards[2].suit;
    const isA23 = vals[0] === 14 && vals[1] === 3 && vals[2] === 2;
    const straight = isA23 || (vals[0] === vals[1] + 1 && vals[1] === vals[2] + 1);
    const top = isA23 ? [3, 2, 1] : vals;
    if (vals[0] === vals[1] && vals[1] === vals[2]) return { cat: 6, label: "豹子", score: [6, ...vals] };
    if (flush && straight) return { cat: 5, label: "顺金", score: [5, ...top] };
    if (flush) return { cat: 4, label: "金花", score: [4, ...vals] };
    if (straight) return { cat: 3, label: "顺子", score: [3, ...top] };
    if (vals[0] === vals[1] || vals[1] === vals[2]) {
      const p = vals[1];
      const k = vals[0] === vals[1] ? vals[2] : vals[0];
      return { cat: 2, label: "对子", score: [2, p, k, 0] };
    }
    return { cat: 1, label: "单牌", score: [1, ...vals] };
  }

  function cmpZjhLocal(aCards, bCards) {
    const a = evalZjhLocal(aCards);
    const b = evalZjhLocal(bCards);
    for (let i = 0; i < 4; i++) if (a.score[i] !== b.score[i]) return a.score[i] > b.score[i] ? 1 : -1;
    return 0;
  }

  function startLocalZjh() {
    const deck = makeDeck();
    const myName = actor()?.name || "我";
    const others = members().filter(m => m.id !== actor()?.id).slice(0, 2).map(m => m.name);
    const bots = others.length >= 2 ? others : [others[0] || "阿远(陪玩)", "小满(陪玩)"];
    ui.localZjh = {
      phase: "playing",
      pot: 3,
      currentBet: 1,
      logs: ["🎴 练习桌发牌成功！全员下底注 1 口，你可以先闷牌跟注或点击“看牌”。"],
      winner: "",
      seats: [
        { id: "me", name: myName + "（我）", isBot: false, bet: 1, seen: false, folded: false, cards: [deck.pop(), deck.pop(), deck.pop()] },
        { id: "b1", name: bots[0], isBot: true, bet: 1, seen: false, folded: false, cards: [deck.pop(), deck.pop(), deck.pop()] },
        { id: "b2", name: bots[1], isBot: true, bet: 1, seen: false, folded: false, cards: [deck.pop(), deck.pop(), deck.pop()] }
      ]
    };
  }

  function runLocalZjhBots() {
    const z = ui.localZjh;
    if (!z || z.phase !== "playing") return;
    for (const bot of z.seats.filter(s => s.isBot && !s.folded)) {
      const active = z.seats.filter(s => !s.folded);
      if (active.length <= 1) break;
      const ev = evalZjhLocal(bot.cards);
      if (!bot.seen && Math.random() < 0.45) bot.seen = true;
      if (bot.seen && ev.cat === 1 && ev.score[1] < 10 && Math.random() < 0.45 && active.length > 2) {
        bot.folded = true;
        z.logs.unshift("🏳️ " + bot.name + " 看牌后摇摇头弃牌了");
      } else {
        const cost = bot.seen ? z.currentBet * 2 : z.currentBet;
        bot.bet += cost;
        z.pot += cost;
        z.logs.unshift("🪙 " + bot.name + (bot.seen ? " 明注跟了 " : " 闷注跟了 ") + cost);
      }
    }
    const left = z.seats.filter(s => !s.folded);
    if (left.length <= 1) {
      z.phase = "settled";
      z.winner = left[0].name;
      z.logs.unshift("🏆 " + z.winner + " 拿下全部底池 " + z.pot + "！");
      a().sfx("win");
    }
  }

  // ===== Render Helpers =====
  function renderPenaltyBar() {
    return '<div class="mode-switch" role="group" aria-label="惩罚模式">' +
      Object.entries(PENALTY_MODES).map(([k, v]) =>
        '<button type="button" data-gm="penaltyMode" data-val="' + k + '" class="' + (ui.penaltyMode === k ? "active" : "") + '">' + v.icon + " " + v.label + "</button>"
      ).join("") + "</div>";
  }

  function renderCard(card, faceDown = false, sm = false) {
    const cls = "poker-card" + (sm ? " sm" : "") + (faceDown ? " back" : card.color === "red" ? " red" : "");
    if (faceDown) return '<div class="' + cls + '" aria-label="暗牌"></div>';
    return '<div class="' + cls + '">' +
      '<div class="poker-corner"><span>' + esc(card.rank) + "</span><span>" + card.symbol + "</span></div>" +
      '<div class="poker-center">' + card.symbol + "</div>" +
      '<div class="poker-corner bottom"><span>' + esc(card.rank) + "</span><span>" + card.symbol + "</span></div>" +
      "</div>";
  }

  function renderDie(val, rolling = false, sm = false) {
    const map = {
      1: [4],
      2: [0, 8],
      3: [0, 4, 8],
      4: [0, 2, 6, 8],
      5: [0, 2, 4, 6, 8],
      6: [0, 2, 3, 5, 6, 8]
    };
    const dots = map[val] || [4];
    const isRed = val === 1 || val === 4;
    let cells = "";
    for (let i = 0; i < 9; i++) {
      if (dots.includes(i)) {
        cells += '<span class="pip' + (isRed ? " red" : "") + (val === 1 ? " big" : "") + '"></span>';
      } else {
        cells += "<span></span>";
      }
    }
    return '<div class="die' + (rolling ? " rolling" : "") + (sm ? " sm" : "") + '" aria-label="骰子 ' + val + ' 点">' + cells + "</div>";
  }

  function renderWheelSvg(list, angle) {
    const colors = ["#006A60", "#E07A00", "#3F51B5", "#D32F2F", "#2E7D32", "#7B1FA2", "#0277BD", "#C2185B"];
    const n = Math.max(2, list.length);
    const step = 360 / n;
    let slices = "";
    for (let i = 0; i < n; i++) {
      const a0 = (i * step - 90) * Math.PI / 180;
      const a1 = ((i + 1) * step - 90) * Math.PI / 180;
      const x0 = 150 + 144 * Math.cos(a0);
      const y0 = 150 + 144 * Math.sin(a0);
      const x1 = 150 + 144 * Math.cos(a1);
      const y1 = 150 + 144 * Math.sin(a1);
      const large = step > 180 ? 1 : 0;
      const mid = ((i + 0.5) * step - 90) * Math.PI / 180;
      const tx = 150 + 92 * Math.cos(mid);
      const ty = 150 + 92 * Math.sin(mid);
      const rot = (i + 0.5) * step;
      slices += '<path d="M150,150 L' + x0.toFixed(1) + "," + y0.toFixed(1) + " A144,144 0 " + large + ",1 " + x1.toFixed(1) + "," + y1.toFixed(1) + ' Z" fill="' + colors[i % colors.length] + '" stroke="#FFFFFF" stroke-width="2"/>' +
        '<text x="' + tx.toFixed(1) + '" y="' + ty.toFixed(1) + '" fill="#FFFFFF" font-size="14" font-weight="700" text-anchor="middle" dominant-baseline="middle" transform="rotate(' + rot.toFixed(1) + " " + tx.toFixed(1) + " " + ty.toFixed(1) + ')">' + esc(list[i].slice(0, 5)) + "</text>";
    }
    return '<svg class="wheel-svg" id="wheelSvg" viewBox="0 0 300 300" style="transform:rotate(' + angle + 'deg)">' +
      slices + '<circle cx="150" cy="150" r="24" fill="#FFFFFF" stroke="#006A60" stroke-width="3"/><text x="150" y="154" text-anchor="middle" font-size="13" font-weight="800" fill="#006A60">抽!</text></svg>';
  }

  function backToHub() {
    return "";
  }

  function dinnerSplitFooter() {
    return isMember()
      ? '<button type="button" class="btn secondary block" data-go="ledger">🍻 聚餐散场？去记一笔 AA 账单 →</button>'
      : "";
  }

  function renderPlayersBar() {
    const names = getPlayerNames();
    return '<div class="stack" style="gap:8px;"><div class="row">' +
      names.map(n => '<span class="pill">' + esc(n) + "</span>").join("") +
      '</div><form data-gm-form="addGuest" class="row"><input name="guest" maxlength="10" placeholder="加联谊/串门朋友名" style="flex:1;min-height:36px;padding:4px 10px;font-size:13px;"><button type="submit" class="btn secondary sm">+ 加人</button></form></div>';
  }

  // ===== Home Widget (unused in minimal Home, kept exported) =====
  function homeWidget() { return ""; }

  // ===== 1. Game Center Hub (Clean 2-Column Material 3 Grid) =====
  function hub() {
    const rooms = (data().gameRooms || []).filter(r => r.status === "active");
    const hist = data().gameHistory || [];
    const catalog = [
      { id: "draw", cat: "draw", featured: true, icon: "🎯", title: "天选打工人", desc: "防连黑抽人 · 转盘/指尖" },
      { id: "lady", cat: "party", featured: true, icon: "🃏", title: "小姐牌", desc: "52张酒令 · 状态实时追" },
      { id: "zhajinhua", cat: "party", featured: true, icon: "🎴", title: "趣味炸金花", desc: "饮品积分博弈 · 零真钱" },
      { id: "dice", cat: "party", featured: true, icon: "🎲", title: "摇骰子", desc: "大话骰 · 789 · 比大小" },
      { id: "roulette", cat: "party", icon: "💣", title: "轮盘与踩雷", desc: "6发弹巢 · 16宫格暗雷" },
      { id: "bomb", cat: "party", icon: "🔢", title: "数字炸弹", desc: "1~100 自动缩圈排雷" },
      { id: "tipsy", cat: "party", icon: "🥂", title: "微醺实名卡", desc: "代入室友名 · 真心话" },
      { id: "rhythm", cat: "party", icon: "⏱️", title: "口令裁判", desc: "逛三园 · 逢七过倒计时" },
      { id: "undercover", cat: "dorm", icon: "🕵️", title: "谁是卧底", desc: "校园热梗 · 联机/传机" },
      { id: "mostlikely", cat: "dorm", icon: "👑", title: "谁最可能", desc: "寝室默契匿名盲投" }
    ];

    const filtered = ui.hubTab === "all" ? catalog : catalog.filter(c => c.cat === ui.hubTab);
    const tabs = [
      { id: "all", label: "全部" },
      { id: "draw", label: "🎯 抽签" },
      { id: "party", label: "🍻 酒局" },
      { id: "dorm", label: "🛋️ 卧谈" }
    ];

    return '<div class="gm-wrap">' +
      '<div class="gm-merit-bar">' +
      '<div class="gm-merit-nums"><div><small>寝室功德</small><b>' + (data().myMerit || 0) + '</b></div><div><small>免死金牌</small><b>🛡️ ' + (data().myShields || 0) + "</b></div></div>" +
      '<button type="button" class="btn warm sm" data-gm="buyShield" ' + ((data().myMerit || 0) < (data().shieldCost || 30) ? "disabled" : "") + ">30分换金牌</button></div>" +

      (rooms.length
        ? '<section class="panel stack"><div class="split"><h2>进行中联机房</h2><span class="pill primary">' + rooms.length + "</span></div>" +
          rooms.map(r =>
            '<div class="item-row"><div><strong>' + esc(r.title) + '</strong> <small class="muted">' + r.players.length + "人</small></div>" +
            '<div class="row"><button type="button" class="btn primary sm" data-go="partyroom" data-go-id="' + esc(r.id) + '">进入</button>' +
            (r.shareCode ? '<button type="button" class="btn secondary sm" data-gm="shareParty" data-code="' + esc(r.shareCode) + '">邀人</button>' : "") + "</div></div>"
          ).join("") + "</section>"
        : "") +

      '<div class="gm-tabs">' + tabs.map(t =>
        '<button type="button" class="gm-tab ' + (ui.hubTab === t.id ? "active" : "") + '" data-gm="hubTab" data-val="' + t.id + '">' + t.label + "</button>"
      ).join("") + "</div>" +

      '<div class="gm-grid">' + filtered.map(c =>
        '<button type="button" class="gm-card ' + (c.featured ? "featured" : "") + '" data-go="' + c.id + '">' +
        '<div class="gm-card-head"><span class="gm-card-icon">' + c.icon + "</span>" + (c.featured ? '<span class="pill primary">热门</span>' : "") + "</div>" +
        "<div><h3>" + esc(c.title) + "</h3><p>" + esc(c.desc) + "</p></div></button>"
      ).join("") + "</div>" +

      (hist.length
        ? '<section class="panel stack"><h2>最近战绩</h2>' +
          hist.slice(0, 4).map(h =>
            '<div class="item-row"><div><strong>' + esc(h.title) + '</strong><br><small class="muted">' + esc(h.summary) + " · " + esc(a().fmtTime(h.at)) + "</small></div></div>"
          ).join("") + "</section>"
        : "") +
      "</div>";
  }

  // ===== 2. 天选打工人 (Online Fair Draw + Local Wheel + Finger Arena) =====
  function drawPage() {
    const rounds = data().draws || [];
    const open = rounds.find(r => r.status === "open");
    const past = rounds.filter(r => r.status !== "open");
    const me = actor().id;
    const labelTask = { offered: "待本人决定", accepted: "已接为待办", skipped: "已跳过", done: "已完成" };

    let body = "";
    if (ui.drawSubTab === "online") {
      if (open) {
        const joined = open.entrants.includes(me);
        const attrs = 'data-id="' + esc(open.id) + '"';
        body = '<section class="panel stack"><div class="split"><h2>' + esc(open.name) + '</h2><span class="pill warn">' +
          (open.fairMode ? "防大冤种公平权重" : "纯等概率随机") + " · 抽 " + (open.count || 1) + " 人</span></div>" +
          '<p class="muted">' + person(open.creator) + " 发起 · 顶锅完成奖励 +" + (open.rewardMerit || 20) + " 功德分 · 当前 " + open.entrants.length + " 人在候选池</p>" +
          '<ul class="co-people">' + members().map(m => {
            const inPool = open.entrants.includes(m.id);
            const exc = open.excuses?.[m.id];
            return "<li><span>" + esc(m.name) + (m.id === me ? "<small>我</small>" : "") + "</span>" +
              '<span class="' + (inPool ? "co-yes" : "muted") + '">' + (inPool ? "在候选池中" : "已请假" + (exc ? "（" + esc(exc) + "）" : "")) + "</span></li>";
          }).join("") + "</ul>" +
          '<div class="row">' +
          (joined
            ? '<button type="button" class="btn secondary" data-gm="drawLeave" ' + attrs + ">我有事请假豁免</button>"
            : '<button type="button" class="btn primary" data-gm="drawJoin" ' + attrs + ">加入候选池</button>") +
          (open.creator === me
            ? '<button type="button" class="btn primary" data-gm="drawPick" ' + attrs + ' data-rev="' + open.rev + '" ' + (open.entrants.length < Math.max(2, open.count || 1) ? "disabled" : "") + ">锁定名单并正式开奖（不可重抽）</button>" +
              '<button type="button" class="btn danger sm" data-gm="drawCancel" ' + attrs + ">取消本轮</button>"
            : "") +
          "</div></section>";
      } else {
        body = '<section class="panel stack"><h2>发起一轮「天选打工人」抽签</h2>' +
          '<div class="row">' + DRAW_PRESETS.map(p => '<button type="button" class="status-chip" data-gm="fillDraw" data-val="' + esc(p) + '">' + esc(p) + "</button>").join("") + "</div>" +
          '<form data-gm-form="drawCreate" data-after="' + esc(rounds[0]?.id || "") + '" class="co-form">' +
          '<label class="field">什么活动 / 任务大家都不想去？<input name="name" id="drawNameInput" required maxlength="40" placeholder="例如：凑人头听学院讲座 / 派代表开会"></label>' +
          '<div class="co-times">' +
          '<label class="field">抽取人数<select name="count"><option value="1">抽 1 人</option><option value="2">抽 2 人</option><option value="3">抽 3 人</option></select></label>' +
          '<label class="field">入池方式<select name="mode"><option value="all">全寝入池（可请假）</option><option value="voluntary">自愿报名入池</option></select></label>' +
          "</div>" +
          '<label class="aa-check" style="width:fit-content;"><input type="checkbox" name="fairMode" checked>开启「防大冤种」公平权重（近期顶过锅的室友概率减半）</label>' +
          '<button type="submit" class="btn primary">发起防作弊抽签</button></form></section>';
      }

      if (past.length) {
        body += '<section class="panel stack"><h2>不可撤销公示存证记录</h2>' +
          past.map(d => {
            const ws = Array.isArray(d.winners) && d.winners.length ? d.winners : (d.winner ? [d.winner] : []);
            const isWin = ws.includes(me);
            const myTask = d.tasks?.[me] || (d.winner === me ? d.task : null);
            const canShield = d.status === "drawn" && isWin && myTask === "offered" && (data().myShields || 0) > 0 && d.entrants.length > ws.length;
            return '<div class="item-row" style="display:grid;gap:6px;"><div class="split"><strong>' + esc(d.name) + '</strong><span class="pill">' +
              (d.status === "cancelled" ? "已取消" : (d.fairMode ? "公平加权" : "纯随机")) + "</span></div>" +
              (d.status === "drawn"
                ? '<div>🎯 天选打工人：' + ws.map(id => '<b style="color:var(--orange);margin-right:8px;">' + person(id) + "（" + labelTask[d.tasks?.[id] || d.task || "offered"] + "）</b>").join("") + "</div>" +
                  '<small class="muted">候选池：' + d.entrants.map(person).join("、") + " · 完成奖励 +" + (d.rewardMerit || 20) + " 功德分</small>" +
                  ((d.shieldLogs || []).length ? d.shieldLogs.map(sl => '<div class="co-notice warm">🛡️ ' + esc(sl.byName) + " 发动了免死金牌！替补重抽选中：<b>" + esc(sl.replacementName) + "</b></div>").join("") : "") +
                  (isWin && myTask === "offered"
                    ? '<div class="row">' +
                      '<button type="button" class="btn primary sm" data-gm="drawTask" data-id="' + esc(d.id) + '" data-next="accepted">认领去顶锅</button>' +
                      (canShield ? '<button type="button" class="btn warm sm" data-gm="drawShield" data-id="' + esc(d.id) + '">🛡️ 发动免死金牌重抽</button>' : "") +
                      '<button type="button" class="btn secondary sm" data-gm="drawTask" data-id="' + esc(d.id) + '" data-next="skipped">这次跳过</button></div>'
                    : isWin && myTask === "accepted"
                      ? '<div><button type="button" class="btn primary sm" data-gm="drawTask" data-id="' + esc(d.id) + '" data-next="done">我已完成（领取 +' + (d.rewardMerit || 20) + " 功德分）</button></div>"
                      : "")
                : "") +
              '<small class="muted">存证时间：' + esc(a().fmtTime(d.endedAt)) + " · " + person(d.creator) + " 发起（第 1 次正式抽取，不可篡改）</small></div>";
          }).join("") + "</section>";
      }
    } else if (ui.drawSubTab === "wheel") {
      const list = ui.wheelNames && ui.wheelNames.length >= 2 ? ui.wheelNames : getPlayerNames();
      const fullList = list.length >= 2 ? list : ["室友A", "室友B", "室友C", "室友D"];
      body = '<section class="felt-table"><div class="split"><div><h2>🎡 命运大转盘（单机围观）</h2><p class="muted">不用等全员打开手机，围在一块直接转出天选打工人！</p></div>' +
        '<button type="button" class="btn warm" id="spinWheelBtn" data-gm="spinWheel">开始旋转！</button></div>' +
        '<div class="wheel-wrap"><div class="wheel-pointer"></div>' + renderWheelSvg(fullList, ui.wheelAngle) +
        (ui.wheelWinner ? '<div class="lady-rule-box" style="text-align:center;"><h3>🎯 恭喜天选打工人诞生！</h3><b style="font-size:24px;color:var(--green);">' + esc(ui.wheelWinner) + "</b></div>" : "") +
        "</div>" +
        '<form data-gm-form="wheelNames" class="row"><input name="names" value="' + esc(fullList.join("，")) + '" placeholder="用逗号分隔候选名字" style="flex:1;"><button type="submit" class="btn secondary sm">更新转盘名单</button></form></section>';
    } else {
      body = '<section class="felt-table"><div class="split"><div><h2>👆 多人同屏指尖锁人</h2><p class="muted">2~6 人同时把手指按在下方绿色区域不放，3 秒倒计时闪电锁定倒霉蛋！</p></div>' +
        '<button type="button" class="btn secondary sm" id="simFingerBtn">桌面演示：模拟加手指</button></div>' +
        '<div class="finger-arena" id="fingerArena"><div id="fingerMsg"><strong>请 2 人及以上同时按住这里</strong><br><small>手机端支持真多点触控；电脑端可点右上角“模拟加手指”体验</small></div></div></section>';
    }

    return '<div class="gm-wrap">' +
      '<div class="split"><span class="muted">防连黑加权 · 不可重抽存证</span><span class="pill gold">免死金牌 🛡️ ' + (data().myShields || 0) + "</span></div>" +
      '<div class="gm-tabs">' +
      '<button type="button" class="gm-tab ' + (ui.drawSubTab === "online" ? "active" : "") + '" data-gm="drawTab" data-val="online">📋 联机存证抽签</button>' +
      '<button type="button" class="gm-tab ' + (ui.drawSubTab === "wheel" ? "active" : "") + '" data-gm="drawTab" data-val="wheel">🎡 命运转盘</button>' +
      '<button type="button" class="gm-tab ' + (ui.drawSubTab === "finger" ? "active" : "") + '" data-gm="drawTab" data-val="finger">👆 指尖锁人</button>' +
      "</div>" + body + "</div>";
  }

  // ===== 3. 小姐牌 (Local Instant Table + One-click LAN Room) =====
  function ladyPage() {
    if (!ui.ladyLocal) initLocalLady();
    const s = ui.ladyLocal;
    const players = getPlayerNames();
    const curName = players[s.turnIdx % players.length];
    const pm = PENALTY_MODES[ui.penaltyMode];

    return '<div class="gm-wrap">' + renderPenaltyBar() +
      (isMember() ? '<button type="button" class="btn tonal block" data-gm="createOnline" data-type="lady">🔥 开一局寝室多机联机小姐牌</button>' : "") +
      '<section class="felt-table">' +
      '<div class="lady-status-bar">' +
      '<div class="lady-chip' + (s.queen ? " alert" : "") + '"><small>👑 陪喝小姐 (2)</small><b>' + esc(s.queen || "暂未诞生") + "</b></div>" +
      '<div class="lady-chip"><small>🚻 厕所牌 (8)</small><b>' + esc(s.toilets.length ? s.toilets.join("、") : "无人持有") + "</b></div>" +
      '<div class="lady-chip' + (s.crazy ? " alert" : "") + '"><small>🤪 神经病 (10)</small><b>' + esc(s.crazy || "暂无") + "</b></div>" +
      '<div class="lady-chip' + (s.kingsDrawn >= 3 ? " alert" : "") + '"><small>💣 公杯 K 进度</small><b>' + s.kingsDrawn + " / 4" + (s.kingsDrawn === 3 ? " ⚠️" : "") + "</b></div>" +
      "</div>" +

      '<div class="split"><span class="pill gold">轮到：' + esc(curName) + '</span><span class="muted">剩余 ' + s.deck.length + " / 52 张</span></div>" +

      '<div class="card-stage">' +
      (s.lastCard ? renderCard(s.lastCard, false, false) : renderCard({}, true, false)) +
      (s.lastCard
        ? '<div class="lady-rule-box"><h3>' + esc(s.lastCard.rank) + " · " + esc(s.lastCard.ruleTitle) + "（" + esc(s.lastCard.byName) + "）</h3><p>" + esc(s.lastCard.ruleDesc) + "</p>" +
          '<p class="muted" style="margin-top:4px;">尺度：' + esc(pm.sip) + " / " + esc(pm.full) + "</p>" +
          (s.lastCard.special ? '<div class="lady-special">' + esc(s.lastCard.special) + "</div>" : "") + "</div>"
        : '<div class="lady-rule-box"><h3>52 张牌已洗好</h3><p>轮流点下方按钮翻牌，顶部自动追踪陪喝小姐、厕所牌、神经病与 K 进度。</p></div>') +
      "</div>" +

      '<div class="row"><button type="button" class="btn warm" style="flex:1;" data-gm="ladyLocalDraw" ' + (!s.deck.length ? "disabled" : "") + '>🃏 替 ' + esc(curName) + ' 翻一张牌</button>' +
      '<button type="button" class="btn secondary sm" data-gm="ladyLocalReset">重洗</button></div>' +

      (s.history.length ? '<div class="gm-log">' + s.history.slice(0, 4).map(h => "<div>" + esc(h.byName) + " 翻出 <b>" + h.symbol + esc(h.rank) + "（" + esc(h.ruleTitle) + "）</b></div>").join("") + "</div>" : "") +
      "</section>" +

      '<section class="panel">' + renderPlayersBar() + "</section>" +
      '<details class="md-expand"' + (ui.ladyEditRules ? " open" : "") + '><summary><span>⚙️ 自定义 A~K 十三张牌规则</span></summary>' +
      '<div class="md-expand-body"><form data-gm-form="ladyLocalRules" class="stack">' +
      RANKS.map(r => '<div class="mla-pair"><label class="field">' + r + ' 标题<input name="t_' + r + '" maxlength="16" value="' + esc(s.rules[r].title) + '"></label>' +
        '<label class="field">说明<input name="d_' + r + '" maxlength="80" value="' + esc(s.rules[r].desc) + '"></label></div>').join("") +
      '<button type="submit" class="btn primary block">保存规则</button></form></div></details>' +
      dinnerSplitFooter() + "</div>";
  }

  // ===== 4. 趣味炸金花 (LAN Multiplayer + Local Practice Table) =====
  function zjhPage() {
    if (!ui.localZjh) startLocalZjh();
    const z = ui.localZjh;
    const me = z.seats[0];
    const activeBots = z.seats.filter(s => s.isBot && !s.folded);

    return '<div class="gm-wrap">' +
      '<span class="pill gold">纯饮品/免费积分娱乐版 · 严禁现金交易</span>' +
      (isMember()
        ? '<details class="md-expand"><summary><span>🔥 创建 2~6 人局域网联机牌桌</span></summary><div class="md-expand-body">' +
          '<form data-gm-form="createZjhOnline" class="stack">' +
          '<select name="unit"><option value="口饮料">单位：口饮料（无酒精）</option><option value="杯酒">单位：杯酒（微醺）</option><option value="积分筹码">单位：免费积分</option><option value="功德分">单位：寝室功德分</option></select>' +
          '<input name="stake" maxlength="36" placeholder="可选赌注（如：输家倒垃圾）">' +
          '<button type="submit" class="btn primary block">创建联机房间</button></form></div></details>'
        : "") +

      '<section class="felt-table"><div class="split"><div><h2>单机练习桌</h2><small class="muted">豹子 &gt; 顺金 &gt; 金花 &gt; 顺子 &gt; 对子</small></div>' +
      '<button type="button" class="btn warm sm" data-gm="zjhLocalRestart">重新发牌</button></div>' +
      '<div class="zjh-pot"><span>底池 <b>' + z.pot + " 口</b></span><span>闷 " + z.currentBet + " / 明 " + (z.currentBet * 2) + "</span>" +
      (z.winner ? '<span class="pill gold">🏆 ' + esc(z.winner) + "</span>" : "") + "</div>" +

      '<div class="zjh-seats">' + z.seats.map(seat => {
        const show = z.phase === "settled" || (!seat.isBot && seat.seen);
        return '<div class="zjh-seat ' + (seat.folded ? "folded" : !seat.isBot && z.phase === "playing" ? "turn" : "") + '">' +
          '<div class="split"><strong>' + esc(seat.name) + '</strong><span class="pill">' + (seat.folded ? "已弃牌" : seat.seen ? "已看牌" : "闷牌") + "</span></div>" +
          '<div class="zjh-seat-cards">' + seat.cards.map(c => renderCard(c, !show, true)).join("") + "</div>" +
          '<div class="split"><small>投入 ' + seat.bet + "</small><small>" + (show ? evalZjhLocal(seat.cards).label : "暗牌") + "</small></div></div>";
      }).join("") + "</div>" +

      (z.phase === "playing" && !me.folded
        ? '<div class="row">' +
          (!me.seen ? '<button type="button" class="btn warm sm" data-gm="zjhLocalPeek">👀 看牌</button>' : "") +
          '<button type="button" class="btn primary sm" data-gm="zjhLocalCall">' + (me.seen ? "明跟 (" + (z.currentBet * 2) + ")" : "闷跟 (" + z.currentBet + ")") + "</button>" +
          '<button type="button" class="btn secondary sm" data-gm="zjhLocalRaise">加注</button>' +
          activeBots.map(b => '<button type="button" class="btn warm sm" data-gm="zjhLocalCompare" data-target="' + b.id + '">比 ' + esc(b.name) + "</button>").join("") +
          '<button type="button" class="btn danger sm" data-gm="zjhLocalFold">弃牌</button>' +
          "</div>"
        : "") +

      '<div class="gm-log">' + z.logs.slice(0, 4).map(l => "<div>" + esc(l) + "</div>").join("") + "</div></section>" +
      dinnerSplitFooter() + "</div>";
  }

  // ===== 5. 全能摇骰子工具箱 (4 合 1) =====
  function dicePage() {
    const d = ui.diceLocal;
    const pm = PENALTY_MODES[ui.penaltyMode];
    let panel = "";

    if (ui.diceTab === "liar") {
      panel = '<section class="felt-table"><div class="split"><div><h2>🎲 电子大话骰（吹牛摇盅）</h2><p class="muted">点击“摇骰子”或直接摇晃手机！摇完点“盖住骰盅”，按住骰盅即可偷看防旁边窥屏。</p></div>' +
        (isMember() ? '<button type="button" class="btn warm sm" data-gm="createOnline" data-type="dice">开联机骰盅（自动算点）</button>' : "") + "</div>" +
        '<div class="dice-tray" id="diceTray">' +
        d.liar.map(v => renderDie(v, d.rolling)).join("") +
        (d.covered ? '<div class="dice-cup-cover" id="diceCupCover">🔒 骰盅已盖好 · 按住不放可偷看点数</div>' : "") +
        "</div>" +
        '<div class="row" style="justify-content:center;">' +
        '<button type="button" class="btn warm" data-gm="diceRollLiar">🎲 摇一摇（5颗）</button>' +
        '<button type="button" class="btn secondary" data-gm="diceToggleCover">' + (d.covered ? "🔓 掀开骰盅亮牌" : "🔒 盖住骰盅防偷看") + "</button>" +
        "</div></section>";
    } else if (ui.diceTab === "789") {
      const sum = d.d789[0] + d.d789[1];
      panel = '<section class="felt-table"><div class="split"><div><h2>🍻 789 摇骰子</h2><p class="muted">一部手机传着摇：和为 7 加酒/加饮料，和为 8 喝半杯，和为 9 全干！</p></div>' +
        '<span class="pill gold">公杯已加料：' + d.cup789 + " 次</span></div>" +
        '<div class="dice-tray">' + d.d789.map(v => renderDie(v, d.rolling)).join("") + "</div>" +
        '<div class="lady-rule-box" style="text-align:center;"><h3>当前点数和：' + sum + ' 点</h3><p style="font-weight:700;font-size:17px;">' + esc(d.msg789) + "</p></div>" +
        '<div class="row" style="justify-content:center;"><button type="button" class="btn warm" data-gm="diceRoll789">🎲 摇 789 骰子</button>' +
        '<button type="button" class="btn secondary sm" data-gm="diceReset789">清空公杯</button></div></section>';
    } else if (ui.diceTab === "high") {
      const sum = d.highVals.reduce((x, y) => x + y, 0);
      const isLeopard = d.highVals.length >= 2 && d.highVals.every(v => v === d.highVals[0]);
      panel = '<section class="felt-table"><div class="split"><div><h2>⚡ 摇骰子比大小</h2><p class="muted">每人轮流摇一轮，点数最小者' + esc(pm.sip) + "，摇出豹子全场陪喝！</p></div>" +
        '<div class="row"><button type="button" class="btn secondary sm" data-gm="diceHighCount" data-val="1">1颗</button><button type="button" class="btn secondary sm" data-gm="diceHighCount" data-val="2">2颗</button><button type="button" class="btn secondary sm" data-gm="diceHighCount" data-val="3">3颗</button></div></div>' +
        '<div class="dice-tray">' + d.highVals.map(v => renderDie(v, d.rolling)).join("") + "</div>" +
        '<div class="lady-rule-box" style="text-align:center;"><h3>本轮点数：' + sum + " 点" + (isLeopard ? " 🔥 豹子全场陪喝！" : "") + "</h3></div>" +
        '<div class="row" style="justify-content:center;"><button type="button" class="btn warm" data-gm="diceRollHigh">🎲 摇骰比大小</button></div>' +
        (d.highHistory.length ? '<div class="gm-log">' + d.highHistory.slice(0, 6).map(h => "<div>" + esc(h) + "</div>").join("") + "</div>" : "") + "</section>";
    } else {
      panel = '<section class="felt-table"><h2>🎁 自定义惩罚骰子</h2><p class="muted">把 6 个面改成你们寝室专属玩法，一摇即定！</p>' +
        '<div class="tipsy-card"><h3>🎲 摇出结果（第 ' + (d.customIdx + 1) + ' 面）</h3><p>' + esc(d.customFaces[d.customIdx]) + "</p></div>" +
        '<div class="row" style="justify-content:center;"><button type="button" class="btn warm" data-gm="diceRollCustom">🎲 摇一颗命运惩罚骰</button></div>' +
        '<form data-gm-form="diceCustomSave" class="mla-pair">' + d.customFaces.map((f, i) => '<label class="field" style="color:#e5eee4;">第 ' + (i + 1) + ' 面<input name="f' + i + '" maxlength="16" value="' + esc(f) + '"></label>').join("") +
        '<div><button type="submit" class="btn secondary sm">保存 6 面文案</button></div></form></section>';
    }

    return '<div class="gm-wrap">' + renderPenaltyBar() +
      '<div class="gm-tabs">' +
      '<button type="button" class="gm-tab ' + (ui.diceTab === "liar" ? "active" : "") + '" data-gm="diceTab" data-val="liar">🎲 大话骰</button>' +
      '<button type="button" class="gm-tab ' + (ui.diceTab === "789" ? "active" : "") + '" data-gm="diceTab" data-val="789">🍻 789</button>' +
      '<button type="button" class="gm-tab ' + (ui.diceTab === "high" ? "active" : "") + '" data-gm="diceTab" data-val="high">⚡ 比大小</button>' +
      '<button type="button" class="gm-tab ' + (ui.diceTab === "custom" ? "active" : "") + '" data-gm="diceTab" data-val="custom">🎁 惩罚骰</button>' +
      "</div>" + panel + dinnerSplitFooter() + "</div>";
  }

  // ===== 6. 俄罗斯轮盘 & 16 宫格踩雷 =====
  function roulettePage() {
    const r = ui.roulette;
    const pm = PENALTY_MODES[ui.penaltyMode];
    let body = "";
    if (r.mode === "revolver") {
      body = '<section class="felt-table"><div class="split"><div><h2>🔫 俄罗斯轮盘（6 发弹巢）</h2><p class="muted">一部手机轮流传着扣扳机，触发彩蛋雷则：' + esc(pm.full) + "！</p></div>" +
        '<button type="button" class="btn secondary sm" data-gm="revolverReset">重新装弹</button></div>' +
        '<div class="revolver-ring">' + Array.from({ length: 6 }, (_, i) => {
          const isBoom = r.boom && i === r.step - 1;
          const isFired = i < r.step && !isBoom;
          return '<div class="chamber ' + (isBoom ? "boom" : isFired ? "fired" : "") + '">' + (isBoom ? "💥" : isFired ? "✓" : i + 1) + "</div>";
        }).join("") + "</div>" +
        '<div class="lady-rule-box" style="text-align:center;"><h3>' + (r.boom ? "💥 砰！彩蛋雷引爆！" : "安全推进：" + r.step + " / 6 发") + '</h3><p>' + esc(r.msg) + "</p></div>" +
        '<div class="row" style="justify-content:center;"><button type="button" class="btn ' + (r.boom ? "warm" : "danger") + '" data-gm="' + (r.boom ? "revolverReset" : "revolverFire") + '">' + (r.boom ? "🔄 再来一局" : "👉 扣动扳机！") + "</button></div></section>";
    } else {
      body = '<section class="felt-table"><div class="split"><div><h2>💣 16 宫格暗雷接力</h2><p class="muted">轮流点开一个格子，藏着 1 颗爆雷，踩中者：' + esc(pm.full) + "！</p></div>" +
        '<button type="button" class="btn secondary sm" data-gm="mineReset">重埋地雷</button></div>' +
        '<div class="mine-grid">' + r.mines.map(c =>
          '<button type="button" class="mine-cell ' + (c.opened ? (c.isBomb ? "boom" : "safe") : "") + '" data-gm="mineOpen" data-idx="' + c.idx + '" ' + (c.opened || r.mineBoom ? "disabled" : "") + ">" +
          (c.opened ? (c.isBomb ? "💥" : "✓") : c.idx + 1) + "</button>"
        ).join("") + "</div>" +
        '<div class="lady-rule-box" style="text-align:center;"><b>' + (r.mineBoom ? "💥 踩雷啦！惩罚：" + esc(pm.full) : "已安全排雷 " + r.mineSafeCount + " 格，剩余 1 颗暗雷！") + "</b></div></section>";
    }

    return '<div class="gm-wrap">' + renderPenaltyBar() +
      '<div class="gm-tabs">' +
      '<button type="button" class="gm-tab ' + (r.mode === "revolver" ? "active" : "") + '" data-gm="rouletteMode" data-val="revolver">🔫 俄罗斯轮盘</button>' +
      '<button type="button" class="gm-tab ' + (r.mode === "mines" ? "active" : "") + '" data-gm="rouletteMode" data-val="mines">💣 16宫格暗雷</button>' +
      "</div>" + body + dinnerSplitFooter() + "</div>";
  }

  // ===== 7. 数字炸弹 =====
  function bombPage() {
    const b = ui.bomb;
    const pm = PENALTY_MODES[ui.penaltyMode];
    return '<div class="gm-wrap">' + renderPenaltyBar() +
      '<section class="felt-table"><div class="split"><div><h2>安全区间</h2><small class="muted">踩中：' + esc(pm.full) + "</small></div>" +
      '<button type="button" class="btn secondary sm" data-gm="bombReset">重开</button></div>' +
      '<div class="tipsy-card"><h3>' + (b.over ? "💥 炸弹引爆！" : "第 " + (b.turns + 1) + " 轮报数") + '</h3><p style="font-family:var(--mono);font-size:38px;">' +
      (b.over ? "BOOM! " + b.secret : b.min + " ～ " + b.max) + '</p><div class="muted">' + esc(b.msg) + "</div></div>" +
      (!b.over
        ? '<form data-gm-form="bombGuess" class="row"><input name="num" type="number" min="' + b.min + '" max="' + b.max + '" required placeholder="输入区间内数字" style="flex:1;"><button type="submit" class="btn warm">报数</button></form>'
        : '<button type="button" class="btn warm block" data-gm="bombReset">🔄 重新埋雷</button>') +
      "</section>" + dinnerSplitFooter() + "</div>";
  }

  // ===== 8. 室友实名微醺卡牌 & 我从来没有 / 真心话大冒险 =====
  function tipsyPage() {
    const t = ui.tipsy;
    return '<div class="gm-wrap">' + renderPenaltyBar() +
      '<div class="gm-tabs">' +
      '<button type="button" class="gm-tab ' + (t.deck === "named" ? "active" : "") + '" data-gm="tipsyDeck" data-val="named">🥂 实名卡</button>' +
      '<button type="button" class="gm-tab ' + (t.deck === "never" ? "active" : "") + '" data-gm="tipsyDeck" data-val="never">🙈 我从来没有</button>' +
      '<button type="button" class="gm-tab ' + (t.deck === "truth" ? "active" : "") + '" data-gm="tipsyDeck" data-val="truth">🎭 真心话</button>' +
      "</div>" +
      '<section class="felt-table">' +
      '<div class="tipsy-card"><h3>' + esc(t.tag) + "</h3><p>" + esc(t.text) + "</p></div>" +
      '<button type="button" class="btn warm block" data-gm="tipsyDraw">✨ 抽下一张</button>' +
      "</section>" +
      '<section class="panel">' + renderPlayersBar() + "</section>" +
      dinnerSplitFooter() + "</div>";
  }

  // ===== 9. 逛三园 / 逢七过节奏裁判 =====
  function rhythmPage() {
    const r = ui.rhythm;
    const pm = PENALTY_MODES[ui.penaltyMode];
    const isSeven = n => n % 7 === 0 || String(n).includes("7");
    return '<div class="gm-wrap">' + renderPenaltyBar() +
      '<div class="gm-tabs">' +
      '<button type="button" class="gm-tab ' + (r.mode === "garden" ? "active" : "") + '" data-gm="rhythmMode" data-val="garden">🍉 逛三园</button>' +
      '<button type="button" class="gm-tab ' + (r.mode === "seven" ? "active" : "") + '" data-gm="rhythmMode" data-val="seven">7️⃣ 逢七过</button>' +
      "</div>" +
      '<section class="felt-table">' +
      (r.mode === "garden"
        ? '<div class="tipsy-card"><h3>3 秒说不出或重复者 ' + esc(pm.sip) + '</h3><p>' + esc(r.topic) + '</p><b style="font-size:36px;font-family:var(--mono);color:' + (r.seconds <= 1 ? "#D32F2F" : "#006A60") + ';">' + r.seconds + 's</b></div>' +
          '<button type="button" class="btn warm block" data-gm="rhythmNextTurn">✅ 接上了！下一人 (重置3秒)</button>' +
          '<div class="row" style="justify-content:center;"><button type="button" class="btn secondary sm" data-gm="rhythmNewTopic">换主题</button>' +
          '<button type="button" class="btn danger sm" data-gm="rhythmStop">暂停</button></div>'
        : '<div class="tipsy-card"><h3>逢含 7 或 7 的倍数拍手喊“过”</h3><p style="font-size:44px;font-family:var(--mono);">' + (isSeven(r.sevenNum) ? "👏 过！（" + r.sevenNum + "）" : r.sevenNum) + "</p></div>" +
          '<button type="button" class="btn warm block" data-gm="sevenNext">下一个数字 →</button><button type="button" class="btn secondary sm" data-gm="sevenReset">从 1 重来</button>') +
      "</section>" + dinnerSplitFooter() + "</div>";
  }

  // ===== 10. 谁是卧底 (LAN Room + Local Pass-and-Play) =====
  function undercoverPage() {
    const lu = ui.localUc;
    return '<div class="gm-wrap">' +
      (isMember() ? '<button type="button" class="btn tonal block" data-gm="createOnline" data-type="undercover">🔥 创建多机联机房（各自手机看词）</button>' : "") +
      '<section class="panel stack"><div class="split"><h2>单机传手机模式</h2><span class="pill">3~8 人</span></div>' +
      renderPlayersBar() +
      (!lu
        ? '<form data-gm-form="localUcStart" class="co-form"><div class="co-times">' +
          '<label class="field">平民词（留空随机）<input name="civ" maxlength="12" placeholder="如：早八"></label>' +
          '<label class="field">卧底词（留空随机）<input name="spy" maxlength="12" placeholder="如：满课"></label>' +
          '</div><button type="submit" class="btn primary block">发词开始</button></form>'
        : lu.phase === "pass"
          ? '<div class="felt-table" style="text-align:center;"><h3>请递给：' + esc(lu.players[lu.idx].name) + "</h3>" +
            (lu.showing
              ? '<div class="tipsy-card"><h3>你的秘密词</h3><p style="font-size:32px;">' + esc(lu.players[lu.idx].word) + "</p></div>" +
                '<button type="button" class="btn warm block" data-gm="localUcNext">记住了，传下一位 →</button>'
              : '<button type="button" class="btn warm block" data-gm="localUcShow">👀 我是 ' + esc(lu.players[lu.idx].name) + "，点我看词</button>") +
            "</div>"
          : '<div class="felt-table"><div class="split"><h3>轮流描述并票出怀疑对象</h3><button type="button" class="btn secondary sm" data-gm="localUcReset">重开</button></div>' +
            '<div class="gm-grid">' + lu.players.map((p, idx) =>
              '<div class="panel" style="padding:10px;"><strong>' + esc(p.name) + "</strong> " +
              (p.out ? '<span class="pill warn">' + (p.isSpy ? "卧底" : "平民") + "</span>" : '<span class="pill primary">存活</span>') +
              (!p.out && !lu.finished ? '<div style="margin-top:8px;"><button type="button" class="btn danger sm" data-gm="localUcOut" data-idx="' + idx + '">票出</button></div>' : "") + "</div>"
            ).join("") + "</div>" +
            (lu.finished ? '<div class="lady-rule-box"><h3>' + esc(lu.result) + "</h3><p>平民词：<b>" + esc(lu.civWord) + "</b> · 卧底词：<b>" + esc(lu.spyWord) + "</b></p></div>" : "") +
            "</div>") +
      "</section></div>";
  }

  // ===== 11. “谁最可能…”默契盲投 =====
  function mostLikelyPage() {
    const rooms = (data().gameRooms || []).filter(r => r.type === "mostlikely" && r.status === "active");
    return '<div class="gm-wrap">' +
      '<section class="panel stack"><h2>全寝联机默契盲投</h2><p class="muted">系统出题，各自在手机匿名投一位室友，揭晓得票王。</p>' +
      (isMember()
        ? '<form data-gm-form="createMlOnline" class="stack"><input name="prompt" maxlength="60" placeholder="自定义题目（留空自动随机）"><button type="submit" class="btn primary block">创建盲投房间</button></form>'
        : "") +
      (rooms.length
        ? '<div class="row">' + rooms.map(r => '<button type="button" class="btn warm sm" data-go="partyroom" data-go-id="' + esc(r.id) + '">加入：' + esc(r.title) + "</button>").join("") + "</div>"
        : "") +
      "</section></div>";
  }

  // ===== 12. 统一局域网联机房间视图 (partyRoom) =====
  function partyRoom(roomId) {
    const room = (data().gameRooms || []).find(r => r.id === roomId);
    if (!room) {
      return '<div class="gm-wrap">' + (isMember() ? backToHub() : "") +
        '<section class="panel"><h2>找不到这个游戏房间</h2><p class="muted">房间可能已结束归档，或链接无效。</p></section></div>';
    }
    const me = actor().id;
    const rid = 'data-room="' + esc(room.id) + '"';
    const header = '<div class="panel stack"><div class="split"><div><span class="eyebrow">局域网实时联机房间</span><h2 style="margin:4px 0 0;">' + esc(room.title) + "</h2></div>" +
      '<div class="row">' +
      (room.shareCode ? '<button type="button" class="btn secondary sm" data-gm="shareParty" data-code="' + esc(room.shareCode) + '">🔗 邀请串门朋友加入</button>' : "") +
      (!room.joined ? '<button type="button" class="btn primary sm" data-gm="roomJoin" ' + rid + ">加入本局</button>" : "") +
      (isMember() && room.status === "active" ? '<button type="button" class="btn danger sm" data-gm="roomEnd" ' + rid + ">结束散场 (+5功德)</button>" : "") +
      "</div></div>" +
      '<div class="row"><span class="muted">房间成员 (' + room.players.length + "人)：</span>" +
      room.players.map(p => '<span class="pill ' + (p.id === me ? "gold" : "") + '">' + esc(p.name) + (p.guest ? "·访客" : "") + "</span>").join("") +
      (room.stake ? '<span class="pill warn">现实赌注：' + esc(room.stake) + "</span>" : "") + "</div></div>";

    let arena = "";

    // --- Online Lady Card ---
    if (room.type === "lady") {
      const s = room.state;
      arena = '<section class="felt-table">' +
        '<div class="lady-status-bar">' +
        '<div class="lady-chip' + (s.queen ? " alert" : "") + '"><small>👑 陪喝小姐 (2)</small><b>' + esc(s.queen?.name || "暂未诞生") + "</b></div>" +
        '<div class="lady-chip"><small>🚻 厕所牌 (8)</small><b>' + esc(s.toilets.length ? s.toilets.map(x => x.name).join("、") : "无人持有") + "</b></div>" +
        '<div class="lady-chip' + (s.crazy ? " alert" : "") + '"><small>🤪 神经病 (10)</small><b>' + esc(s.crazy?.name || "暂无") + "</b></div>" +
        '<div class="lady-chip' + (s.kingsDrawn >= 3 ? " alert" : "") + '"><small>💣 公杯 K 进度</small><b>' + s.kingsDrawn + " / 4</b></div>" +
        "</div>" +
        '<div class="split"><span class="muted">剩余牌数：' + s.remaining + " / 52</span>" +
        '<div class="row"><button type="button" class="btn warm" data-gm="ladyOnlineDraw" ' + rid + (s.remaining === 0 ? " disabled" : "") + '>🃏 轮到我翻牌</button>' +
        '<button type="button" class="btn secondary sm" data-gm="ladyOnlineReset" ' + rid + ">重新洗牌</button></div></div>" +
        '<div class="card-stage">' + (s.lastCard ? renderCard(s.lastCard) : renderCard({}, true)) +
        (s.lastCard ? '<div class="lady-rule-box" style="flex:1;min-width:220px;"><h3>' + esc(s.lastCard.rank) + " · " + esc(s.lastCard.ruleTitle) + "（" + esc(s.lastCard.byName) + "）</h3><p>" + esc(s.lastCard.ruleDesc) + "</p>" + (s.lastCard.special ? '<div class="lady-special">' + esc(s.lastCard.special) + "</div>" : "") + "</div>" : '<div class="lady-rule-box" style="flex:1;min-width:220px;"><h3>联机小姐牌已就绪</h3><p>每位室友用自己手机点“轮到我翻牌”，全桌实时同步！</p></div>') +
        "</div>" +
        (s.history.length ? '<div class="gm-log">' + s.history.slice(0, 6).map(h => "<div>" + esc(h.byName) + " 翻出 <b>" + h.symbol + esc(h.rank) + "（" + esc(h.ruleTitle) + "）</b></div>").join("") + "</div>" : "") +
        "</section>";
    }

    // --- Online Zhajinhua ---
    if (room.type === "zhajinhua") {
      const s = room.state;
      const mySeat = s.seats.find(x => x.id === me);
      const isMyTurn = s.phase === "playing" && s.turnId === me && mySeat && !mySeat.folded;
      const rivals = s.seats.filter(x => x.id !== me && !x.folded);
      arena = '<section class="felt-table">' +
        '<div class="zjh-pot"><span>第 ' + s.roundNo + " 局 · 底池：<b>" + s.pot + " " + esc(s.unit) + "</b></span>" +
        "<span>当前注额：闷 " + s.currentBet + " / 明 " + (s.currentBet * 2) + " " + esc(s.unit) + "</span>" +
        (s.phase !== "playing" ? '<button type="button" class="btn warm sm" data-gm="zjhStart" ' + rid + (room.players.length < 2 ? " disabled" : "") + ">🎴 开始新局发牌</button>" : "") + "</div>" +
        (s.winnerName ? '<div class="lady-rule-box" style="text-align:center;"><h3>🏆 本局胜者：' + esc(s.winnerName) + " · 赢得 " + s.pot + " " + esc(s.unit) + "</h3></div>" : "") +
        '<div class="zjh-seats">' + s.seats.map(seat =>
          '<div class="zjh-seat ' + (seat.folded ? "folded" : s.turnId === seat.id ? "turn" : "") + '">' +
          '<div class="split"><strong>' + esc(seat.name) + (seat.id === me ? "（我）" : "") + '</strong><span class="pill">' + (seat.folded ? "已弃牌" : seat.seen ? "已看牌" : "闷牌") + "</span></div>" +
          '<div class="zjh-seat-cards">' + (seat.cards ? seat.cards.map(c => renderCard(c, false, true)).join("") : [1, 2, 3].map(() => renderCard({}, true, true)).join("")) + "</div>" +
          '<div class="split"><small>余筹 ' + seat.chips + " · 本局投 " + seat.bet + "</small><small>" + esc(seat.handLabel || (s.turnId === seat.id ? "思考中…" : "")) + "</small></div></div>"
        ).join("") + "</div>" +
        (s.phase === "playing" && mySeat && !mySeat.folded
          ? '<div class="row">' +
            (!mySeat.seen ? '<button type="button" class="btn warm" data-gm="zjhPeek" ' + rid + ">👀 看我的牌</button>" : "") +
            (isMyTurn
              ? '<button type="button" class="btn primary" data-gm="zjhCall" ' + rid + ">" + (mySeat.seen ? "明注跟注 (" + (s.currentBet * 2) + ")" : "闷注跟注 (" + s.currentBet + ")") + "</button>" +
                '<button type="button" class="btn secondary" data-gm="zjhRaise" ' + rid + ">🔥 加注</button>" +
                rivals.map(r => '<button type="button" class="btn warm sm" data-gm="zjhCompare" ' + rid + ' data-target="' + esc(r.id) + '">⚔️ 找 ' + esc(r.name) + " 比牌</button>").join("") +
                '<button type="button" class="btn danger sm" data-gm="zjhFold" ' + rid + ">🏳️ 弃牌</button>"
              : '<span class="muted">等待 ' + esc(s.seats.find(x => x.id === s.turnId)?.name || "对手") + " 操作…</span>") +
            "</div>"
          : "") +
        '<div class="gm-log">' + s.logs.slice(0, 8).map(l => "<div>" + esc(l) + "</div>").join("") + "</div></section>";
    }

    // --- Online Liar's Dice ---
    if (room.type === "dice") {
      const s = room.state;
      const myCup = s.cups.find(c => c.id === me);
      arena = '<section class="felt-table">' +
        '<div class="split"><div><h2>🎲 联机大话骰 · 第 ' + s.roundNo + ' 轮</h2><p class="muted">当前规则：' + (s.wildOne ? "飞（1点可当任意点）" : "斋（1点仅算1点）") + "</p></div>" +
        '<div class="row"><button type="button" class="btn secondary sm" data-gm="diceOnlineWild" ' + rid + ">切换 斋/飞</button>" +
        (!s.revealed
          ? '<button type="button" class="btn warm sm" data-gm="diceOnlineRoll" ' + rid + '>🎲 摇我的骰子</button><button type="button" class="btn danger sm" data-gm="diceOnlineReveal" ' + rid + ">🔓 全体开盅算点</button>"
          : '<button type="button" class="btn warm sm" data-gm="diceOnlineNext" ' + rid + ">🔄 开启下一轮</button>") + "</div></div>" +
        '<div class="panel" style="background:rgba(255,255,255,.08);border-color:rgba(255,255,255,.2);color:#fff;"><strong>我的暗盅：</strong>' +
        (myCup?.dice?.length ? '<div class="dice-tray" style="margin-top:8px;">' + myCup.dice.map(v => renderDie(v)).join("") + "</div>" : '<p class="muted" style="margin-top:6px;">点上方“摇我的骰子”生成你的 5 颗私密骰子。</p>') + "</div>" +
        (s.revealed && s.totals
          ? '<div class="lady-rule-box"><h3>📊 ' + esc(s.revealedBy) + " 喊开盅！全场点数自动统计</h3>" +
            '<div class="row" style="margin-top:8px;">' + [1, 2, 3, 4, 5, 6].map(f =>
              '<span class="pill ' + (f === 1 ? "gold" : "") + '">' + f + "点：" + (s.wildOne ? s.totals.withWild[f] : s.totals.raw[f]) + " 个" + (s.wildOne && f > 1 ? "（含" + s.totals.raw[1] + "个1）" : "") + "</span>"
            ).join("") + "</div></div>"
          : "") +
        '<div class="gm-grid">' + s.cups.map(c =>
          '<div class="zjh-seat"><div class="split"><strong>' + esc(c.name) + '</strong><span class="pill">' + (c.rolled ? "已摇好" : "未摇") + "</span></div>" +
          (s.revealed && c.dice?.length ? '<div class="row">' + c.dice.map(v => renderDie(v, false, true)).join("") + "</div>" : '<small class="muted">' + (c.id === me ? "仅你自己可见" : "开盅后亮出点数") + "</small>") + "</div>"
        ).join("") + "</div></section>";
    }

    // --- Online Undercover ---
    if (room.type === "undercover") {
      const s = room.state;
      arena = '<section class="felt-table">' +
        (s.phase === "lobby"
          ? '<h2>🕵️ 谁是卧底 · 等待开局</h2><p class="muted">至少 3 人加入房间后，由房主发词开局（系统私密下发，每人只看到自己的词）。</p>' +
            (room.isHost
              ? '<form data-gm-form="ucOnlineStart" ' + rid + ' class="co-form"><div class="co-times"><label class="field" style="color:#e5eee4;">平民词（选填，留空随机）<input name="civ" maxlength="12"></label><label class="field" style="color:#e5eee4;">卧底词（选填，留空随机）<input name="spy" maxlength="12"></label></div><button type="submit" class="btn warm" ' + (room.players.length < 3 ? "disabled" : "") + ">发词开局！</button></form>"
              : '<p class="muted">等待房主 ' + esc(room.hostName) + " 发词开局…</p>")
          : '<div class="tipsy-card"><h3>你的秘密词语（切勿外泄）</h3><p style="font-size:36px;">' + esc(s.myWord || "观战中") + "</p>" +
            (s.phase === "ended" ? '<div class="lady-special">' + (s.winnerSide === "civilian" ? "🎉 平民阵营获胜！" : "🕶️ 卧底阵营获胜！") + " 平民词：" + esc(s.civilianWord) + " / 卧底词：" + esc(s.undercoverWord) + "</div>" : "") + "</div>" +
            (s.phase === "playing"
              ? '<div class="split"><strong>第 ' + s.roundNo + " 轮投票（已有 " + s.votesCount + " / " + s.alive.length + " 人投票）</strong>" +
                (room.isHost ? '<button type="button" class="btn warm sm" data-gm="ucOnlineSettle" ' + rid + ">结算本轮投票</button>" : "") + "</div>" +
                '<div class="row">' + room.players.filter(p => s.alive.includes(p.id) && p.id !== me).map(p =>
                  '<button type="button" class="btn ' + (s.myVote === p.id ? "warm" : "secondary") + ' sm" data-gm="ucOnlineVote" ' + rid + ' data-target="' + esc(p.id) + '" ' + (!s.alive.includes(me) ? "disabled" : "") + ">投给 " + esc(p.name) + (s.myVote === p.id ? " ✓" : "") + "</button>"
                ).join("") + "</div>"
              : room.isHost ? '<div><button type="button" class="btn warm" data-gm="ucOnlineRestart" ' + rid + ">🔄 再开一局新词</button></div>" : "") +
            '<div class="gm-log">' + s.logs.map(l => "<div>" + esc(l) + "</div>").join("") + "</div>") +
        "</section>";
    }

    // --- Online Most Likely To ---
    if (room.type === "mostlikely") {
      const s = room.state;
      arena = '<section class="felt-table">' +
        '<div class="tipsy-card"><h3>第 ' + s.roundNo + ' 题 · 谁最可能…</h3><p>' + esc(s.prompt) + "</p>" +
        '<small class="muted">已有 ' + s.votesCount + " / " + room.players.length + " 人完成匿名投票</small></div>" +
        (!s.revealed
          ? '<div class="row" style="justify-content:center;">' + room.players.map(p =>
              '<button type="button" class="btn ' + (s.myVote === p.id ? "warm" : "secondary") + '" data-gm="mlVote" ' + rid + ' data-target="' + esc(p.id) + '">' + esc(p.name) + (s.myVote === p.id ? " ✓" : "") + "</button>"
            ).join("") + '</div><div class="row" style="justify-content:center;"><button type="button" class="btn primary" data-gm="mlReveal" ' + rid + ">🎉 揭晓本轮得票王</button></div>"
          : '<div class="lady-rule-box"><h3>👑 本轮得票王：' + esc(s.topIds.map(id => room.players.find(p => p.id === id)?.name || "").join("、")) + "</h3>" +
            '<div class="row" style="margin-top:8px;">' + room.players.map(p => '<span class="pill ' + (s.topIds.includes(p.id) ? "gold" : "") + '">' + esc(p.name) + "：" + (s.tally?.[p.id] || 0) + " 票</span>").join("") + "</div></div>" +
            '<div class="row" style="justify-content:center;"><button type="button" class="btn warm" data-gm="mlNext" ' + rid + ">下一题 →</button></div>") +
        "</section>";
    }

    return '<div class="gm-wrap">' + (isMember() ? backToHub() : "") + header + arena + "</div>";
  }

  // ===== Multi-Touch Finger Arena & Dice Cup Hold Wiring =====
  let fingerTimer = null;
  function bindFingerArena() {
    const arena = document.getElementById("fingerArena");
    if (!arena) return;
    const pointers = new Map();
    const palette = ["#e05a3b", "#d89c32", "#3a8f63", "#46769b", "#9b5996", "#c44569"];
    let locked = false;

    const renderDots = () => {
      arena.querySelectorAll(".finger-dot").forEach(n => n.remove());
      let i = 0;
      for (const [pid, pt] of pointers.entries()) {
        const dot = document.createElement("div");
        dot.className = "finger-dot" + (pt.chosen ? " chosen" : "");
        dot.style.left = pt.x + "px";
        dot.style.top = pt.y + "px";
        dot.style.background = pt.color;
        dot.textContent = pt.chosen ? "中!" : "#" + (++i);
        arena.appendChild(dot);
      }
    };

    const schedulePick = () => {
      clearTimeout(fingerTimer);
      const msg = document.getElementById("fingerMsg");
      if (pointers.size < 2) {
        if (msg) msg.innerHTML = "<strong>请 2 人及以上同时按住这里</strong><br><small>当前手指：" + pointers.size + " 根</small>";
        return;
      }
      if (msg) msg.innerHTML = "<strong>检测到 " + pointers.size + " 根手指，保持别动，3 秒后锁人…</strong>";
      a().sfx("tick");
      fingerTimer = setTimeout(() => {
        if (pointers.size < 2) return;
        const keys = [...pointers.keys()];
        const winKey = keys[Math.floor(Math.random() * keys.length)];
        pointers.forEach((v, k) => { v.chosen = k === winKey; });
        locked = true;
        renderDots();
        a().sfx("win");
        if (msg) msg.innerHTML = "<strong style=\"color:#f6dc93;font-size:20px;\">⚡ 天选打工人已锁定！（亮金圈这位！）</strong><br><small>松开手指或点模拟按钮可重来</small>";
      }, 2400);
    };

    arena.addEventListener("pointerdown", e => {
      if (locked) { pointers.clear(); locked = false; }
      const rect = arena.getBoundingClientRect();
      pointers.set(e.pointerId, {
        x: e.clientX - rect.left,
        y: e.clientY - rect.top,
        color: palette[pointers.size % palette.length],
        chosen: false
      });
      renderDots();
      schedulePick();
    });
    arena.addEventListener("pointermove", e => {
      const pt = pointers.get(e.pointerId);
      if (!pt || locked) return;
      const rect = arena.getBoundingClientRect();
      pt.x = e.clientX - rect.left;
      pt.y = e.clientY - rect.top;
      renderDots();
    });
    const release = e => {
      if (!pointers.has(e.pointerId)) return;
      pointers.delete(e.pointerId);
      if (pointers.size === 0) locked = false;
      renderDots();
      if (!locked) schedulePick();
    };
    arena.addEventListener("pointerup", release);
    arena.addEventListener("pointercancel", release);

    const simBtn = document.getElementById("simFingerBtn");
    if (simBtn) {
      simBtn.onclick = () => {
        if (locked) { pointers.clear(); locked = false; }
        const id = "sim-" + Math.random();
        const rect = arena.getBoundingClientRect();
        pointers.set(id, {
          x: 60 + Math.random() * Math.max(80, rect.width - 120),
          y: 60 + Math.random() * Math.max(80, rect.height - 120),
          color: palette[pointers.size % palette.length],
          chosen: false
        });
        renderDots();
        schedulePick();
      };
    }
  }

  function bindDiceCoverPeek() {
    const cover = document.getElementById("diceCupCover");
    if (!cover) return;
    const peek = () => { cover.style.opacity = "0.08"; };
    const hide = () => { cover.style.opacity = "1"; };
    cover.addEventListener("pointerdown", peek);
    cover.addEventListener("pointerup", hide);
    cover.addEventListener("pointerleave", hide);
    cover.addEventListener("pointercancel", hide);
  }

  function afterRender(routeName) {
    if (routeName === "draw" && ui.drawSubTab === "finger") bindFingerArena();
    if (routeName === "dice" && ui.diceTab === "liar") bindDiceCoverPeek();
  }

  function isLocalActive(routeName) {
    if (["lady", "zhajinhua", "dice", "roulette", "bomb", "tipsy", "rhythm", "undercover", "mostlikely"].includes(routeName)) return true;
    if (routeName === "draw" && ui.drawSubTab !== "online") return true;
    return false;
  }

  function rerenderCurrent() {
    const route = a().route();
    const main = document.getElementById("app-content");
    if (!main) return;
    const map = {
      games: hub,
      draw: drawPage,
      lady: ladyPage,
      zhajinhua: zjhPage,
      dice: dicePage,
      roulette: roulettePage,
      bomb: bombPage,
      tipsy: tipsyPage,
      rhythm: rhythmPage,
      undercover: undercoverPage,
      mostlikely: mostLikelyPage
    };
    if (map[route.name]) {
      main.innerHTML = map[route.name]();
      afterRender(route.name);
    }
  }

  // Shake-to-roll support on mobile browsers
  let lastShake = 0;
  window.addEventListener("devicemotion", e => {
    if (a().route()?.name !== "dice") return;
    const acc = e.accelerationIncludingGravity;
    if (!acc) return;
    const mag = Math.abs(acc.x || 0) + Math.abs(acc.y || 0) + Math.abs(acc.z || 0);
    if (mag > 28 && Date.now() - lastShake > 1200) {
      lastShake = Date.now();
      document.querySelector('[data-gm="diceRollLiar"],[data-gm="diceRoll789"],[data-gm="diceRollHigh"]')?.click();
    }
  });

  // ===== Event Delegation =====
  async function sendCmd(btn, op, args, msg) {
    if (btn?.disabled) return;
    if (btn) btn.disabled = true;
    try {
      const res = await a().cmd(op, args);
      if (msg) a().toast(typeof msg === "function" ? msg(res) : msg);
      return res;
    } catch {} finally {
      if (btn?.isConnected) btn.disabled = false;
    }
  }

  document.addEventListener("submit", async e => {
    const f = e.target.closest("form[data-gm-form]");
    if (!f) return;
    e.preventDefault();
    const kind = f.dataset.gmForm;
    const btn = f.querySelector("button[type=submit]");

    if (kind === "drawCreate") {
      await sendCmd(btn, "draw.create", {
        name: f.elements.name.value.trim(),
        count: Number(f.elements.count.value),
        mode: f.elements.mode.value,
        fairMode: f.elements.fairMode.checked,
        after: f.dataset.after || null
      }, "已发起天选打工人抽签！");
    } else if (kind === "wheelNames") {
      const names = f.elements.names.value.split(/[,，、\s]+/).map(s => s.trim()).filter(Boolean);
      if (names.length < 2) { a().toast("请至少填写 2 个名字"); return; }
      ui.wheelNames = names;
      ui.wheelWinner = "";
      rerenderCurrent();
    } else if (kind === "addGuest") {
      const g = f.elements.guest.value.trim();
      if (!g) return;
      if (!ui.extraGuests.includes(g)) ui.extraGuests.push(g);
      rerenderCurrent();
      a().toast("已将 " + g + " 加入本桌玩家");
    } else if (kind === "ladyLocalRules") {
      for (const r of RANKS) {
        const t = f.elements["t_" + r]?.value.trim();
        const d = f.elements["d_" + r]?.value.trim();
        if (t) ui.ladyLocal.rules[r].title = t;
        if (d) ui.ladyLocal.rules[r].desc = d;
      }
      ui.ladyEditRules = false;
      rerenderCurrent();
      a().toast("已保存自定义 A~K 规则");
    } else if (kind === "createZjhOnline") {
      const res = await sendCmd(btn, "game.create", {
        type: "zhajinhua",
        unit: f.elements.unit.value,
        stake: f.elements.stake.value.trim(),
        autoJoinAll: false
      }, "炸金花联机牌桌已开启！");
      if (res?.id) a().go("partyroom", res.id);
    } else if (kind === "diceCustomSave") {
      ui.diceLocal.customFaces = Array.from({ length: 6 }, (_, i) => f.elements["f" + i].value.trim() || "面" + (i + 1));
      rerenderCurrent();
      a().toast("自定义惩罚骰已保存");
    } else if (kind === "bombGuess") {
      const num = Number(f.elements.num.value);
      const b = ui.bomb;
      if (!Number.isInteger(num) || num < b.min || num > b.max) { a().toast("请输入区间内整数"); return; }
      b.turns++;
      if (num === b.secret) {
        b.over = true;
        b.msg = "踩中炸弹 " + b.secret + "！受罚：" + PENALTY_MODES[ui.penaltyMode].full;
        a().sfx("boom");
      } else if (num < b.secret) {
        b.min = num + 1;
        b.msg = "安全过关！安全区缩小为 " + b.min + " ~ " + b.max;
        a().sfx("flip");
      } else {
        b.max = num - 1;
        b.msg = "安全过关！安全区缩小为 " + b.min + " ~ " + b.max;
        a().sfx("flip");
      }
      rerenderCurrent();
    } else if (kind === "localUcStart") {
      const names = getPlayerNames();
      if (names.length < 3) { a().toast("谁是卧底至少需要 3 位玩家，请先加人"); return; }
      let civ = f.elements.civ.value.trim();
      let spy = f.elements.spy.value.trim();
      if (!civ || !spy) {
        const pair = LOCAL_UC_PAIRS[Math.floor(Math.random() * LOCAL_UC_PAIRS.length)];
        const flip = Math.random() < 0.5;
        civ = flip ? pair[1] : pair[0];
        spy = flip ? pair[0] : pair[1];
      }
      const spyIdx = Math.floor(Math.random() * names.length);
      ui.localUc = {
        phase: "pass",
        idx: 0,
        showing: false,
        civWord: civ,
        spyWord: spy,
        finished: false,
        result: "",
        players: names.map((name, i) => ({ name, isSpy: i === spyIdx, word: i === spyIdx ? spy : civ, out: false }))
      };
      a().sfx("flip");
      rerenderCurrent();
    } else if (kind === "createMlOnline") {
      const res = await sendCmd(btn, "game.create", {
        type: "mostlikely",
        prompt: f.elements.prompt.value.trim(),
        autoJoinAll: true
      }, "默契盲投房已开启！");
      if (res?.id) a().go("partyroom", res.id);
    } else if (kind === "ucOnlineStart") {
      await sendCmd(btn, "game.uc.start", {
        roomId: f.dataset.room,
        civilianWord: f.elements.civ.value.trim() || undefined,
        undercoverWord: f.elements.spy.value.trim() || undefined
      }, "已秘密发词开局！");
    }
  });

  document.addEventListener("click", async e => {
    const el = e.target.closest("button[data-gm]");
    if (!el || el.disabled) return;
    const act = el.dataset.gm;
    const roomId = el.dataset.room;

    if (act === "hubTab") { ui.hubTab = el.dataset.val; rerenderCurrent(); return; }
    if (act === "penaltyMode") { ui.penaltyMode = el.dataset.val; rerenderCurrent(); return; }
    if (act === "drawTab") { ui.drawSubTab = el.dataset.val; rerenderCurrent(); return; }
    if (act === "fillDraw") {
      const inp = document.getElementById("drawNameInput");
      if (inp) { inp.value = el.dataset.val; inp.focus(); }
      return;
    }
    if (act === "buyShield") { await sendCmd(el, "merit.buyShield", {}, "🛡️ 成功兑换 1 枚免死金牌！"); return; }
    if (act === "shareParty") { await a().share("/#party/" + encodeURIComponent(el.dataset.code)); return; }
    if (act === "createOnline") {
      const res = await sendCmd(el, "game.create", { type: el.dataset.type, penaltyMode: ui.penaltyMode, autoJoinAll: el.dataset.type !== "zhajinhua" }, "联机房间已创建！");
      if (res?.id) a().go("partyroom", res.id);
      return;
    }

    // Online Draw Actions
    if (act === "drawJoin") { await sendCmd(el, "draw.enrol", { id: el.dataset.id, joined: true }, "已加入候选池"); return; }
    if (act === "drawLeave") {
      const excuse = window.prompt("请写一句简短的请假理由（如：此时有专业课 / 不在学校）：", "此时有课");
      if (excuse === null) return;
      await sendCmd(el, "draw.enrol", { id: el.dataset.id, joined: false, excuse: excuse.trim() }, "已请假豁免本轮");
      return;
    }
    if (act === "drawPick") {
      a().sfx("win");
      await sendCmd(el, "draw.pick", { id: el.dataset.id, rev: Number(el.dataset.rev) }, "🎯 开奖完成，结果已永久存证！");
      return;
    }
    if (act === "drawCancel") {
      if (!window.confirm("确定取消本轮抽签？")) return;
      await sendCmd(el, "draw.cancel", { id: el.dataset.id }, "已取消本轮");
      return;
    }
    if (act === "drawTask") {
      await sendCmd(el, "draw.task", { id: el.dataset.id, next: el.dataset.next }, r => r.earned ? "感谢顶锅！获得 +" + r.earned + " 功德分！" : "任务状态已更新");
      return;
    }
    if (act === "drawShield") {
      if (!window.confirm("消耗 1 枚免死金牌免除自己并重抽替补室友？")) return;
      a().sfx("win");
      await sendCmd(el, "draw.shield", { id: el.dataset.id }, "🛡️ 免死金牌生效！已抽出替补人选");
      return;
    }

    // Wheel Spin
    if (act === "spinWheel") {
      if (ui.wheelSpinning) return;
      const list = ui.wheelNames && ui.wheelNames.length >= 2 ? ui.wheelNames : getPlayerNames();
      const fullList = list.length >= 2 ? list : ["室友A", "室友B", "室友C", "室友D"];
      const winIdx = Math.floor(Math.random() * fullList.length);
      const step = 360 / fullList.length;
      const targetCenter = (winIdx + 0.5) * step;
      const delta = 360 * 5 + (360 - targetCenter - (ui.wheelAngle % 360) + 360) % 360;
      ui.wheelSpinning = true;
      ui.wheelAngle += delta;
      const svg = document.getElementById("wheelSvg");
      if (svg) svg.style.transform = "rotate(" + ui.wheelAngle + "deg)";
      a().sfx("dice");
      setTimeout(() => {
        ui.wheelSpinning = false;
        ui.wheelWinner = fullList[winIdx];
        a().sfx("win");
        rerenderCurrent();
      }, 3450);
      return;
    }

    // Local Lady Card
    if (act === "ladyLocalDraw") {
      const s = ui.ladyLocal;
      if (!s.deck.length) return;
      const players = getPlayerNames();
      const byName = players[s.turnIdx % players.length];
      const card = s.deck.pop();
      const rule = s.rules[card.rank] || DEFAULT_LADY_RULES[card.rank];
      let special = "";
      s.kingAlert = false;
      if (card.rank === "2") {
        const prev = s.queen;
        s.queen = byName;
        special = prev && prev !== byName ? "👑 陪喝小姐交接！" + byName + " 接替 " + prev + "！" : "👑 " + byName + " 成为本局陪喝小姐！";
      } else if (card.rank === "8") {
        s.toilets.push(byName);
        special = "🚻 " + byName + " 喜提硬通货厕所牌！";
      } else if (card.rank === "10") {
        s.crazy = byName;
        special = "🤪 " + byName + " 成为神经病，全场禁止搭理TA！";
      } else if (card.rank === "K") {
        s.kingsDrawn++;
        if (s.kingsDrawn >= 4) {
          s.kingAlert = true;
          special = "💣 第 4 张 K 爆雷！" + byName + " 一锅端公杯地雷！";
          a().sfx("boom");
        } else {
          special = "💣 已翻出第 " + s.kingsDrawn + " / 4 张 K，往公杯加料！";
        }
      }
      if (!s.kingAlert) a().sfx("flip");
      const entry = { ...card, byName, ruleTitle: rule.title, ruleDesc: rule.desc, special };
      s.lastCard = entry;
      s.history.unshift(entry);
      s.turnIdx++;
      rerenderCurrent();
      return;
    }
    if (act === "ladyLocalReset") { initLocalLady(); a().sfx("flip"); rerenderCurrent(); return; }

    // Local Zhajinhua
    if (act === "zjhLocalRestart") { startLocalZjh(); a().sfx("flip"); rerenderCurrent(); return; }
    if (act === "zjhLocalPeek") { ui.localZjh.seats[0].seen = true; a().sfx("flip"); rerenderCurrent(); return; }
    if (act === "zjhLocalCall" || act === "zjhLocalRaise") {
      const z = ui.localZjh;
      const me = z.seats[0];
      if (act === "zjhLocalRaise") z.currentBet = Math.min(8, z.currentBet + 1);
      const cost = me.seen ? z.currentBet * 2 : z.currentBet;
      me.bet += cost;
      z.pot += cost;
      z.logs.unshift("🪙 你" + (me.seen ? "明注" : "闷注") + (act === "zjhLocalRaise" ? "加注 " : "跟注 ") + cost);
      a().sfx("flip");
      runLocalZjhBots();
      rerenderCurrent();
      return;
    }
    if (act === "zjhLocalCompare") {
      const z = ui.localZjh;
      const me = z.seats[0];
      const target = z.seats.find(s => s.id === el.dataset.target);
      const cost = me.seen ? z.currentBet * 2 : z.currentBet;
      me.bet += cost;
      z.pot += cost;
      const cmp = cmpZjhLocal(me.cards, target.cards);
      if (cmp > 0) {
        target.folded = true;
        z.logs.unshift("⚔️ 你与 " + target.name + " 比牌胜出！");
      } else {
        me.folded = true;
        z.logs.unshift("⚔️ 你与 " + target.name + " 比牌落败出局！");
      }
      const left = z.seats.filter(s => !s.folded);
      if (left.length <= 1) {
        z.phase = "settled";
        z.winner = left[0].name;
        a().sfx(left[0].id === "me" ? "win" : "boom");
      } else {
        runLocalZjhBots();
      }
      rerenderCurrent();
      return;
    }
    if (act === "zjhLocalFold") {
      const z = ui.localZjh;
      z.seats[0].folded = true;
      z.phase = "settled";
      const left = z.seats.filter(s => !s.folded);
      z.winner = left[0]?.name || "对手";
      z.logs.unshift("🏳️ 你选择弃牌，" + z.winner + " 获胜");
      rerenderCurrent();
      return;
    }

    // Local Dice Toolbox
    if (act === "diceTab") { ui.diceTab = el.dataset.val; rerenderCurrent(); return; }
    if (act === "diceRollLiar") {
      ui.diceLocal.rolling = true;
      ui.diceLocal.liar = Array.from({ length: 5 }, () => Math.floor(Math.random() * 6) + 1);
      a().sfx("dice");
      rerenderCurrent();
      setTimeout(() => { ui.diceLocal.rolling = false; }, 450);
      return;
    }
    if (act === "diceToggleCover") { ui.diceLocal.covered = !ui.diceLocal.covered; a().sfx("flip"); rerenderCurrent(); return; }
    if (act === "diceRoll789") {
      const v1 = Math.floor(Math.random() * 6) + 1;
      const v2 = Math.floor(Math.random() * 6) + 1;
      const sum = v1 + v2;
      const pm = PENALTY_MODES[ui.penaltyMode];
      ui.diceLocal.d789 = [v1, v2];
      ui.diceLocal.rolling = true;
      if (sum === 7) { ui.diceLocal.cup789++; ui.diceLocal.msg789 = "7️⃣ 点数为 7 · 往公杯加料！安全过关！"; a().sfx("dice"); }
      else if (sum === 8) { ui.diceLocal.msg789 = "8️⃣ 点数为 8 · 触发：" + pm.half + "！"; a().sfx("boom"); }
      else if (sum === 9) { ui.diceLocal.msg789 = "9️⃣ 点数为 9 · 触发：" + pm.full + "（含公杯加料）！"; ui.diceLocal.cup789 = 0; a().sfx("boom"); }
      else { ui.diceLocal.msg789 = "✨ 点数为 " + sum + " · 安全过关，传给下一位！"; a().sfx("dice"); }
      rerenderCurrent();
      setTimeout(() => { ui.diceLocal.rolling = false; }, 450);
      return;
    }
    if (act === "diceReset789") { ui.diceLocal.cup789 = 0; rerenderCurrent(); return; }
    if (act === "diceHighCount") {
      const n = Number(el.dataset.val);
      ui.diceLocal.highCount = n;
      ui.diceLocal.highVals = Array.from({ length: n }, () => Math.floor(Math.random() * 6) + 1);
      rerenderCurrent();
      return;
    }
    if (act === "diceRollHigh") {
      const vals = Array.from({ length: ui.diceLocal.highCount }, () => Math.floor(Math.random() * 6) + 1);
      ui.diceLocal.highVals = vals;
      ui.diceLocal.rolling = true;
      const sum = vals.reduce((x, y) => x + y, 0);
      ui.diceLocal.highHistory.unshift("🎲 摇出 [" + vals.join(", ") + "] = " + sum + " 点");
      a().sfx("dice");
      rerenderCurrent();
      setTimeout(() => { ui.diceLocal.rolling = false; }, 450);
      return;
    }
    if (act === "diceRollCustom") {
      ui.diceLocal.customIdx = Math.floor(Math.random() * 6);
      a().sfx("dice");
      rerenderCurrent();
      return;
    }

    // Roulette & Mines
    if (act === "rouletteMode") { ui.roulette.mode = el.dataset.val; rerenderCurrent(); return; }
    if (act === "revolverFire") {
      const r = ui.roulette;
      if (r.step === r.bullet) {
        r.step++;
        r.boom = true;
        r.msg = "第 " + r.step + " 发中弹！受罚：" + PENALTY_MODES[ui.penaltyMode].full;
        a().sfx("boom");
      } else {
        r.step++;
        r.msg = "咔哒！空弹安全过关，请传给下一位！";
        a().sfx("tick");
      }
      rerenderCurrent();
      return;
    }
    if (act === "revolverReset") {
      ui.roulette.bullet = Math.floor(Math.random() * 6);
      ui.roulette.step = 0;
      ui.roulette.boom = false;
      ui.roulette.msg = "弹巢已重新转动，请第一位勇士扣扳机！";
      a().sfx("flip");
      rerenderCurrent();
      return;
    }
    if (act === "mineOpen") {
      const cell = ui.roulette.mines[Number(el.dataset.idx)];
      if (!cell || cell.opened || ui.roulette.mineBoom) return;
      cell.opened = true;
      if (cell.isBomb) { ui.roulette.mineBoom = true; a().sfx("boom"); }
      else { ui.roulette.mineSafeCount++; a().sfx("flip"); }
      rerenderCurrent();
      return;
    }
    if (act === "mineReset") { initMines(); a().sfx("flip"); rerenderCurrent(); return; }

    // Number Bomb
    if (act === "bombReset") {
      ui.bomb = { min: 1, max: 100, secret: Math.floor(Math.random() * 98) + 2, over: false, turns: 0, msg: "安全区间 1 ~ 100，轮流报数！" };
      a().sfx("flip");
      rerenderCurrent();
      return;
    }

    // Tipsy Cards
    if (act === "tipsyDeck") { ui.tipsy.deck = el.dataset.val; rerenderCurrent(); return; }
    if (act === "tipsyDraw") {
      const pm = PENALTY_MODES[ui.penaltyMode];
      const names = shuffle(getPlayerNames());
      const A = names[0] || "室友A";
      const B = names[1] || "室友B";
      const pool = PARTY_CARDS[ui.tipsy.deck] || PARTY_CARDS.named;
      let raw = pool[Math.floor(Math.random() * pool.length)];
      raw = raw.replaceAll("{A}", A).replaceAll("{B}", B).replaceAll("{sip}", pm.sip).replaceAll("{half}", pm.half).replaceAll("{full}", pm.full);
      ui.tipsy.text = raw;
      ui.tipsy.tag = ui.tipsy.deck === "named" ? "🥂 室友实名派对卡" : ui.tipsy.deck === "never" ? "🙈 我从来没有（做过的人 " + pm.sip + "）" : "🎭 真心话大冒险";
      a().sfx("flip");
      rerenderCurrent();
      return;
    }

    // Rhythm Referee
    if (act === "rhythmMode") { clearInterval(ui.rhythm.timerId); ui.rhythm.running = false; ui.rhythm.mode = el.dataset.val; rerenderCurrent(); return; }
    if (act === "rhythmNewTopic") {
      ui.rhythm.topic = RHYTHM_TOPICS[Math.floor(Math.random() * RHYTHM_TOPICS.length)];
      a().sfx("flip");
      rerenderCurrent();
      return;
    }
    if (act === "rhythmNextTurn") {
      clearInterval(ui.rhythm.timerId);
      ui.rhythm.seconds = 3;
      ui.rhythm.running = true;
      a().sfx("tick");
      rerenderCurrent();
      ui.rhythm.timerId = setInterval(() => {
        ui.rhythm.seconds--;
        if (ui.rhythm.seconds <= 0) {
          clearInterval(ui.rhythm.timerId);
          ui.rhythm.running = false;
          a().sfx("boom");
          a().toast("⏰ 超时卡壳！触发惩罚！");
        } else {
          a().sfx("tick");
        }
        if (a().route()?.name === "rhythm") rerenderCurrent();
        else clearInterval(ui.rhythm.timerId);
      }, 1000);
      return;
    }
    if (act === "rhythmStop") { clearInterval(ui.rhythm.timerId); ui.rhythm.running = false; rerenderCurrent(); return; }
    if (act === "sevenNext") { ui.rhythm.sevenNum++; a().sfx("tick"); rerenderCurrent(); return; }
    if (act === "sevenReset") { ui.rhythm.sevenNum = 1; rerenderCurrent(); return; }

    // Local Undercover
    if (act === "localUcShow") { ui.localUc.showing = true; a().sfx("flip"); rerenderCurrent(); return; }
    if (act === "localUcNext") {
      ui.localUc.showing = false;
      ui.localUc.idx++;
      if (ui.localUc.idx >= ui.localUc.players.length) ui.localUc.phase = "vote";
      rerenderCurrent();
      return;
    }
    if (act === "localUcOut") {
      const p = ui.localUc.players[Number(el.dataset.idx)];
      p.out = true;
      const alive = ui.localUc.players.filter(x => !x.out);
      const spiesLeft = alive.filter(x => x.isSpy).length;
      if (spiesLeft === 0) { ui.localUc.finished = true; ui.localUc.result = "🎉 卧底被抓住了！平民阵营获胜！"; a().sfx("win"); }
      else if (alive.length <= 2) { ui.localUc.finished = true; ui.localUc.result = "🕶️ 卧底潜伏到最后！卧底阵营获胜！"; a().sfx("boom"); }
      else { a().sfx("flip"); }
      rerenderCurrent();
      return;
    }
    if (act === "localUcReset") { ui.localUc = null; rerenderCurrent(); return; }

    // Online Room Actions
    if (act === "roomJoin") { await sendCmd(el, "game.join", { roomId }, "已加入房间！"); return; }
    if (act === "roomEnd") {
      if (!window.confirm("结束这场联机游戏并归档到寝室战绩（全寝参与成员 +5 功德分）？")) return;
      await sendCmd(el, "game.end", { roomId }, "游戏已结束，战绩已保存（+5 功德分）");
      a().go("games");
      return;
    }
    if (act === "ladyOnlineDraw") { a().sfx("flip"); await sendCmd(el, "game.lady.draw", { roomId }); return; }
    if (act === "ladyOnlineReset") { await sendCmd(el, "game.lady.reset", { roomId }, "已重新洗牌 52 张"); return; }
    if (act === "zjhStart") { a().sfx("flip"); await sendCmd(el, "game.zjh.start", { roomId }, "已发牌，好手气！"); return; }
    if (act === "zjhPeek") { a().sfx("flip"); await sendCmd(el, "game.zjh.peek", { roomId }); return; }
    if (act === "zjhCall") { a().sfx("flip"); await sendCmd(el, "game.zjh.call", { roomId }); return; }
    if (act === "zjhRaise") { a().sfx("flip"); await sendCmd(el, "game.zjh.raise", { roomId, step: 1 }); return; }
    if (act === "zjhCompare") { a().sfx("win"); await sendCmd(el, "game.zjh.compare", { roomId, targetId: el.dataset.target }); return; }
    if (act === "zjhFold") { await sendCmd(el, "game.zjh.fold", { roomId }, "已弃牌"); return; }
    if (act === "diceOnlineRoll") { a().sfx("dice"); await sendCmd(el, "game.dice.roll", { roomId }, "骰子已摇好！"); return; }
    if (act === "diceOnlineWild") { await sendCmd(el, "game.dice.wild", { roomId }, "已切换 斋/飞 规则"); return; }
    if (act === "diceOnlineReveal") { a().sfx("win"); await sendCmd(el, "game.dice.reveal", { roomId }, "全体开盅！"); return; }
    if (act === "diceOnlineNext") { await sendCmd(el, "game.dice.next", { roomId }, "已开启新一轮大话骰"); return; }
    if (act === "ucOnlineVote") { await sendCmd(el, "game.uc.vote", { roomId, targetId: el.dataset.target }, "已提交怀疑投票"); return; }
    if (act === "ucOnlineSettle") { a().sfx("win"); await sendCmd(el, "game.uc.settle", { roomId }, "本轮投票已结算"); return; }
    if (act === "ucOnlineRestart") { await sendCmd(el, "game.uc.start", { roomId }, "新一轮已随机发词！"); return; }
    if (act === "mlVote") { await sendCmd(el, "game.ml.vote", { roomId, targetId: el.dataset.target }, "已秘密投票"); return; }
    if (act === "mlReveal") { a().sfx("win"); await sendCmd(el, "game.ml.reveal", { roomId }, "本轮得票王揭晓！"); return; }
    if (act === "mlNext") { await sendCmd(el, "game.ml.next", { roomId }, "已切到下一题"); return; }
  });

  window.gamesUI = {
    homeWidget,
    hub,
    drawPage,
    ladyPage,
    zjhPage,
    dicePage,
    roulettePage,
    bombPage,
    tipsyPage,
    rhythmPage,
    undercoverPage,
    mostLikelyPage,
    partyRoom,
    afterRender,
    isLocalActive
  };
})();
