const store = require("../../utils/store");
const { MEAL_PRESETS } = require("../../utils/constants");
const { toast, vibrate } = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    presets: MEAL_PRESETS,
    title: "",
    deadline: "20 分钟后"
  },

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
  },

  onPresetTap(e) {
    this.setData({ title: e.currentTarget.dataset.title });
  },

  onTitleInput(e) {
    this.setData({ title: e.detail.value });
  },

  onDeadlineInput(e) {
    this.setData({ deadline: e.detail.value });
  },

  onCreate() {
    const title = this.data.title.trim();
    if (!title) {
      toast("请填写带饭地点或标题");
      return;
    }
    const created = store.createMealOrder(title, this.data.deadline);
    vibrate("medium");
    toast("带饭卡已创建");
    wx.redirectTo({ url: `/pages/meal-detail/index?id=${created.id}` });
  }
});
