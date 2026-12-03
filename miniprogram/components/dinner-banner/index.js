Component({
  options: {
    styleIsolation: "apply-shared"
  },
  methods: {
    onGoLedger() {
      wx.switchTab({ url: "/pages/ledger/index" });
    }
  }
});
