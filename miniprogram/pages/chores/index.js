const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    areas: [],
    tasksText: "",
    curDutyName: "待安排",
    isMyDuty: false,
    rotationList: [],
    others: [],
    logs: []
  },

  onShow() {
    this.refresh();
  },

  refresh() {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();

    const areas = state.healthAreas.map((a) => {
      const hp = logic.computeHealthHp(a);
      return {
        id: a.id,
        icon: a.icon,
        name: a.name,
        hp,
        hpClass: hp <= 30 ? "progress-danger" : hp <= 65 ? "progress-warm" : "progress-ok",
        isLow: hp <= 30,
        lastText: a.lastByName ? `${a.lastByName} 清理过` : "待清理记录",
        merit: a.merit
      };
    });

    const rot = state.chores.rotation && state.chores.rotation.length ? state.chores.rotation : state.members.map((m) => m.id);
    const curIdx = rot.length ? ((state.chores.index % rot.length) + rot.length) % rot.length : 0;
    const curDutyId = rot[curIdx] || "";
    const curDutyMember = state.members.find((m) => m.id === curDutyId);

    const rotationList = rot.map((id, idx) => {
      const m = state.members.find((x) => x.id === id);
      const name = m ? m.name : "室友";
      return {
        id,
        label: `${idx + 1}. ${name}${id === state.activeMemberId ? "（我）" : ""}`,
        isCurrent: id === curDutyId
      };
    });

    const others = state.members.filter((m) => m.id !== state.activeMemberId);
    const logs = (state.chores.logs || []).slice(0, 6).map((l) => ({
      id: l.id,
      text: l.helpedName ? `${l.byName} 热心代 ${l.helpedName} 完成值日` : `${l.byName} 完成值日打卡`
    }));

    this.setData({
      isDark: app.isDark(),
      areas,
      tasksText: (state.chores.tasks || []).join("、"),
      curDutyName: curDutyMember ? curDutyMember.name : "待安排",
      isMyDuty: curDutyId === state.activeMemberId,
      rotationList,
      others,
      logs
    });
  },

  onReportLow(e) {
    store.reportHealthLow(e.currentTarget.dataset.id);
    vibrate("light");
    toast("已标记告急");
    this.refresh();
  },

  onCleanArea(e) {
    const earned = store.cleanHealthArea(e.currentTarget.dataset.id);
    vibrate("medium");
    toast(earned > 0 ? `回血 100%！功德 +${earned}` : "已回血 100%");
    this.refresh();
  },

  onCompleteChore() {
    const earned = store.completeChore();
    vibrate("medium");
    toast(`值日打卡成功！功德 +${earned}`);
    this.refresh();
  },

  onSwapWith(e) {
    const { id, name } = e.currentTarget.dataset;
    store.swapChoreWith(id);
    vibrate("light");
    toast(`已与 ${name} 互换值日顺位`);
    this.refresh();
  }
});
