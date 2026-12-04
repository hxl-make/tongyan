const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { STATUS_PRESETS } = require("../../utils/constants");
const { toast, vibrate, joinLanDorm } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    needsOnboarding: false,
    obTab: 0,
    obDormName: "",
    obLeaderName: "",
    obExtraInput: "",
    obExtraMembers: [],
    obPasteText: "",
    obJoinName: "",
    obLanAddress: "",
    obBusy: false,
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

    if (!store.isOnboarded()) {
      try {
        wx.hideTabBar({ animation: false });
      } catch (e) {
        // Ignore outside tab context
      }
      wx.setNavigationBarTitle({ title: "同檐 · 创建寝室" });
      this.setData({ isDark, needsOnboarding: true });
      return;
    }

    try {
      wx.showTabBar({ animation: false });
    } catch (e) {
      // Ignore outside tab context
    }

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
      needsOnboarding: false,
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

  onObSwitchTab(e) {
    this.setData({ obTab: Number(e.currentTarget.dataset.tab) || 0 });
  },

  onObDormInput(e) {
    this.setData({ obDormName: e.detail.value });
  },

  onObLeaderInput(e) {
    this.setData({ obLeaderName: e.detail.value });
  },

  onObExtraInput(e) {
    this.setData({ obExtraInput: e.detail.value });
  },

  onObAddExtra() {
    const clean = String(this.data.obExtraInput || "").trim().slice(0, 12);
    if (!clean) return;
    const leader = String(this.data.obLeaderName || "").trim().slice(0, 12);
    const list = this.data.obExtraMembers || [];
    if (clean === leader || list.indexOf(clean) >= 0) {
      toast(`室友昵称「${clean}」重复了`);
      return;
    }
    if (1 + list.length >= 6) {
      toast("小程序寝室最多支持 6 位成员");
      return;
    }
    this.setData({
      obExtraMembers: list.concat([clean]),
      obExtraInput: ""
    });
  },

  onObRemoveExtra(e) {
    const name = e.currentTarget.dataset.name;
    this.setData({
      obExtraMembers: (this.data.obExtraMembers || []).filter((n) => n !== name)
    });
  },

  onCreateDorm() {
    const pending = String(this.data.obExtraInput || "").trim().slice(0, 12);
    const list = this.data.obExtraMembers || [];
    const extras = pending ? list.concat([pending]) : list;
    const res = store.setupDorm(this.data.obDormName, this.data.obLeaderName, extras);
    if (!res.ok) {
      toast(res.error);
      return;
    }
    vibrate("medium");
    toast(`已创建寝室「${res.state.dormName}」`);
    this.setData({ obDormName: "", obLeaderName: "", obExtraInput: "", obExtraMembers: [] });
    this.refresh();
  },

  onObPasteInput(e) {
    this.setData({ obPasteText: e.detail.value });
  },

  onObImportClipboard() {
    wx.getClipboardData({
      success: (res) => {
        const text = res && res.data ? res.data : "";
        const out = store.importJson(text);
        if (!out.ok) {
          toast(out.error);
          return;
        }
        vibrate("medium");
        toast(`已加入「${out.state.dormName}」，可点顶部切换名字`);
        this.refresh();
      },
      fail() {
        toast("无法读取剪贴板，请手动粘贴到下方输入框");
      }
    });
  },

  onObImportPasted() {
    const out = store.importJson(this.data.obPasteText);
    if (!out.ok) {
      toast(out.error);
      return;
    }
    vibrate("medium");
    toast(`已加入「${out.state.dormName}」，可点顶部切换名字`);
    this.setData({ obPasteText: "" });
    this.refresh();
  },

  onObJoinNameInput(e) {
    this.setData({ obJoinName: e.detail.value });
  },

  onObLanInput(e) {
    this.setData({ obLanAddress: e.detail.value });
  },

  onObPullLan() {
    if (this.data.obBusy) return;
    this.setData({ obBusy: true });
    joinLanDorm(this.data.obLanAddress, this.data.obJoinName)
      .then((st) => {
        vibrate("medium");
        toast(`已一键加入「${st.dormName}」`);
        this.setData({ obLanAddress: "", obJoinName: "" });
        this.refresh();
      })
      .catch((err) => toast(err.message || "拉取失败"))
      .finally(() => this.setData({ obBusy: false }));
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
