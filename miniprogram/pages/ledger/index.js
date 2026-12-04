const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { EXPENSE_CATEGORIES } = require("../../utils/constants");
const { buildSettlementCopyText, toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    meId: "",
    incomingText: "¥0.00",
    outgoingText: "¥0.00",
    transfers: [],
    expandAa: false,
    categories: EXPENSE_CATEGORIES,
    category: EXPENSE_CATEGORIES[0],
    title: "",
    amountText: "",
    note: "",
    payerId: "",
    members: [],
    expenses: [],
    mealOrders: []
  },

  onShow() {
    if (!store.isOnboarded()) {
      wx.switchTab({ url: "/pages/home/index" });
      return;
    }
    this.refresh(true);
  },

  refresh(resetFormMembers) {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const meId = state.activeMemberId;
    const totals = logic.myLedgerTotals(meId, state.mealOrders, state.expenses);
    const transfers = logic.simplifyDebts(state.members, state.mealOrders, state.expenses);

    const prevMap = {};
    (this.data.members || []).forEach((m) => {
      prevMap[m.id] = m.selected;
    });

    const members = state.members.map((m) => ({
      id: m.id,
      name: m.name,
      payerLabel: m.id === meId ? `${m.name}(我)` : m.name,
      selected: resetFormMembers || prevMap[m.id] === undefined ? true : prevMap[m.id]
    }));

    const payerId = state.members.some((m) => m.id === this.data.payerId) ? this.data.payerId : meId;

    const expenses = state.expenses.map((exp) => {
      const activeShares = (exp.shares || [])
        .filter((s) => s.status !== "self" && s.cents > 0)
        .map((s) => ({
          memberId: s.memberId,
          memberName: s.memberName,
          amountText: logic.formatYuan(s.cents),
          status: s.status,
          statusLabel: s.status === "due" ? "待转账" : s.status === "sent" ? "待确认" : "已结清",
          canMarkSent: s.status === "due" && s.memberId === meId,
          canConfirmDone: s.status === "sent" && exp.payerId === meId
        }));
      const canDelete = !(exp.shares || []).some((s) => s.status === "done");
      return {
        id: exp.id,
        category: exp.category,
        title: exp.title,
        totalText: logic.formatYuan(exp.totalCents),
        metaText: `${exp.payerName} 垫付 · ${exp.shares.length} 人分摊${exp.note ? " · " + exp.note : ""}`,
        activeShares,
        canDelete
      };
    });

    const mealOrders = state.mealOrders.map((o) => ({
      id: o.id,
      title: o.title,
      phase: o.phase,
      metaText: `${o.ownerName} 代买 · ${o.items.length} 份 · ${o.deadlineLabel}`,
      phaseLabel: o.phase === "open" ? "接单中" : o.phase === "buying" ? "已截单" : `已分账 ${logic.formatYuan(o.totalCents)}`
    }));

    this.setData({
      isDark: app.isDark(),
      meId,
      incomingText: logic.formatYuan(totals.incoming),
      outgoingText: logic.formatYuan(totals.outgoing),
      transfers,
      payerId,
      members,
      expenses,
      mealOrders
    });
  },

  onToggleAa() {
    this.setData({ expandAa: !this.data.expandAa });
  },

  onTitleInput(e) {
    this.setData({ title: e.detail.value });
  },

  onAmountInput(e) {
    this.setData({ amountText: e.detail.value });
  },

  onNoteInput(e) {
    this.setData({ note: e.detail.value });
  },

  onSelectCategory(e) {
    this.setData({ category: e.currentTarget.dataset.cat });
  },

  onSelectPayer(e) {
    this.setData({ payerId: e.currentTarget.dataset.id });
  },

  onToggleParticipant(e) {
    const id = e.currentTarget.dataset.id;
    const members = this.data.members.map((m) => (m.id === id ? Object.assign({}, m, { selected: !m.selected }) : m));
    this.setData({ members });
  },

  onSaveExpense() {
    const title = this.data.title.trim();
    const cents = logic.parseYuanToCents(this.data.amountText);
    const participantIds = this.data.members.filter((m) => m.selected).map((m) => m.id);
    if (!title) {
      toast("请填写支出名称");
      return;
    }
    if (cents == null || cents <= 0) {
      toast("请输入大于 0 的有效金额");
      return;
    }
    if (!participantIds.length) {
      toast("至少勾选一位分摊室友");
      return;
    }
    store.addExpense(title, this.data.category, cents, this.data.payerId, participantIds, this.data.note);
    vibrate("light");
    toast("AA 账单已保存");
    this.setData({ title: "", amountText: "", note: "", expandAa: false });
    this.refresh(true);
  },

  onMarkExpenseSent(e) {
    const { expId, memberId } = e.currentTarget.dataset;
    store.updateExpenseShare(expId, memberId, "sent");
    vibrate("light");
    toast("已标记转账");
    this.refresh(false);
  },

  onConfirmExpenseDone(e) {
    const { expId, memberId } = e.currentTarget.dataset;
    store.updateExpenseShare(expId, memberId, "done");
    vibrate("light");
    toast("已确认到账");
    this.refresh(false);
  },

  onDeleteExpense(e) {
    const expId = e.currentTarget.dataset.expId;
    wx.showModal({
      title: "撤销账单",
      content: "确定要撤销这笔 AA 记录吗？",
      confirmColor: "#BA1A1A",
      success: (res) => {
        if (res.confirm) {
          store.deleteExpense(expId);
          toast("已撤销账单");
          this.refresh(false);
        }
      }
    });
  },

  onCopySettlement() {
    const text = buildSettlementCopyText(store.getState());
    wx.setClipboardData({
      data: text,
      success() {
        toast("清账方案已复制，可发到寝室群");
      }
    });
  },

  onNewMeal() {
    wx.navigateTo({ url: "/pages/meal-new/index" });
  },

  onOpenMeal(e) {
    const id = e.currentTarget.dataset.id;
    wx.navigateTo({ url: `/pages/meal-detail/index?id=${id}` });
  },

  onShareAppMessage() {
    return {
      title: "同檐寝室账本 · 自动抵消互欠，最少笔数清账",
      path: "/pages/ledger/index"
    };
  }
});
