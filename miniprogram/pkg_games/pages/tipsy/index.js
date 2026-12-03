const store = require("../../../utils/store");
const { PokerEngine } = require("../../../utils/logic");
const {
  PENALTY_MODES,
  NAMED_CARD_TEMPLATES,
  NEVER_HAVE_I,
  TRUTH_OR_DARE
} = require("../../../utils/constants");
const { vibrate } = require("../../../utils/sync");

Page({
  data: {
    isDark: false,
    penalty: PENALTY_MODES[0],
    deckTab: 0, // 0 室友实名卡, 1 我从来没有, 2 真心话大冒险
    badgeText: "已自动带入寝室室友实名",
    cardText: ""
  },

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
    if (!this.data.cardText) {
      this.drawCard(this.data.deckTab);
    }
  },

  onPenaltyChange(e) {
    this.setData({ penalty: e.detail.mode });
  },

  onSwitchDeck(e) {
    const tab = Number(e.currentTarget.dataset.tab);
    this.drawCard(tab);
  },

  drawCard(tab) {
    const state = store.getState();
    const names = state.members.length ? state.members.map((m) => m.name) : ["小禾", "阿远", "陈晨"];
    let text = "";
    let badgeText = "已自动带入寝室室友实名";

    if (tab === 0) {
      const tpl = NAMED_CARD_TEMPLATES[Math.floor(Math.random() * NAMED_CARD_TEMPLATES.length)];
      const shuffled = PokerEngine.shuffleArray(names);
      const a = shuffled[0] || "室友A";
      const b = shuffled[1] || a;
      text = tpl.replace(/\{A\}/g, a).replace(/\{B\}/g, b);
      badgeText = "已自动带入寝室室友实名";
    } else if (tab === 1) {
      text = NEVER_HAVE_I[Math.floor(Math.random() * NEVER_HAVE_I.length)];
      badgeText = "符合者受罚";
    } else {
      text = TRUTH_OR_DARE[Math.floor(Math.random() * TRUTH_OR_DARE.length)];
      badgeText = "不敢做就受罚";
    }
    this.setData({ deckTab: tab, badgeText, cardText: text });
  },

  onNextCard() {
    vibrate("light");
    this.drawCard(this.data.deckTab);
  }
});
