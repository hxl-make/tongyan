const store = require("../../utils/store");
const sync = require("../../utils/sync");

Page({
  data: {
    isDark: false,
    pasteText: "",
    lanAddress: "",
    busy: false,
    newDormName: "",
    newMyName: ""
  },

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
  },

  onCopySnapshot() {
    const code = sync.buildSnapshotCode();
    wx.setClipboardData({
      data: code,
      success() {
        sync.vibrate("medium");
        sync.toast("寝室数据口令已复制，可直接发到微信群");
      }
    });
  },

  onImportFromClipboard() {
    wx.getClipboardData({
      success: (res) => {
        const text = res && res.data ? res.data : "";
        const out = store.importJson(text);
        if (!out.ok) {
          sync.toast(out.error);
          return;
        }
        sync.vibrate("medium");
        sync.toast(`已同步寝室「${out.state.dormName}」数据！`);
      },
      fail() {
        sync.toast("无法读取剪贴板，请手动粘贴到下方输入框");
      }
    });
  },

  onPasteInput(e) {
    this.setData({ pasteText: e.detail.value });
  },

  onImportPasted() {
    const out = store.importJson(this.data.pasteText);
    if (!out.ok) {
      sync.toast(out.error);
      return;
    }
    sync.vibrate("medium");
    sync.toast(`已同步寝室「${out.state.dormName}」数据！`);
    this.setData({ pasteText: "" });
  },

  onLanInput(e) {
    this.setData({ lanAddress: e.detail.value });
  },

  onPullLan() {
    if (this.data.busy) return;
    this.setData({ busy: true });
    sync
      .pullFromLan(this.data.lanAddress)
      .then((st) => {
        sync.vibrate("medium");
        sync.toast(`已从局域网同步「${st.dormName}」`);
      })
      .catch((err) => sync.toast(err.message || "拉取失败"))
      .finally(() => this.setData({ busy: false }));
  },

  onPushLan() {
    if (this.data.busy) return;
    this.setData({ busy: true });
    sync
      .pushToLan(this.data.lanAddress)
      .then(() => {
        sync.vibrate("medium");
        sync.toast("已推送给局域网室友");
      })
      .catch((err) => sync.toast(err.message || "推送失败"))
      .finally(() => this.setData({ busy: false }));
  },

  onNewDormInput(e) {
    this.setData({ newDormName: e.detail.value });
  },

  onNewMyInput(e) {
    this.setData({ newMyName: e.detail.value });
  },

  onCreateBlankDorm() {
    const dName = this.data.newDormName.trim();
    const mName = this.data.newMyName.trim();
    if (!dName || !mName) {
      sync.toast("请填写寝室名和你的昵称");
      return;
    }
    wx.showModal({
      title: "新建空白寝室",
      content: `将覆盖当前本地数据并创建「${dName}」，确定继续吗？`,
      success: (res) => {
        if (res.confirm) {
          store.resetBlankDorm(dName, mName);
          sync.vibrate("medium");
          sync.toast(`已创建寝室「${dName}」`);
          this.setData({ newDormName: "", newMyName: "" });
        }
      }
    });
  },

  onResetSeed() {
    wx.showModal({
      title: "恢复演示寝室",
      content: "将重置为 6栋402（4位室友）演示数据，确定继续吗？",
      success(res) {
        if (res.confirm) {
          store.resetToSeed();
          sync.toast("已恢复演示寝室数据");
        }
      }
    });
  },

  onShareAppMessage() {
    const st = store.getState();
    return {
      title: `同檐 · ${st.dormName} 寝室协作小程序，快来一起用！`,
      path: "/pages/home/index"
    };
  }
});
