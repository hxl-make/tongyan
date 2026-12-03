const store = require("../../../utils/store");
const { PENALTY_MODES } = require("../../../utils/constants");
const { toast, vibrate } = require("../../../utils/sync");

function randDie() {
  return Math.floor(Math.random() * 6) + 1;
}

Page({
  data: {
    isDark: false,
    penalty: PENALTY_MODES[0],
    subMode: 0, // 0 大话骰, 1 789, 2 比大小, 3 自定义骰

    // 0: Liar's dice
    liarTop: [1, 3, 5],
    liarBottom: [2, 6],
    peeking: false,
    revealed: false,

    // 1: 789
    d1: 3,
    d2: 4,
    pool789: 1,
    sum789: 7,
    isHit789: true,
    outcome789: "",

    // 2: High-Low
    hlRows: [],
    hasHlScores: false,

    // 3: Custom 6-face
    faces: ["喝半杯", "指定下家", "说句真心话", "安全逃过", "干一杯", "夸夸全场"],
    customIdx: 0,
    editingFaces: false
  },

  _hlMap: {},
  _lastShake: 0,
  _accelBound: false,

  onLoad() {
    this._accelHandler = (res) => {
      if (this.data.subMode !== 0) return;
      const g = Math.sqrt(res.x * res.x + res.y * res.y + res.z * res.z);
      const now = Date.now();
      if (g > 2.2 && now - this._lastShake > 1000) {
        this._lastShake = now;
        this.onRollLiar();
      }
    };
    this.rollLiarSilent();
    this.update789Outcome(3, 4, 1);
  },

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
    this.refreshHighLow();
    if (this.data.subMode === 0) this.startShakeSensor();
  },

  onHide() {
    this.stopShakeSensor();
  },

  onUnload() {
    this.stopShakeSensor();
  },

  startShakeSensor() {
    if (this._accelBound) return;
    this._accelBound = true;
    try {
      wx.onAccelerometerChange(this._accelHandler);
      wx.startAccelerometer({ interval: "ui" });
    } catch (e) {
      // Simulator without accelerometer
    }
  },

  stopShakeSensor() {
    if (!this._accelBound) return;
    this._accelBound = false;
    try {
      wx.offAccelerometerChange(this._accelHandler);
      wx.stopAccelerometer();
    } catch (e) {
      // Ignore
    }
  },

  onPenaltyChange(e) {
    this.setData({ penalty: e.detail.mode });
    this.update789Outcome(this.data.d1, this.data.d2, this.data.pool789);
    this.refreshHighLow();
  },

  onSwitchSub(e) {
    const subMode = Number(e.currentTarget.dataset.idx);
    this.setData({ subMode });
    if (subMode === 0) this.startShakeSensor();
    else this.stopShakeSensor();
  },

  // ===== 0: Liar's Dice =====

  rollLiarSilent() {
    const dice = [randDie(), randDie(), randDie(), randDie(), randDie()].sort((a, b) => a - b);
    this.setData({
      liarTop: dice.slice(0, 3),
      liarBottom: dice.slice(3, 5),
      revealed: false
    });
  },

  onRollLiar() {
    this.rollLiarSilent();
    vibrate("heavy");
    toast("🎲 已摇骰，长按骰盅偷看点数");
  },

  onPeekStart() {
    this.setData({ peeking: true });
    vibrate("light");
  },

  onPeekEnd() {
    this.setData({ peeking: false });
  },

  onToggleReveal() {
    vibrate("medium");
    this.setData({ revealed: !this.data.revealed });
  },

  // ===== 1: 789 =====

  update789Outcome(d1, d2, pool) {
    const sum = d1 + d2;
    const p = this.data.penalty;
    let outcome = `✅ ${sum} 点安全通过，交下一位！`;
    if (sum === 7) outcome = `🎯 7 点加料！往公杯再加一份（当前公杯 ${pool} 份）`;
    else if (sum === 8) outcome = `🍺 8 点受罚！${p.half}`;
    else if (sum === 9) outcome = `💥 9 点满堂红！清空公杯（${p.full}）`;

    this.setData({
      d1,
      d2,
      pool789: pool,
      sum789: sum,
      isHit789: sum >= 7 && sum <= 9,
      outcome789: outcome
    });
  },

  onRoll789() {
    const d1 = randDie();
    const d2 = randDie();
    let pool = this.data.pool789;
    if (d1 + d2 === 7) pool += 1;
    if (d1 + d2 === 9) pool = 1;
    vibrate("heavy");
    this.update789Outcome(d1, d2, pool);
  },

  // ===== 2: High-Low =====

  refreshHighLow() {
    const state = store.getState();
    const names = state.members.length ? state.members.map((m) => m.name) : ["小禾", "阿远", "陈晨"];
    const sums = Object.keys(this._hlMap).map((k) => this._hlMap[k].reduce((a, b) => a + b, 0));
    const minSum = sums.length ? Math.min(...sums) : null;
    const maxSum = sums.length ? Math.max(...sums) : null;
    const p = this.data.penalty;

    const hlRows = names.map((name) => {
      const rolled = this._hlMap[name] || null;
      const sum = rolled ? rolled.reduce((a, b) => a + b, 0) : null;
      const isMin = sums.length >= 2 && sum === minSum;
      const isMax = sums.length >= 2 && sum === maxSum;
      let badge = sum != null ? `${sum} 点` : "";
      if (isMin) badge = `垫底·${p.sip}`;
      else if (isMax) badge = "🏆 最高点";
      return {
        name,
        rolled: !!rolled,
        detailText: rolled ? `${rolled.join(" + ")} = ${sum} 点` : "",
        badge,
        isMin
      };
    });

    this.setData({ hlRows, hasHlScores: sums.length > 0 });
  },

  onRollHighLow(e) {
    const name = e.currentTarget.dataset.name;
    this._hlMap[name] = [randDie(), randDie(), randDie()];
    vibrate("heavy");
    this.refreshHighLow();
  },

  onResetHighLow() {
    this._hlMap = {};
    this.refreshHighLow();
  },

  // ===== 3: Custom 6-face Die =====

  onRollCustom() {
    vibrate("heavy");
    this.setData({ customIdx: Math.floor(Math.random() * 6) });
  },

  onToggleEditFaces() {
    this.setData({ editingFaces: !this.data.editingFaces });
  },

  onFaceInput(e) {
    const idx = Number(e.currentTarget.dataset.idx);
    const faces = [...this.data.faces];
    faces[idx] = e.detail.value.slice(0, 14);
    this.setData({ faces });
  },

  onShareAppMessage() {
    return {
      title: "🎲 同檐摇骰子工具箱：手机摇一摇大话骰 + 789 + 比大小 + 自定义骰！",
      path: "/pkg_games/pages/dice/index"
    };
  }
});
