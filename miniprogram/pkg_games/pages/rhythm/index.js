const { PENALTY_MODES, GARDEN_THEMES } = require("../../../utils/constants");
const { vibrate } = require("../../../utils/sync");

Page({
  data: {
    isDark: false,
    penalty: PENALTY_MODES[0],
    tab: 0, // 0 逛三园, 1 逢七过

    theme: GARDEN_THEMES[0],
    running: false,
    remainingText: "3.0 s",
    progressPct: 100,
    isUrgent: false,
    streak: 0,
    timedOut: false,

    curNum: 1,
    sevenErr: ""
  },

  _timer: null,
  _remMs: 3000,

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
  },

  onHide() {
    this.stopTimer();
  },

  onUnload() {
    this.stopTimer();
  },

  stopTimer() {
    if (this._timer) {
      clearInterval(this._timer);
      this._timer = null;
    }
  },

  onPenaltyChange(e) {
    this.setData({ penalty: e.detail.mode });
  },

  onSwitchTab(e) {
    this.stopTimer();
    this.setData({ tab: Number(e.currentTarget.dataset.tab), running: false });
  },

  onChangeTheme() {
    this.stopTimer();
    const next = GARDEN_THEMES[Math.floor(Math.random() * GARDEN_THEMES.length)];
    this._remMs = 3000;
    this.setData({
      theme: next,
      running: false,
      timedOut: false,
      streak: 0,
      remainingText: "3.0 s",
      progressPct: 100,
      isUrgent: false
    });
  },

  startCountdown() {
    this.stopTimer();
    this._remMs = 3000;
    this.setData({
      running: true,
      timedOut: false,
      remainingText: "3.0 s",
      progressPct: 100,
      isUrgent: false
    });
    this._timer = setInterval(() => {
      this._remMs = Math.max(0, this._remMs - 50);
      const pct = Math.round((this._remMs / 3000) * 100);
      if (this._remMs <= 0) {
        this.stopTimer();
        vibrate("heavy");
        this.setData({
          running: false,
          timedOut: true,
          remainingText: "0.0 s",
          progressPct: 0,
          isUrgent: true
        });
      } else {
        this.setData({
          remainingText: `${(this._remMs / 1000).toFixed(1)} s`,
          progressPct: pct,
          isUrgent: this._remMs < 1000
        });
      }
    }, 50);
  },

  onGardenTap() {
    vibrate("light");
    const nextStreak = this.data.running ? this.data.streak + 1 : 1;
    this.setData({ streak: nextStreak });
    this.startCountdown();
  },

  onSayNumber() {
    const n = this.data.curNum;
    const shouldPass = n % 7 === 0 || String(n).includes("7");
    if (shouldPass) {
      vibrate("heavy");
      this.setData({ sevenErr: `💥 ${n} 应该拍手喊过！受罚：${this.data.penalty.sip}` });
    } else {
      vibrate("light");
      this.setData({ curNum: n + 1 });
    }
  },

  onClapPass() {
    const n = this.data.curNum;
    const shouldPass = n % 7 === 0 || String(n).includes("7");
    if (!shouldPass) {
      vibrate("heavy");
      this.setData({ sevenErr: `💥 ${n} 不是 7 的倍数也不含 7！受罚：${this.data.penalty.sip}` });
    } else {
      vibrate("light");
      this.setData({ curNum: n + 1 });
    }
  },

  onResetSeven() {
    this.setData({ curNum: 1, sevenErr: "" });
  }
});
