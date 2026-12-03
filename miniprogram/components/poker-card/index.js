Component({
  options: {
    styleIsolation: "apply-shared"
  },
  properties: {
    card: {
      type: Object,
      value: null
    },
    faceUp: {
      type: Boolean,
      value: false
    },
    compact: {
      type: Boolean,
      value: false
    }
  }
});
