App({
  globalData: {
    member: null
  },
  onLaunch: function () {
    var member = wx.getStorageSync('antai_member');
    if (member) {
      this.globalData.member = member;
    }
  }
});
