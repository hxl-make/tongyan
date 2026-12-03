const store = require("../../../utils/store");
const logic = require("../../../utils/logic");
const { DRAW_PRESETS, WHEEL_PALETTE } = require("../../../utils/constants");
const { toast, vibrate } = require("../../../utils/sync");

const SIM_SPOTS = [
  { x: 75, y: 78 },
  { x: 245, y: 84 },
  { x: 160, y: 215 },
  { x: 78, y: 222 },
  { x: 242, y: 220 },
  { x: 160, y: 90 }
];

Page({
  data: {
    isDark: false,
    mode: 0, // 0 公平抽签, 1 命运转盘, 2 指尖锁人
    presets: DRAW_PRESETS,
    activity: "凑人头听讲座",
    count: 1,
    fairMode: true,
    candidates: [],
    excludedList: [],
    excuses: {},
    rounds: [],

    // Wheel state
    wheelEntries: [],
    newWheelEntry: "",
    spinning: false,
    wheelWinner: "",

    // Finger lock state
    touchRings: [],
    touchCount: 0,
    countdown: null,
    lockedId: null,
    fingerMsg: "多人同时把手指按在这里",
    hasSimOrLock: false
  },

  _wheelAngle: 0,
  _wheelCanvas: null,
  _wheelCtx: null,
  _wheelSize: 240,
  _wheelTimer: null,

  _realTouches: {},
  _simTouches: {},
  _padRect: null,
  _fingerTimer: null,

  onShow() {
    this.refresh(true);
    if (this.data.mode === 1) {
      this.initWheelCanvas();
    }
  },

  onHide() {
    this.clearTimers();
  },

  onUnload() {
    this.clearTimers();
  },

  clearTimers() {
    if (this._wheelTimer) {
      clearInterval(this._wheelTimer);
      this._wheelTimer = null;
    }
    if (this._fingerTimer) {
      clearInterval(this._fingerTimer);
      this._fingerTimer = null;
    }
  },

  refresh(initSelections) {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();

    const prevSelected = {};
    (this.data.candidates || []).forEach((c) => {
      prevSelected[c.id] = c.included;
    });

    const selectedIds = state.members
      .filter((m) => (initSelections || prevSelected[m.id] === undefined ? true : prevSelected[m.id]))
      .map((m) => m.id);

    const weights = logic.computeFairWeights(selectedIds, state.drawRounds, this.data.fairMode);
    const totalWeight = Math.max(
      1,
      selectedIds.reduce((acc, id) => acc + (weights[id] || 100), 0)
    );

    const candidates = state.members.map((m) => {
      const included = selectedIds.includes(m.id);
      const pct = included ? Math.round(((weights[m.id] || 100) * 100) / totalWeight) : 0;
      return {
        id: m.id,
        name: m.name,
        included,
        chipText: included ? `${m.name} ${pct}%` : `${m.name}(请假)`
      };
    });

    const excludedList = candidates.filter((c) => !c.included);

    const rounds = (state.drawRounds || []).slice(0, 8).map((r) => {
      const excuseParts = Object.keys(r.excuses || {}).map((k) => `${k}(${r.excuses[k]})`);
      const hasBackup = (r.entrantIds || []).some((id) => !(r.winnerIds || []).includes(id));
      const winners = (r.winnerIds || []).map((wId) => {
        const mem = state.members.find((m) => m.id === wId);
        const status = (r.taskStatuses && r.taskStatuses[wId]) || "offered";
        return {
          id: wId,
          name: mem ? mem.name : "室友",
          status,
          statusLabel: status === "accepted" ? "已接单" : status === "done" ? `已完成 +${r.rewardMerit || 20}` : "天选待回应",
          isDone: status === "done",
          canUseShield: status !== "done" && (mem ? mem.shields : 0) > 0 && hasBackup
        };
      });
      return {
        id: r.id,
        name: r.name,
        fairMode: r.fairMode,
        metaText: `${r.creatorName} 发起 · 候选 ${(r.entrantIds || []).length} 人`,
        excusesText: excuseParts.length ? `请假：${excuseParts.join("；")}` : "",
        winners,
        shieldLogs: r.shieldLogs || []
      };
    });

    const wheelEntries =
      this.data.wheelEntries && this.data.wheelEntries.length >= 2
        ? this.data.wheelEntries
        : state.members.map((m) => m.name);

    this.setData({
      isDark: app.isDark(),
      candidates,
      excludedList,
      rounds,
      wheelEntries
    });
  },

  onSwitchMode(e) {
    const mode = Number(e.currentTarget.dataset.mode);
    this.clearTimers();
    this.setData({ mode, spinning: false });
    if (mode === 1) {
      setTimeout(() => this.initWheelCanvas(), 60);
    }
    if (mode === 2) {
      setTimeout(() => this.measurePad(), 60);
    }
  },

  // ===== Mode 0: Fair Draw =====

  onPresetTap(e) {
    this.setData({ activity: e.currentTarget.dataset.text });
  },

  onActivityInput(e) {
    this.setData({ activity: e.detail.value });
  },

  onSelectCount(e) {
    this.setData({ count: Number(e.currentTarget.dataset.n) });
  },

  onToggleFairMode(e) {
    this.setData({ fairMode: e.detail.value });
    this.refresh(false);
  },

  onToggleCandidate(e) {
    const id = e.currentTarget.dataset.id;
    const candidates = this.data.candidates.map((c) =>
      c.id === id ? Object.assign({}, c, { included: !c.included }) : c
    );
    this.setData({ candidates });
    this.refresh(false);
  },

  onExcuseInput(e) {
    const id = e.currentTarget.dataset.id;
    this.setData({ [`excuses.${id}`]: e.detail.value });
  },

  onRunDraw() {
    const activity = this.data.activity.trim();
    if (!activity) {
      toast("请填写活动名称");
      return;
    }
    const entrantIds = this.data.candidates.filter((c) => c.included).map((c) => c.id);
    const excMap = {};
    this.data.excludedList.forEach((ex) => {
      const reason = String(this.data.excuses[ex.id] || "").trim();
      excMap[ex.name] = reason || "请假未参抽";
    });

    const out = store.runFairDraw(activity, this.data.count, this.data.fairMode, entrantIds, excMap);
    if (!out.ok) {
      toast(out.error);
      return;
    }
    vibrate("heavy");
    const state = store.getState();
    const names = out.round.winnerIds
      .map((id) => {
        const m = state.members.find((x) => x.id === id);
        return m ? m.name : "室友";
      })
      .join("、");
    toast(`🎯 天选打工人：${names}！`);
    this.refresh(false);
  },

  onUpdateTask(e) {
    const { roundId, winnerId, winnerName, status } = e.currentTarget.dataset;
    const earned = store.updateDrawTask(roundId, winnerId, status);
    vibrate("medium");
    if (status === "done") {
      toast(`${winnerName} 完成任务！功德 +${earned}`);
    } else {
      toast(`${winnerName} 已接下任务`);
    }
    this.refresh(false);
  },

  onUseShield(e) {
    const { roundId, winnerId, winnerName } = e.currentTarget.dataset;
    const err = store.useShieldOnDraw(roundId, winnerId);
    if (err) {
      toast(err);
      return;
    }
    vibrate("heavy");
    toast(`🛡️ ${winnerName} 亮出免死金牌，已重抽替补！`);
    this.refresh(false);
  },

  // ===== Mode 1: Wheel of Fortune (Canvas 2D) =====

  initWheelCanvas() {
    const query = wx.createSelectorQuery().in(this);
    query
      .select("#wheelCanvas")
      .fields({ node: true, size: true })
      .exec((res) => {
        if (!res || !res[0] || !res[0].node) return;
        const canvas = res[0].node;
        const ctx = canvas.getContext("2d");
        const dpr = wx.getWindowInfo ? wx.getWindowInfo().pixelRatio : wx.getSystemInfoSync().pixelRatio || 2;
        const size = Math.min(res[0].width || 240, res[0].height || 240);
        canvas.width = size * dpr;
        canvas.height = size * dpr;
        ctx.scale(dpr, dpr);
        this._wheelCanvas = canvas;
        this._wheelCtx = ctx;
        this._wheelSize = size;
        this.drawWheel(this._wheelAngle);
      });
  },

  drawWheel(angleDeg) {
    const ctx = this._wheelCtx;
    if (!ctx) return;
    const size = this._wheelSize;
    const entries = this.data.wheelEntries || [];
    const n = Math.max(1, entries.length);
    const cx = size / 2;
    const cy = size / 2;
    const r = size / 2 - 12;
    const sweepRad = (Math.PI * 2) / n;
    const baseRad = ((angleDeg - 90) * Math.PI) / 180;

    ctx.clearRect(0, 0, size, size);

    for (let i = 0; i < n; i++) {
      const start = baseRad + i * sweepRad;
      const end = start + sweepRad;
      ctx.beginPath();
      ctx.moveTo(cx, cy);
      ctx.arc(cx, cy, r, start, end);
      ctx.closePath();
      ctx.fillStyle = WHEEL_PALETTE[i % WHEEL_PALETTE.length];
      ctx.fill();
      ctx.lineWidth = 1.5;
      ctx.strokeStyle = "rgba(255,255,255,0.45)";
      ctx.stroke();

      const mid = start + sweepRad / 2;
      const tx = cx + r * 0.62 * Math.cos(mid);
      const ty = cy + r * 0.62 * Math.sin(mid) + 5;
      ctx.fillStyle = "#FFFFFF";
      ctx.font = "bold 14px sans-serif";
      ctx.textAlign = "center";
      ctx.fillText(String(entries[i] || "").slice(0, 6), tx, ty);
    }

    // Center hub
    ctx.beginPath();
    ctx.arc(cx, cy, 16, 0, Math.PI * 2);
    ctx.fillStyle = "#FFFFFF";
    ctx.fill();
    ctx.beginPath();
    ctx.arc(cx, cy, 9, 0, Math.PI * 2);
    ctx.fillStyle = "#006A60";
    ctx.fill();

    // Top pointer triangle
    ctx.beginPath();
    ctx.moveTo(cx, 16);
    ctx.lineTo(cx - 10, 0);
    ctx.lineTo(cx + 10, 0);
    ctx.closePath();
    ctx.fillStyle = "#BA1A1A";
    ctx.fill();
  },

  onWheelEntryInput(e) {
    this.setData({ newWheelEntry: e.detail.value });
  },

  onAddWheelEntry() {
    const clean = this.data.newWheelEntry.trim().slice(0, 10);
    if (!clean) return;
    if (this.data.wheelEntries.length >= 8) {
      toast("转盘最多支持 8 个选项");
      return;
    }
    const next = this.data.wheelEntries.concat([clean]);
    this.setData({ wheelEntries: next, newWheelEntry: "" }, () => this.drawWheel(this._wheelAngle));
  },

  onRemoveWheelEntry(e) {
    const idx = Number(e.currentTarget.dataset.idx);
    if (this.data.wheelEntries.length <= 2) {
      toast("至少保留 2 个选项");
      return;
    }
    const next = this.data.wheelEntries.filter((_, i) => i !== idx);
    this.setData({ wheelEntries: next }, () => this.drawWheel(this._wheelAngle));
  },

  onSpinWheel() {
    if (this.data.spinning || this.data.wheelEntries.length < 2) return;
    this.setData({ spinning: true, wheelWinner: "" });
    const startAngle = this._wheelAngle;
    const extra = 1440 + Math.random() * 1080;
    const duration = 2800;
    const startTime = Date.now();

    if (this._wheelTimer) clearInterval(this._wheelTimer);
    this._wheelTimer = setInterval(() => {
      const elapsed = Date.now() - startTime;
      const t = Math.min(1, elapsed / duration);
      // Cubic ease-out
      const eased = 1 - Math.pow(1 - t, 3);
      this._wheelAngle = startAngle + extra * eased;
      this.drawWheel(this._wheelAngle);

      if (t >= 1) {
        clearInterval(this._wheelTimer);
        this._wheelTimer = null;
        const norm = ((360 - (this._wheelAngle % 360)) + 360) % 360;
        const entries = this.data.wheelEntries;
        const idx = Math.floor(norm / (360 / entries.length)) % entries.length;
        vibrate("heavy");
        this.setData({ spinning: false, wheelWinner: entries[idx] });
      }
    }, 16);
  },

  onRecordWheel() {
    if (!this.data.wheelWinner) return;
    store.recordGame("命运转盘", `转盘命中：${this.data.wheelWinner}`);
    vibrate("light");
    toast("已记录战绩 +5 功德");
  },

  // ===== Mode 2: Multi-Touch Finger Lock =====

  measurePad() {
    wx.createSelectorQuery()
      .in(this)
      .select("#fingerPad")
      .boundingClientRect((rect) => {
        if (rect) this._padRect = rect;
      })
      .exec();
  },

  onPadTouch(e) {
    const touches = e.touches || [];
    const rect = this._padRect;
    const nextReal = {};
    touches.forEach((t) => {
      const x = rect ? t.clientX - rect.left : t.pageX;
      const y = rect ? t.clientY - rect.top : t.pageY;
      nextReal["r-" + t.identifier] = { x, y };
    });
    this._realTouches = nextReal;
    this.syncFingerState();
  },

  onAddSimTouch() {
    const keys = Object.keys(this._simTouches);
    if (keys.length >= 6) {
      toast("最多支持 6 根手指");
      return;
    }
    const spot = SIM_SPOTS[keys.length % SIM_SPOTS.length];
    this._simTouches["s-" + keys.length] = { x: spot.x, y: spot.y };
    this.syncFingerState();
  },

  onResetFinger() {
    if (this._fingerTimer) {
      clearInterval(this._fingerTimer);
      this._fingerTimer = null;
    }
    this._realTouches = {};
    this._simTouches = {};
    this.setData({
      touchRings: [],
      touchCount: 0,
      countdown: null,
      lockedId: null,
      fingerMsg: "多人同时把手指按在这里",
      hasSimOrLock: false
    });
  },

  syncFingerState() {
    const combined = Object.assign({}, this._realTouches, this._simTouches);
    const ids = Object.keys(combined);
    const count = ids.length;
    let lockedId = this.data.lockedId;

    if (count === 0) lockedId = null;

    if (count < 2) {
      if (this._fingerTimer) {
        clearInterval(this._fingerTimer);
        this._fingerTimer = null;
      }
      this.renderRings(combined, lockedId, null);
      return;
    }

    if (lockedId && combined[lockedId]) {
      this.renderRings(combined, lockedId, 0);
      return;
    }

    // Start fresh 3-step countdown whenever finger count changes
    lockedId = null;
    if (this._fingerTimer) clearInterval(this._fingerTimer);
    let sec = 3;
    this.renderRings(combined, null, sec);

    this._fingerTimer = setInterval(() => {
      sec -= 1;
      const curCombined = Object.assign({}, this._realTouches, this._simTouches);
      const curIds = Object.keys(curCombined);
      if (curIds.length < 2) {
        clearInterval(this._fingerTimer);
        this._fingerTimer = null;
        this.renderRings(curCombined, null, null);
        return;
      }
      if (sec <= 0) {
        clearInterval(this._fingerTimer);
        this._fingerTimer = null;
        const winner = curIds[Math.floor(Math.random() * curIds.length)];
        vibrate("heavy");
        store.recordGame("指尖锁人", `共 ${curIds.length} 根手指参与，已锁定天选者`);
        this.renderRings(curCombined, winner, 0);
      } else {
        vibrate("light");
        this.renderRings(curCombined, null, sec);
      }
    }, 750);
  },

  renderRings(combined, lockedId, countdown) {
    const ids = Object.keys(combined);
    const touchRings = ids.map((id, idx) => {
      const pos = combined[id];
      const isWinner = lockedId === id;
      return {
        id,
        x: Math.round(pos.x),
        y: Math.round(pos.y),
        color: isWinner ? "#FFD54F" : WHEEL_PALETTE[idx % WHEEL_PALETTE.length],
        isWinner
      };
    });

    let fingerMsg = "多人同时把手指按在这里";
    if (lockedId) fingerMsg = "🎯 已锁定天选手指！";
    else if (countdown != null && countdown > 0) fingerMsg = `稳住别松手… ${countdown}`;
    else if (ids.length === 1) fingerMsg = "已有 1 根手指，再来 1 位室友按住";

    this.setData({
      touchRings,
      touchCount: ids.length,
      countdown,
      lockedId,
      fingerMsg,
      hasSimOrLock: Object.keys(this._simTouches).length > 0 || !!lockedId
    });
  },

  onShareAppMessage() {
    const top = this.data.rounds[0];
    return {
      title: top ? `🎯 天选打工人「${top.name}」抽签结果已出炉！` : "🎯 天选打工人：不想去活动？交给防连黑公平抽签！",
      path: "/pkg_games/pages/draw/index"
    };
  }
});
