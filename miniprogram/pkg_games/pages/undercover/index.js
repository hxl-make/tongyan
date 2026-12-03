const store = require("../../../utils/store");
const { UNDERCOVER_PAIRS } = require("../../../utils/constants");
const { toast, vibrate } = require("../../../utils/sync");

Page({
  data: {
    isDark: false,
    phase: "setup", // setup | reveal | vote | over
    players: [],
    playersText: "",
    customCiv: "",
    customSpy: "",

    civWord: "",
    spyWord: "",
    spyName: "",
    revealIdx: 0,
    revealName: "",
    revealWord: "",
    showingWord: false,
    isLastReveal: false,

    voteRows: [],
    winnerBanner: ""
  },

  _spyIdx: 0,
  _eliminated: [],

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    const state = store.getState();
    const names = state.members.map((m) => m.name);
    const players = names.length >= 3 ? names : ["小禾", "阿远", "陈晨", "小满"];
    this.setData({
      isDark: app.isDark(),
      players,
      playersText: players.join("、")
    });
  },

  onCustomCiv(e) {
    this.setData({ customCiv: e.detail.value });
  },

  onCustomSpy(e) {
    this.setData({ customSpy: e.detail.value });
  },

  onStartRound() {
    const { players, customCiv, customSpy } = this.data;
    const pair =
      customCiv.trim() && customSpy.trim()
        ? [customCiv.trim(), customSpy.trim()]
        : UNDERCOVER_PAIRS[Math.floor(Math.random() * UNDERCOVER_PAIRS.length)];
    this._spyIdx = Math.floor(Math.random() * players.length);
    this._eliminated = [];

    vibrate("medium");
    this.setData({
      phase: "reveal",
      civWord: pair[0],
      spyWord: pair[1],
      spyName: players[this._spyIdx],
      revealIdx: 0,
      revealName: players[0],
      revealWord: this._spyIdx === 0 ? pair[1] : pair[0],
      showingWord: false,
      isLastReveal: players.length <= 1,
      winnerBanner: ""
    });
  },

  onShowWord() {
    vibrate("light");
    this.setData({ showingWord: true });
  },

  onHideAndNext() {
    const { revealIdx, players, civWord, spyWord } = this.data;
    const nextIdx = revealIdx + 1;
    if (nextIdx < players.length) {
      this.setData({
        revealIdx: nextIdx,
        revealName: players[nextIdx],
        revealWord: nextIdx === this._spyIdx ? spyWord : civWord,
        showingWord: false,
        isLastReveal: nextIdx + 1 >= players.length
      });
    } else {
      this.syncVoteRows("vote", "");
    }
  },

  syncVoteRows(phase, winnerBanner) {
    const { players } = this.data;
    const voteRows = players.map((name, idx) => {
      const out = this._eliminated.includes(idx);
      const roleTag = out ? (idx === this._spyIdx ? "（已出局·卧底）" : "（已出局·平民）") : "";
      return {
        idx,
        name,
        displayName: name + roleTag,
        out,
        canVote: phase === "vote" && !out
      };
    });
    this.setData({ phase, voteRows, winnerBanner });
  },

  onVoteOut(e) {
    const idx = Number(e.currentTarget.dataset.idx);
    if (this._eliminated.includes(idx)) return;
    this._eliminated.push(idx);
    const { players } = this.data;
    const aliveCount = players.length - this._eliminated.length;

    if (idx === this._spyIdx) {
      const banner = `🎉 平民胜利！成功揪出卧底 ${players[this._spyIdx]}`;
      vibrate("heavy");
      store.recordGame("谁是卧底", banner);
      this.syncVoteRows("over", banner);
    } else if (aliveCount <= 2) {
      const banner = `🕵️ 卧底胜利！${players[this._spyIdx]} 笑到最后`;
      vibrate("heavy");
      store.recordGame("谁是卧底", banner);
      this.syncVoteRows("over", banner);
    } else {
      vibrate("light");
      toast(`${players[idx]} 是平民，游戏继续！`);
      this.syncVoteRows("vote", "");
    }
  },

  onRestart() {
    this.setData({ phase: "setup" });
  },

  onShareAppMessage() {
    return {
      title: "🕵️ 同檐谁是卧底：28 组大学校园热梗词库，寝室卧谈必玩！",
      path: "/pkg_games/pages/undercover/index"
    };
  }
});
