const store = require("../../../utils/store");
const { PokerEngine } = require("../../../utils/logic");
const { PENALTY_MODES } = require("../../../utils/constants");
const { vibrate } = require("../../../utils/sync");

Page({
  data: {
    isDark: false,
    penalty: PENALTY_MODES[0],
    rule235: true,
    pot: 3,
    baseBet: 1,
    callCost: 1,
    mePeeked: false,
    finished: false,
    resultText: "",
    logText: "新局发牌完毕，底注 1 分（纯虚拟饮品积分），轮到你操作。",
    seats: []
  },

  _rawSeats: [],

  onLoad() {
    this.dealNew();
  },

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
  },

  dealNew() {
    const state = store.getState();
    const names = state.members.map((m) => m.name);
    const n0 = names[0] || "我";
    const n1 = names[1] || "室友B";
    const n2 = names[2] || "室友C";
    const deck = PokerEngine.shuffledDeck();
    this._rawSeats = [
      { name: n0, isHuman: true, cards: deck.slice(0, 3), peeked: false, folded: false, bet: 1 },
      { name: n1, isHuman: false, cards: deck.slice(3, 6), peeked: false, folded: false, bet: 1 },
      { name: n2, isHuman: false, cards: deck.slice(6, 9), peeked: false, folded: false, bet: 1 }
    ];
    this.syncSeats({
      pot: 3,
      baseBet: 1,
      finished: false,
      resultText: "",
      logText: "新局发牌完毕，底注 1 分（纯虚拟饮品积分），轮到你操作。"
    });
  },

  syncSeats(extra) {
    const finished = extra && extra.finished !== undefined ? extra.finished : this.data.finished;
    const baseBet = extra && extra.baseBet !== undefined ? extra.baseBet : this.data.baseBet;
    const me = this._rawSeats[0];
    const seats = this._rawSeats.map((s, idx) => {
      const reveal = finished || (s.isHuman && s.peeked);
      const evalLabel = reveal ? PokerEngine.evaluateZjh(s.cards).label : s.folded ? "已弃牌" : "暗牌";
      return {
        idx,
        name: s.name,
        displayName: s.isHuman ? `${s.name}（你）` : s.name,
        isHuman: s.isHuman,
        cards: s.cards,
        reveal,
        folded: s.folded,
        bet: s.bet,
        evalLabel,
        canCompare: !finished && !s.isHuman && !s.folded && !me.folded
      };
    });
    const callCost = me.peeked ? baseBet * 2 : baseBet;
    this.setData(Object.assign({ seats, callCost, mePeeked: me.peeked }, extra || {}));
  },

  onPenaltyChange(e) {
    this.setData({ penalty: e.detail.mode });
  },

  onToggleRule235(e) {
    this.setData({ rule235: e.detail.value });
  },

  finishGame(summary) {
    vibrate("heavy");
    store.recordGame("趣味炸金花", summary);
    this.syncSeats({ finished: true, resultText: summary });
  },

  runAiResponses(nextPot, curBase) {
    let p = nextPot;
    const msgs = [];
    for (let i = 1; i <= 2; i++) {
      const s = this._rawSeats[i];
      if (s.folded) continue;
      const ev = PokerEngine.evaluateZjh(s.cards);
      if (ev.category === 1 && ev.score[1] < 10 && Math.random() < 0.28) {
        s.folded = true;
        msgs.push(`${s.name} 弃牌`);
      } else {
        const add = ev.category >= 3 ? curBase * 2 : curBase;
        s.bet += add;
        s.peeked = true;
        p += add;
        msgs.push(`${s.name} 跟注 +${add}`);
      }
    }
    const alive = this._rawSeats.map((s, idx) => (!s.folded ? idx : -1)).filter((i) => i >= 0);
    if (alive.length === 1) {
      const w = this._rawSeats[alive[0]];
      this.setData({ pot: p });
      this.finishGame(`🎉 ${w.name} 凭气势赢下本局（奖池 ${p} 饮品分）！其余玩家${this.data.penalty.sip}`);
    } else {
      this.syncSeats({ pot: p, baseBet: curBase, logText: `${msgs.join(" · ")}，继续轮到你` });
    }
  },

  onPeek() {
    const me = this._rawSeats[0];
    me.peeked = true;
    vibrate("light");
    const ev = PokerEngine.evaluateZjh(me.cards).label;
    this.syncSeats({ logText: `已看牌：${ev}` });
  },

  onCall() {
    if (this.data.finished) return;
    const me = this._rawSeats[0];
    const cost = this.data.callCost;
    me.bet += cost;
    vibrate("light");
    this.runAiResponses(this.data.pot + cost, this.data.baseBet);
  },

  onRaise() {
    if (this.data.finished) return;
    const me = this._rawSeats[0];
    const raiseAmt = this.data.callCost + 1;
    const nextBase = Math.min(4, this.data.baseBet + 1);
    me.bet += raiseAmt;
    vibrate("medium");
    this.runAiResponses(this.data.pot + raiseAmt, nextBase);
  },

  onCompare(e) {
    if (this.data.finished) return;
    const targetIdx = Number(e.currentTarget.dataset.idx);
    const me = this._rawSeats[0];
    const opp = this._rawSeats[targetIdx];
    const cmp = PokerEngine.compareZjh(me.cards, opp.cards, this.data.rule235);
    const myEval = PokerEngine.evaluateZjh(me.cards).label;
    const oppEval = PokerEngine.evaluateZjh(opp.cards).label;

    if (cmp >= 0) {
      opp.folded = true;
      const alive = this._rawSeats.filter((s) => !s.folded);
      if (alive.length === 1) {
        this.finishGame(`🏆 ${me.name}(${myEval}) 击败 ${opp.name}(${oppEval}) 赢下全场！输家${this.data.penalty.half}`);
      } else {
        vibrate("medium");
        this.syncSeats({ logText: `⚔️ 比牌胜出！你(${myEval}) 淘汰了 ${opp.name}(${oppEval})` });
      }
    } else {
      me.folded = true;
      this.finishGame(`💥 比牌落败：${opp.name}(${oppEval}) 胜过 ${me.name}(${myEval})！你需${this.data.penalty.half}`);
    }
  },

  onFold() {
    if (this.data.finished) return;
    const me = this._rawSeats[0];
    me.folded = true;
    this.finishGame(`🏳️ ${me.name} 主动弃牌，认罚${this.data.penalty.sip}！`);
  },

  onShowdown() {
    if (this.data.finished) return;
    const alive = this._rawSeats.map((s, idx) => (!s.folded ? idx : -1)).filter((i) => i >= 0);
    let best = alive[0];
    for (let k = 1; k < alive.length; k++) {
      if (PokerEngine.compareZjh(this._rawSeats[alive[k]].cards, this._rawSeats[best].cards, this.data.rule235) > 0) {
        best = alive[k];
      }
    }
    const w = this._rawSeats[best];
    const label = PokerEngine.evaluateZjh(w.cards).label;
    this.finishGame(`🃏 全场摊牌！${w.name}(${label}) 最大！其余${this.data.penalty.half}`);
  },

  onNextRound() {
    vibrate("light");
    this.dealNew();
  },

  onShareAppMessage() {
    return {
      title: "♠️ 同檐趣味炸金花：纯饮品大冒险积分娱乐，快叫室友开局！",
      path: "/pkg_games/pages/zhajinhua/index"
    };
  }
});
