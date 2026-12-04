const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { STATUS_PRESETS } = require("../../utils/constants");
const { toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    dormName: "",
    members: [],
    canAddMember: true,
    choreSub: "",
    quietSub: "",
    toolsSub: "",
    themeSub: "",
    showAddModal: false,
    newMemberName: "",
    showRenameModal: false,
    renameInput: ""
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

    const members = state.members.map((m, idx) => {
      const preset = STATUS_PRESETS.find((p) => p.id === m.statusId) || STATUS_PRESETS[0];
      const active = m.id === state.activeMemberId;
      const nameStr = m.name || "友";
      return {
        id: m.id,
        name: nameStr,
        displayName: active ? `${nameStr}·我` : nameStr,
        avatarChar: nameStr.charAt(nameStr.length - 1),
        colorIdx: idx % 3,
        active,
        statusIcon: preset.icon,
        meritText: `功德 ${m.merit}${m.shields > 0 ? " 🛡️" + m.shields : ""}`
      };
    });

    const rot = state.chores.rotation && state.chores.rotation.length ? state.chores.rotation : state.members.map((m) => m.id);
    const dutyIdx = rot.length ? ((state.chores.index % rot.length) + rot.length) % rot.length : 0;
    const dutyMember = state.members.find((m) => m.id === rot[dutyIdx]);
    const acRes = logic.computeAcConsensus(state.acVotes);
    const themeLabel = state.darkMode === true ? "深色模式" : state.darkMode === false ? "浅色模式" : "跟随系统";

    this.setData({
      isDark: app.isDark(),
      dormName: state.dormName,
      members,
      canAddMember: state.members.length < 6,
      choreSub: `今日当值：${dutyMember ? dutyMember.name : "未排班"} · 清理赚功德分`,
      quietSub: `${state.quietRule.start}–${state.quietRule.end} · 预设温和提醒卡`,
      toolsSub: `${acRes.suggested != null ? "建议 " + acRes.suggested + "℃ · " : ""}${state.sharedItems.length} 件共享物 · ${state.notices.length} 条公告`,
      themeSub: `当前：${themeLabel}（点此切换）`
    });
  },

  onSwitchMember(e) {
    const { id, name } = e.currentTarget.dataset;
    store.switchActiveMember(id);
    vibrate("light");
    toast(`当前身份切换为：${name}`);
    this.refresh();
  },

  onOpenAddModal() {
    if (!this.data.canAddMember) {
      toast("寝室最多支持 6 位成员");
      return;
    }
    this.setData({ showAddModal: true, newMemberName: "" });
  },

  onCloseAddModal() {
    this.setData({ showAddModal: false });
  },

  onNewMemberInput(e) {
    this.setData({ newMemberName: e.detail.value });
  },

  onConfirmAddMember() {
    const err = store.addMember(this.data.newMemberName);
    if (err) {
      toast(err);
      return;
    }
    vibrate("light");
    toast("已添加室友");
    this.setData({ showAddModal: false, newMemberName: "" });
    this.refresh();
  },

  onOpenRenameModal() {
    this.setData({ showRenameModal: true, renameInput: this.data.dormName });
  },

  onCloseRenameModal() {
    this.setData({ showRenameModal: false });
  },

  onRenameInput(e) {
    this.setData({ renameInput: e.detail.value });
  },

  onConfirmRename() {
    const err = store.renameDorm(this.data.renameInput);
    if (err) {
      toast(err);
      return;
    }
    toast("寝室名已更新");
    this.setData({ showRenameModal: false });
    this.refresh();
  },

  onToggleTheme() {
    store.toggleDarkMode();
    vibrate("light");
    this.refresh();
  },

  onNav(e) {
    const url = e.currentTarget.dataset.url;
    if (url) wx.navigateTo({ url });
  },

  noop() {},

  onShareAppMessage() {
    return {
      title: `欢迎加入同檐 · ${this.data.dormName}！`,
      path: "/pages/home/index"
    };
  }
});
