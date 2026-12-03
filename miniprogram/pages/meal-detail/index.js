const store = require("../../utils/store");
const logic = require("../../utils/logic");
const { buildMealBillCopyText, toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    orderId: "",
    order: null,
    members: [],
    selectedMemberId: "",
    dish: "",
    note: "",
    goodsInputs: {},
    discountInput: "",
    deliveryInput: ""
  },

  onLoad(options) {
    this.setData({ orderId: options && options.id ? options.id : "" });
  },

  onShow() {
    this.refresh(true);
  },

  refresh(initSelection) {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const raw = state.mealOrders.find((o) => o.id === this.data.orderId);
    if (!raw) {
      this.setData({ isDark: app.isDark(), order: null });
      return;
    }

    const phaseLabel = raw.phase === "open" ? "接单中" : raw.phase === "buying" ? "已截单核价" : "已分账";
    const items = (raw.items || []).map((it) => ({
      memberId: it.memberId,
      memberName: it.memberName,
      dish: it.dish,
      note: it.note,
      bought: it.bought,
      finalText: it.bought ? logic.formatYuan(it.finalCents) : "缺货",
      breakdownText: `商品 ${logic.formatYuan(it.goodsCents)} − 优惠 ${logic.formatYuan(it.discountCents)} + 配送 ${logic.formatYuan(it.deliveryCents)}`,
      payment: it.payment,
      paymentLabel: it.payment === "self" ? "代买本人" : it.payment === "due" ? "待转账" : it.payment === "sent" ? "待确认" : "已结清",
      isSettled: it.payment === "done" || it.payment === "self"
    }));

    const goodsInputs = Object.assign({}, this.data.goodsInputs);
    items.forEach((it) => {
      if (goodsInputs[it.memberId] === undefined) goodsInputs[it.memberId] = "";
    });

    let selectedMemberId = this.data.selectedMemberId;
    let dish = this.data.dish;
    let note = this.data.note;
    if (initSelection || !selectedMemberId) {
      selectedMemberId = state.activeMemberId;
      const ex = raw.items.find((it) => it.memberId === selectedMemberId);
      dish = ex ? ex.dish : "";
      note = ex ? ex.note : "";
    }

    this.setData({
      isDark: app.isDark(),
      order: {
        id: raw.id,
        title: raw.title,
        ownerName: raw.ownerName,
        deadlineLabel: raw.deadlineLabel,
        phase: raw.phase,
        phaseLabel,
        totalText: logic.formatYuan(raw.totalCents),
        metaText: `${raw.ownerName} 代买 · 共 ${raw.items.length} 份 · ${raw.deadlineLabel}`,
        items
      },
      members: state.members,
      selectedMemberId,
      dish,
      note,
      goodsInputs
    });
  },

  onSelectMember(e) {
    const id = e.currentTarget.dataset.id;
    const raw = store.getState().mealOrders.find((o) => o.id === this.data.orderId);
    const ex = raw && raw.items.find((it) => it.memberId === id);
    this.setData({
      selectedMemberId: id,
      dish: ex ? ex.dish : "",
      note: ex ? ex.note : ""
    });
  },

  onDishInput(e) {
    this.setData({ dish: e.detail.value });
  },

  onNoteInput(e) {
    this.setData({ note: e.detail.value });
  },

  onSaveDish() {
    if (!this.data.dish.trim()) {
      toast("请填写菜品");
      return;
    }
    store.upsertMealDish(this.data.orderId, this.data.selectedMemberId, this.data.dish, this.data.note);
    vibrate("light");
    toast("点单已保存");
    this.setData({ dish: "", note: "" });
    this.refresh(false);
  },

  onCloseOrder() {
    const order = this.data.order;
    if (!order || order.items.length === 0) {
      toast("还没有室友点单");
      return;
    }
    store.closeMealOrder(this.data.orderId);
    vibrate("medium");
    toast("已截单，请录入实付金额");
    this.refresh(false);
  },

  onGoodsInput(e) {
    const memberId = e.currentTarget.dataset.memberId;
    this.setData({ [`goodsInputs.${memberId}`]: e.detail.value });
  },

  onDiscountInput(e) {
    this.setData({ discountInput: e.detail.value });
  },

  onDeliveryInput(e) {
    this.setData({ deliveryInput: e.detail.value });
  },

  onConfirmBill() {
    const order = this.data.order;
    if (!order) return;
    const parsed = {};
    for (let i = 0; i < order.items.length; i++) {
      const it = order.items[i];
      const v = logic.parseYuanToCents(this.data.goodsInputs[it.memberId] || "0");
      if (v == null) {
        toast(`${it.memberName} 金额格式有误`);
        return;
      }
      parsed[it.memberId] = v;
    }
    const disc = logic.parseYuanToCents(this.data.discountInput);
    const deliv = logic.parseYuanToCents(this.data.deliveryInput);
    if (disc == null) {
      toast("优惠金额格式有误");
      return;
    }
    if (deliv == null) {
      toast("配送费格式有误");
      return;
    }
    store.billMealOrder(this.data.orderId, parsed, disc, deliv);
    vibrate("medium");
    toast("分账完成！代买人 +5 功德分");
    this.refresh(false);
  },

  onUpdatePayment(e) {
    const { memberId, next } = e.currentTarget.dataset;
    store.updateMealPayment(this.data.orderId, memberId, next);
    vibrate("light");
    toast(next === "sent" ? "已标为已转账" : "已确认到账");
    this.refresh(false);
  },

  onCopyBill() {
    const raw = store.getState().mealOrders.find((o) => o.id === this.data.orderId);
    if (!raw) return;
    wx.setClipboardData({
      data: buildMealBillCopyText(raw),
      success() {
        toast("带饭清单已复制，可发到寝室群");
      }
    });
  },

  onShareAppMessage() {
    const o = this.data.order;
    return {
      title: o ? `「同檐带饭」${o.title} · ${o.ownerName}代买，快来查看！` : "同檐顺路带饭",
      path: `/pages/meal-detail/index?id=${this.data.orderId}`
    };
  }
});
