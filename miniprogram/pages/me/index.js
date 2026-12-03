var api = require('../../utils/api.js');

Page({
  data: {
    name: '未登录',
    initial: '安',
    slogan: '门店房源，一条不落',
    listingCount: 0,
    visitCount: 0,
    todoCount: 0,
    cells: [],
    weekLabels: ['一', '二', '三', '四', '五', '六', '日']
  },

  onShow: function () {
    var member = wx.getStorageSync('antai_member');
    var cells = [];
    for (var w = 0; w < 8; w++) {
      for (var d = 0; d < 7; d++) {
        cells.push({ k: w + '-' + d, level: 0 });
      }
    }
    this.setData({
      name: member ? member.name : '未登录',
      initial: member && member.name ? member.name.slice(0, 1) : '安',
      slogan: member && member.slogan ? member.slogan : '门店房源，一条不落',
      cells: cells
    });

    var self = this;
    if (!api.token()) {
      this.setData({ listingCount: 0, visitCount: 0 });
      return;
    }
    api.get('/api/listings/stats').then(function (s) {
      self.setData({ listingCount: s.total, visitCount: s.visitCount });
    }).catch(function () {
      self.setData({ listingCount: 0, visitCount: 0 });
    });
  },

  onLogin: function () {
    wx.navigateTo({ url: '/pages/login/index' });
  },

  onMembers: function () {
    wx.showToast({ title: '成员管理在 P1 开放', icon: 'none' });
  },

  onLogout: function () {
    var self = this;
    api.clearAuth();
    wx.removeStorageSync('antai_member');
    self.setData({ name: '未登录', initial: '安', listingCount: 0, visitCount: 0 });
    wx.showToast({ title: '已退出', icon: 'none' });
  }
});
