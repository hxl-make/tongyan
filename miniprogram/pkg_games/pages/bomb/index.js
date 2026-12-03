const store = require("../../../utils/store");
const { PENALTY_MODES } = require("../../../utils/constants");
const { toast, vibrate } = require("../../../utils/sync");

function randSecret() {
  return Math.floor(Math.random() * 98) + 2; // 2..99
}

Page({
  data: {
    isDark: false,
    penalty: PENALTY_MODES[0],
    low: 1,
    high: 100,
    mid: 50,
    canHalf: true,
    secret: 50,
    input: "",
    boom: false,
    attempts: 0
  },

  onLoad() {
    this.reset();
  },

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
  },

  onPenaltyChange(e) {
    this.setData({ penalty: e.detail.mode });
  },

  reset() {
    this.setData({
      low: 1,
      high: 100,
      mid: 50,
      canHalf: true,
      secret: randSecret(),
      input: "",
      boom: false,
      attempts: 0
    });
  },

  onInput(e) {
    const clean = String(e.detail.value || "").replace(/\D/g, "").slice(0, 3);
    this.setData({ input: clean });
  },

  submitNumber(rawVal) {
    const { low, high, secret, attempts } = this.data;
    const g = parseInt(rawVal, 10);
    if (Number.isNaN(g) || g <= low || g >= high) {
      toast(`请输入 ${low} 到 ${high} 之间的整数`);
      return;
    }
    const nextAttempts = attempts + 1;
    if (g === secret) {
      vibrate("heavy");
      store.recordGame("数字炸弹", `第 ${nextAttempts} 轮踩中炸弹数字 ${secret}！`);
      this.setData({ boom: true, attempts: nextAttempts, input: "" });
      return;
    }
    const nextLow = g < secret ? g : low;
    const nextHigh = g > secret ? g : high;
    const mid = Math.floor((nextLow + nextHigh) / 2);
    vibrate("light");
    this.setData({
      low: nextLow,
      high: nextHigh,
      mid,
      canHalf: mid > nextLow && mid < nextHigh,
      attempts: nextAttempts,
      input: ""
    });
  },

  onSubmit() {
    this.submitNumber(this.data.input);
  },

  onHalfGuess() {
    this.submitNumber(this.data.mid);
  },

  onReset() {
    this.reset();
  }
});
