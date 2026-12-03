const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    voteCount: 0,
    acHeadline: "等待室友表态",
    acSub: "各自提交最低与最高舒适温度",
    acTempText: "--",
    minTemp: 24,
    maxTemp: 27,
    itemName: "",
    itemNote: "",
    sharedItems: [],
    noticeText: "",
    notices: []
  },

  onShow() {
    this.refresh();
  },

  refresh() {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const consensus = logic.computeAcConsensus(state.acVotes);

    const sharedItems = (state.sharedItems || []).map((it) => ({
      id: it.id,
      name: it.name,
      note: it.note,
      borrowed: !!it.borrowerId,
      statusText: it.borrowerId
        ? `借用中：${it.borrowerName}`
        : `${it.ownerName} 提供${it.note ? " · " + it.note : ""} · 空闲可借`
    }));

    this.setData({
      isDark: app.isDark(),
      voteCount: state.acVotes.length,
      acHeadline: consensus.suggested != null ? (consensus.overlap ? "舒适区完美重叠" : "中位数折中建议") : "等待室友表态",
      acSub: state.acVotes.length ? state.acVotes.map((v) => v.memberName).join("、") : "各自提交最低与最高舒适温度",
      acTempText: consensus.suggested != null ? `${consensus.suggested}℃` : "--",
      sharedItems,
      notices: state.notices || []
    });
  },

  onMinDec() {
    if (this.data.minTemp > 16) this.setData({ minTemp: this.data.minTemp - 1 });
  },

  onMinInc() {
    if (this.data.minTemp < this.data.maxTemp) this.setData({ minTemp: this.data.minTemp + 1 });
  },

  onMaxDec() {
    if (this.data.maxTemp > this.data.minTemp) this.setData({ maxTemp: this.data.maxTemp - 1 });
  },

  onMaxInc() {
    if (this.data.maxTemp < 30) this.setData({ maxTemp: this.data.maxTemp + 1 });
  },

  onVoteAc() {
    store.voteAc(this.data.minTemp, this.data.maxTemp);
    vibrate("light");
    toast("已提交我的温度偏好");
    this.refresh();
  },

  onClearAc() {
    store.clearAcVotes();
    toast("已清空投票");
    this.refresh();
  },

  onItemNameInput(e) {
    this.setData({ itemName: e.detail.value });
  },

  onItemNoteInput(e) {
    this.setData({ itemNote: e.detail.value });
  },

  onAddItem() {
    if (!this.data.itemName.trim()) {
      toast("请填写物品名");
      return;
    }
    store.addSharedItem(this.data.itemName, this.data.itemNote);
    vibrate("light");
    toast("已登记共享");
    this.setData({ itemName: "", itemNote: "" });
    this.refresh();
  },

  onToggleBorrow(e) {
    const { id, borrowed } = e.currentTarget.dataset;
    store.toggleBorrowItem(id);
    vibrate("light");
    toast(borrowed ? "已登记归还" : "已登记借用");
    this.refresh();
  },

  onRemoveItem(e) {
    store.removeSharedItem(e.currentTarget.dataset.id);
    toast("已移除物品");
    this.refresh();
  },

  onNoticeInput(e) {
    this.setData({ noticeText: e.detail.value });
  },

  onAddNotice() {
    if (!this.data.noticeText.trim()) {
      toast("请填写公告内容");
      return;
    }
    store.addNotice(this.data.noticeText);
    vibrate("light");
    toast("公告已发布");
    this.setData({ noticeText: "" });
    this.refresh();
  },

  onRemoveNotice(e) {
    store.removeNotice(e.currentTarget.dataset.id);
    toast("公告已撤下");
    this.refresh();
  }
});
