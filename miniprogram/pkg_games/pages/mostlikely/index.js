const store = require("../../../utils/store");
const { MOST_LIKELY_PROMPTS } = require("../../../utils/constants");
const { vibrate } = require("../../../utils/sync");

Page({
  data: {
    isDark: false,
    players: [],
    prompt: MOST_LIKELY_PROMPTS[0],
    voterIdx: 0,
    voterName: "",
    done: false,
    results: []
  },

  _votes: {},
  _promptIdx: 0,

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const names = state.members.map((m) => m.name);
    const players = names.length ? names : ["小禾", "阿远", "陈晨"];
    this.setData({
      isDark: app.isDark(),
      players,
      voterName: players[this.data.voterIdx] || players[0]
    });
  },

  onNextPrompt() {
    this._promptIdx = (this._promptIdx + 1) % MOST_LIKELY_PROMPTS.length;
    this._votes = {};
    vibrate("light");
    this.setData({
      prompt: MOST_LIKELY_PROMPTS[this._promptIdx],
      voterIdx: 0,
      voterName: this.data.players[0] || "室友",
      done: false,
      results: []
    });
  },

  onVote(e) {
    const candidate = e.currentTarget.dataset.name;
    this._votes[candidate] = (this._votes[candidate] || 0) + 1;
    vibrate("light");

    const nextIdx = this.data.voterIdx + 1;
    if (nextIdx < this.data.players.length) {
      this.setData({
        voterIdx: nextIdx,
        voterName: this.data.players[nextIdx]
      });
    } else {
      const total = Math.max(
        1,
        Object.keys(this._votes).reduce((acc, k) => acc + this._votes[k], 0)
      );
      const sorted = [...this.data.players].sort((a, b) => (this._votes[b] || 0) - (this._votes[a] || 0));
      const results = sorted.map((name, idx) => {
        const v = this._votes[name] || 0;
        return {
          name,
          displayName: idx === 0 && v > 0 ? `👑 ${name}` : name,
          votes: v,
          pct: Math.round((v / total) * 100),
          isTop: idx === 0 && v > 0
        };
      });
      const top = results[0] ? results[0].name : candidate;
      vibrate("heavy");
      store.recordGame("谁最可能", `「${this.data.prompt}」最高票：${top}`);
      this.setData({ done: true, results });
    }
  },

  onShareAppMessage() {
    return {
      title: `👀 寝室盲投：${this.data.prompt}`,
      path: "/pkg_games/pages/mostlikely/index"
    };
  }
});
