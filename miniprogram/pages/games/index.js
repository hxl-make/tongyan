const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { ALL_GAMES } = require("../../utils/constants");
const { toast, vibrate } = require("../../utils/sync");

const FILTERS = ["全部", "抽签", "酒局", "卧谈"];

Page({
  data: {
    isDark: false,
    meName: "室友",
    merit: 0,
    shields: 0,
    shieldCost: logic.SHIELD_COST,
    filters: FILTERS,
    activeFilter: "全部",
    games: ALL_GAMES,
    history: []
  },

  onShow() {
    if (!store.isOnboarded()) {
      wx.switchTab({ url: "/pages/home/index" });
      return;
    }
    this.refresh();
  },

  refresh() {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const me = state.members.find((m) => m.id === state.activeMemberId) || state.members[0];
    const filter = this.data.activeFilter;
    const games = filter === "全部" ? ALL_GAMES : ALL_GAMES.filter((g) => g.category === filter);

    this.setData({
      isDark: app.isDark(),
      meName: me ? me.name : "室友",
      merit: me ? me.merit : 0,
      shields: me ? me.shields : 0,
      games,
      history: (state.gameHistory || []).slice(0, 6)
    });
  },

  onSelectFilter(e) {
    const tab = e.currentTarget.dataset.tab;
    this.setData({ activeFilter: tab });
    this.refresh();
  },

  onBuyShield() {
    const err = store.buyShield();
    if (err) {
      toast(err);
      return;
    }
    vibrate("medium");
    toast("兑换成功！获得 1 枚免死金牌 🛡️");
    this.refresh();
  },

  onOpenGame(e) {
    const url = e.currentTarget.dataset.url;
    if (url) wx.navigateTo({ url });
  },

  onShareAppMessage() {
    return {
      title: "同檐寝室团建：小姐牌、炸金花、摇骰子、天选打工人一应俱全！",
      path: "/pages/games/index"
    };
  }
});
