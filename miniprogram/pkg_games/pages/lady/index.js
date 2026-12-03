const store = require("../../../utils/store");
const { PokerEngine } = require("../../../utils/logic");
const { PENALTY_MODES } = require("../../../utils/constants");
const { toast, vibrate } = require("../../../utils/sync");

Page({
  data: {
    isDark: false,
    penalty: PENALTY_MODES[0],
    extraGuest: "",
    guests: [],
    players: [],
    activePlayer: "室友",
    deckCount: 52,
    currentCard: null,
    currentDrawer: "",
    currentRule: null,
    penaltyHint: "",
    ladyHolder: "暂无",
    toiletHolder: "暂无",
    crazyHolder: "暂无",
    kingText: "0 / 4",
    rankChips: [],
    editingRank: "",
    editTitle: "",
    editDesc: ""
  },

  _deck: [],
  _turnIdx: 0,
  _kingCount: 0,

  onLoad() {
    this._deck = PokerEngine.shuffledDeck();
  },

  onShow() {
    this.refresh();
  },

  refresh() {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const players = state.members.map((m) => m.name).concat(this.data.guests);
    const safePlayers = players.length ? players : ["室友"];
    const activePlayer = safePlayers[this._turnIdx % safePlayers.length];
    const rankChips = PokerEngine.RANKS.map((r) => {
      const rule = state.ladyRules[r];
      return {
        rank: r,
        label: `${r} ${(rule && rule.title ? rule.title : "").slice(0, 4)}`
      };
    });
    const curCard = this.data.currentCard;
    const currentRule = curCard ? state.ladyRules[curCard.rank] : null;
    const pen = this.data.penalty;
    const penaltyHint = curCard && curCard.rank === "K" && this._kingCount === 4 ? pen.full : pen.sip;

    this.setData({
      isDark: app.isDark(),
      players: safePlayers,
      activePlayer,
      deckCount: this._deck.length,
      rankChips,
      currentRule,
      penaltyHint
    });
  },

  onPenaltyChange(e) {
    this.setData({ penalty: e.detail.mode });
    this.refresh();
  },

  onDrawNext() {
    if (this._deck.length === 0) {
      toast("52 张牌已抽完，请重新洗牌");
      return;
    }
    const drawn = this._deck.shift();
    const drawer = this.data.activePlayer;
    let { ladyHolder, toiletHolder, crazyHolder } = this.data;

    if (drawn.rank === "2") ladyHolder = drawer;
    if (drawn.rank === "8") toiletHolder = drawer;
    if (drawn.rank === "10") crazyHolder = drawer;
    if (drawn.rank === "K") {
      this._kingCount = Math.min(4, this._kingCount + 1);
      if (this._kingCount === 4) {
        store.recordGame("小姐牌", `${drawer} 抽到第 4 张 K，喜提公杯一锅端！`);
      }
    }

    this._turnIdx = (this._turnIdx + 1) % Math.max(1, this.data.players.length);
    vibrate("heavy");

    this.setData({
      currentCard: drawn,
      currentDrawer: drawer,
      ladyHolder,
      toiletHolder,
      crazyHolder,
      kingText: `${this._kingCount} / 4${this._kingCount === 4 ? " 爆杯!" : ""}`
    });
    this.refresh();
  },

  onReshuffle() {
    this._deck = PokerEngine.shuffledDeck();
    this._kingCount = 0;
    vibrate("medium");
    toast("已重新洗好 52 张牌");
    this.setData({
      currentCard: null,
      currentDrawer: "",
      currentRule: null,
      ladyHolder: "暂无",
      toiletHolder: "暂无",
      crazyHolder: "暂无",
      kingText: "0 / 4"
    });
    this.refresh();
  },

  onGuestInput(e) {
    this.setData({ extraGuest: e.detail.value });
  },

  onAddGuest() {
    const g = this.data.extraGuest.trim().slice(0, 8);
    if (!g) return;
    if (this.data.players.includes(g)) {
      toast("这个名字已在牌桌里");
      return;
    }
    this.setData({ guests: this.data.guests.concat([g]), extraGuest: "" });
    toast(`已加入牌桌：${g}`);
    this.refresh();
  },

  onOpenRuleEdit(e) {
    const rank = e.currentTarget.dataset.rank;
    const rule = store.getState().ladyRules[rank] || { title: "", desc: "" };
    this.setData({
      editingRank: rank,
      editTitle: rule.title,
      editDesc: rule.desc
    });
  },

  onCloseRuleEdit() {
    this.setData({ editingRank: "" });
  },

  onEditTitleInput(e) {
    this.setData({ editTitle: e.detail.value });
  },

  onEditDescInput(e) {
    this.setData({ editDesc: e.detail.value });
  },

  onSaveRule() {
    if (!this.data.editTitle.trim()) {
      toast("请填写规则名");
      return;
    }
    store.saveLadyRule(this.data.editingRank, this.data.editTitle, this.data.editDesc);
    toast(`已保存 [${this.data.editingRank}] 牌规`);
    this.setData({ editingRank: "" });
    this.refresh();
  },

  noop() {},

  onShareAppMessage() {
    return {
      title: "🃏 同檐小姐牌：52张 A–K 酒局规则，实时追踪公杯K与陪喝小姐！",
      path: "/pkg_games/pages/lady/index"
    };
  }
});
