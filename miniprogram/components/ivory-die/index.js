const PIP_MAP = {
  1: [0, 0, 0, 0, 1, 0, 0, 0, 0],
  2: [1, 0, 0, 0, 0, 0, 0, 0, 1],
  3: [1, 0, 0, 0, 1, 0, 0, 0, 1],
  4: [1, 0, 1, 0, 0, 0, 1, 0, 1],
  5: [1, 0, 1, 0, 1, 0, 1, 0, 1],
  6: [1, 0, 1, 1, 0, 1, 1, 0, 1]
};

Component({
  options: {
    styleIsolation: "apply-shared"
  },
  properties: {
    value: {
      type: Number,
      value: 1,
      observer(val) {
        const v = Math.max(1, Math.min(6, Math.round(Number(val) || 1)));
        this.setData({
          pips: PIP_MAP[v],
          isRed: v === 1 || v === 4,
          isOne: v === 1
        });
      }
    },
    size: {
      type: Number,
      value: 112
    }
  },
  data: {
    pips: PIP_MAP[1],
    isRed: true,
    isOne: true
  },
  lifetimes: {
    attached() {
      const v = Math.max(1, Math.min(6, Math.round(Number(this.data.value) || 1)));
      this.setData({
        pips: PIP_MAP[v],
        isRed: v === 1 || v === 4,
        isOne: v === 1
      });
    }
  }
});
