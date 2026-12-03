const store = require("../../utils/store");
const { SOFT_REMINDER_TEMPLATES } = require("../../utils/constants");
const { toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    start: "23:30",
    end: "07:00",
    editStart: "23:30",
    editEnd: "07:00",
    statusPill: "",
    needConfirm: false,
    templates: SOFT_REMINDER_TEMPLATES
  },

  onShow() {
    this.refresh(true);
  },

  refresh(syncPicker) {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const q = state.quietRule;
    const confirmed = q.confirmedIds || [];
    const allConfirmed = state.members.length > 0 && state.members.every((m) => confirmed.includes(m.id));

    const update = {
      isDark: app.isDark(),
      start: q.start,
      end: q.end,
      statusPill: allConfirmed ? "全员已生效" : `已确认 ${confirmed.length}/${state.members.length}`,
      needConfirm: !confirmed.includes(state.activeMemberId)
    };
    if (syncPicker) {
      update.editStart = q.start;
      update.editEnd = q.end;
    }
    this.setData(update);
  },

  onConfirmRule() {
    store.confirmQuietRule();
    vibrate("light");
    toast("已确认安静时段");
    this.refresh(false);
  },

  onSendReminder(e) {
    const id = e.currentTarget.dataset.id;
    const tpl = SOFT_REMINDER_TEMPLATES.find((t) => t.id === id);
    if (!tpl) return;
    store.sendSoftReminder(tpl);
    vibrate("medium");
    toast(`已匿名广播：${tpl.title}`);
  },

  onStartChange(e) {
    this.setData({ editStart: e.detail.value });
  },

  onEndChange(e) {
    this.setData({ editEnd: e.detail.value });
  },

  onSaveRule() {
    store.saveQuietRule(this.data.editStart, this.data.editEnd);
    vibrate("light");
    toast("新安静时段已提交");
    this.refresh(true);
  }
});
