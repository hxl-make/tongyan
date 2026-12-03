const store = require("../../../utils/store");
const { PokerEngine } = require("../../../utils/logic");
const { PENALTY_MODES } = require("../../../utils/constants");
const { toast, vibrate } = require("../../../utils/sync");

function buildChambers(bullets) {
  const arr = [];
  for (let i = 0; i < 6; i++) arr.push(i < bullets);
  return PokerEngine.shuffleArray(arr);
}

function buildMines(count) {
  const nums = Array.from({ length: 16 }, (_, i) => i);
  return PokerEngine.shuffleArray(nums).slice(0, count);
}

Page({
  data: {
    isDark: false,
    penalty: PENALTY_MODES[0],
    tab: 0, // 0 轮盘, 1 16宫格

    bullets: 1,
    shotIndex: 0,
    banged: false,
    chambersView: [],
    rouletteStatus: "",

    mineCount: 2,
    mineHit: false,
    tiles: []
  },

  _chambers: [],
  _mines: [],
  _revealed: [],

  onLoad() {
    this.resetRoulette(1, true);
    this.resetMines(2);
  },

  onShow() {
    const app = getApp();
    app.applyNavTheme();
    this.setData({ isDark: app.isDark() });
  },

  onPenaltyChange(e) {
    this.setData({ penalty: e.detail.mode });
    this.syncRoulette();
  },

  onSwitchTab(e) {
    this.setData({ tab: Number(e.currentTarget.dataset.tab) });
  },

  // ===== Roulette =====

  resetRoulette(bullets, silent) {
    this._chambers = buildChambers(bullets);
    this.setData({ bullets, shotIndex: 0, banged: false }, () => {
      this.syncRoulette();
      if (!silent) toast("已重新装弹旋转弹巢");
    });
  },

  syncRoulette() {
    const { bullets, shotIndex, banged, penalty } = this.data;
    const chambersView = Array.from({ length: 6 }, (_, i) => {
      const fired = i < shotIndex;
      const isBoom = banged && i === shotIndex - 1;
      return {
        idx: i,
        cls: isBoom ? "ch-boom" : fired ? "ch-safe" : "ch-idle",
        text: isBoom ? "💥" : fired ? "✓" : String(i + 1)
      };
    });
    let rouletteStatus = `转轮已就绪，轮流扣动扳机（当前概率 ${bullets}/6）`;
    if (banged) rouletteStatus = `💥 砰！第 ${shotIndex} 枪中弹！请接受惩罚：${penalty.full}`;
    else if (shotIndex > 0) rouletteStatus = `😮‍💨 咔哒！空弹安全，剩 ${6 - shotIndex} 槽，交下一位！`;
    this.setData({ chambersView, rouletteStatus });
  },

  onSetBullets(e) {
    this.resetRoulette(Number(e.currentTarget.dataset.n), true);
  },

  onPullTrigger() {
    if (this.data.banged || this.data.shotIndex >= 6) return;
    const hit = this._chambers[this.data.shotIndex];
    const nextIdx = this.data.shotIndex + 1;
    if (hit) {
      vibrate("heavy");
      store.recordGame("俄罗斯轮盘", `第 ${nextIdx} 枪命中弹槽！`);
      this.setData({ shotIndex: nextIdx, banged: true }, () => this.syncRoulette());
    } else {
      vibrate("light");
      this.setData({ shotIndex: nextIdx }, () => this.syncRoulette());
    }
  },

  onReload() {
    this.resetRoulette(this.data.bullets, false);
  },

  // ===== 16-Tile Minefield =====

  resetMines(count) {
    this._mines = buildMines(count);
    this._revealed = [];
    this.setData({ mineCount: count, mineHit: false }, () => this.syncTiles());
  },

  syncTiles() {
    const tiles = Array.from({ length: 16 }, (_, idx) => {
      const open = this._revealed.includes(idx);
      const isMine = this._mines.includes(idx);
      return {
        idx,
        open,
        cls: open && isMine ? "tile-boom" : open ? "tile-safe" : "tile-closed",
        text: open && isMine ? "💣" : open ? "🍀" : String(idx + 1)
      };
    });
    this.setData({ tiles });
  },

  onSetMines(e) {
    this.resetMines(Number(e.currentTarget.dataset.n));
  },

  onTapTile(e) {
    const idx = Number(e.currentTarget.dataset.idx);
    if (this.data.mineHit || this._revealed.includes(idx)) return;
    this._revealed.push(idx);
    const isMine = this._mines.includes(idx);
    if (isMine) {
      vibrate("heavy");
      store.recordGame("16宫格踩雷", `翻到暗雷，受罚：${this.data.penalty.half}`);
      this.setData({ mineHit: true }, () => this.syncTiles());
    } else {
      vibrate("light");
      this.syncTiles();
    }
  },

  onResetMines() {
    this.resetMines(this.data.mineCount);
  }
});
