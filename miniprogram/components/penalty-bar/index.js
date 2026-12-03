const { PENALTY_MODES } = require("../../utils/constants");

Component({
  options: {
    styleIsolation: "apply-shared"
  },
  properties: {
    modeId: {
      type: String,
      value: "TIPSY",
      observer(id) {
        const found = PENALTY_MODES.find((m) => m.id === id) || PENALTY_MODES[0];
        this.setData({ current: found });
      }
    }
  },
  data: {
    modes: PENALTY_MODES,
    current: PENALTY_MODES[0]
  },
  methods: {
    onSelect(e) {
      const id = e.currentTarget.dataset.id;
      const found = PENALTY_MODES.find((m) => m.id === id) || PENALTY_MODES[0];
      this.setData({ current: found });
      this.triggerEvent("change", { mode: found });
    }
  }
});
