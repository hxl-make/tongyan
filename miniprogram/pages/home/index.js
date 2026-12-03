const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { STATUS_PRESETS } = require("../../utils/constants");
const { toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    dormName: "",
    me: null,
    myStatus: STATUS_PRESETS[0],
    presets: STATUS_PRESETS,
    members: [],
    latestReminder: null,
    latestNotice: null,
    activeMeal: null,
    ledgerSummary: "账目已两清",
    dutyName: "待安排",
    statusNoteInput: "",
    editingNote: false
  },

  onShow() {
    this.refresh();
  },

  refresh() {
    const app = getApp();
    app.applyNavTheme();
    const isDark = app.isDark();
    const state = store.getState();
    const me = state.members.find((m) => m.id === state.activeMemberId) || state.members[0] || null;
    const myStatus = STATUS_PRESETS.find((p) => p.id === (me && me.statusId)) || STATUS_PRESETS[0];

    const members = state.members.map((m, idx) => {
      const preset = STATUS_PRESETS.find((p) => p.id === m.statusId) || STATUS_PRESETS[0];
      const nameStr = m.name || "友";
      return {
        id: m.id,
        name: nameStr,
        avatarChar: nameStr.charAt(nameStr.length - 1),
        colorIdx: idx % 3,
        isMe: me ? m.id === me.id : false,
        statusIcon: preset.icon,
        statusLabel: preset.label,
        statusNote: m.statusNote || ""
      };
    });

    const activeMeal = state.mealOrders.find((o) => o.phase === "open" || o.phase === "buying") || null;
    const totals = me ? logic.myLedgerTotals(me.id, state.mealOrders, state.expenses) : { incoming: 0, outgoing: 0 };
    const ledgerSummary =
      totals.incoming > 0 || totals.outgoing > 0
        ? `收 ${logic.formatYuan(totals.incoming)} · 付 ${logic.formatYuan(totals.outgoing)}`
        : "账目已两清";

    const rot = state.chores.rotation && state.chores.rotation.length ? state.chores.rotation : state.members.map((m) => m.id);
    const dutyIdx = rot.length ? ((state.chores.index % rot.length) + rot.length) % rot.length : 0;
    const dutyMember = state.members.find((m) => m.id === rot[dutyIdx]);

    wx.setNavigationBarTitle({ title: `同檐 · ${state.dormName}` });

    this.setData({
      isDark,
      dormName: state.dormName,
      me,
      myStatus,
      members,
      latestReminder: state.reminders[0] || null,
      latestNotice: state.notices[0] || null,
      activeMeal: activeMeal
        ? {
            id: activeMeal.id,
            title: activeMeal.title,
            phaseLabel: activeMeal.phase === "open" ? "接单中" : "已截单",
            subtitle: `${activeMeal.ownerName} 代买 · 已点 ${activeMeal.items.length} 份 · ${activeMeal.deadlineLabel}`
          }
        : null,
      ledgerSummary,
      dutyName: dutyMember ? dutyMember.name : "待安排",
      statusNoteInput: me ? me.statusNote || "" : ""
    });
  },

  onToggleTheme() {
    store.toggleDarkMode();
    vibrate("light");
    this.refresh();
  },

  onSelectStatus(e) {
    const id = e.currentTarget.dataset.id;
    store.setMyStatus(id);
    vibrate("light");
    toast("状态已更新");
    this.refresh();
  },

  onToggleNoteEdit() {
    this.setData({ editingNote: !this.data.editingNote });
  },

  onNoteInput(e) {
    this.setData({ statusNoteInput: e.detail.value });
  },

  onSaveNote() {
    const cur = this.data.myStatus ? this.data.myStatus.id : "in_dorm";
    store.setMyStatus(cur, this.data.statusNoteInput);
    this.setData({ editingNote: false });
    toast("短签已保存");
    this.refresh();
  },

  onDismissReminder() {
    store.dismissLatestReminder();
    this.refresh();
  },

  onMealHeroTap() {
    if (this.data.activeMeal) {
      wx.navigateTo({ url: `/pages/meal-detail/index?id=${this.data.activeMeal.id}` });
    } else {
      wx.navigateTo({ url: "/pages/meal-new/index" });
    }
  },

  onGoDraw() {
    wx.navigateTo({ url: "/pkg_games/pages/draw/index" });
  },

  onGoGames() {
    wx.switchTab({ url: "/pages/games/index" });
  },

  onGoChores() {
    wx.navigateTo({ url: "/pages/chores/index" });
  },

  onGoLedger() {
    wx.switchTab({ url: "/pages/ledger/index" });
  },

  onGoRoom() {
    wx.switchTab({ url: "/pages/room/index" });
  },

  onShareAppMessage() {
    return {
      title: `同檐 · ${this.data.dormName} 寝室协作与聚会神器`,
      path: "/pages/home/index"
    };
  }
});
