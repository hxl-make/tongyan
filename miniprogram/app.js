const store = require('./utils/store');

App({
  globalData: {
    systemTheme: 'light'
  },

  onLaunch() {
    try {
      const info = wx.getAppBaseInfo ? wx.getAppBaseInfo() : wx.getSystemInfoSync();
      this.globalData.systemTheme = info && info.theme === 'dark' ? 'dark' : 'light';
    } catch (e) {
      this.globalData.systemTheme = 'light';
    }
    store.getState();
    this.applyNavTheme();

    if (typeof wx.onThemeChange === 'function') {
      wx.onThemeChange((res) => {
        this.globalData.systemTheme = res && res.theme === 'dark' ? 'dark' : 'light';
        this.applyNavTheme();
      });
    }
  },

  isDark() {
    const st = store.getState();
    if (st.darkMode === true) return true;
    if (st.darkMode === false) return false;
    return this.globalData.systemTheme === 'dark';
  },

  applyNavTheme() {
    const dark = this.isDark();
    try {
      wx.setNavigationBarColor({
        frontColor: dark ? '#ffffff' : '#000000',
        backgroundColor: dark ? '#191F1E' : '#FFFFFF',
        animation: { duration: 150, timingFunc: 'easeIn' }
      });
    } catch (e) {
      // Ignore if called before page is mounted
    }
  }
});
