var api = require('../../utils/api.js');
var nav = require('../../utils/nav.js');

Page({
  data: {
    navTop: 44,
    name: '未登录',
    initial: '安',
    roleText: '经纪人',
    storeLine: '红桥 · 邵公庄店',
    listingCount: 0,
    onSaleCount: 0,
    visitCount: 0
  },

  onLoad: function () {
    this.setData({ navTop: nav.get().top });
  },

  onShow: function () {
    var tab = this.getTabBar && this.getTabBar();
    if (tab) tab.setData({ selected: 3 });

    var member = wx.getStorageSync('antai_member');
    var name = member && member.name ? member.name : '未登录';
    var roleText = member && member.role === 'manager' ? '店长' : '经纪人';
    this.setData({
      name: name,
      initial: name === '未登录' ? '安' : name.slice(0, 1),
      roleText: roleText,
      storeLine: name === '未登录' ? '红桥 · 邵公庄店' : '红桥 · 邵公庄店 · ' + roleText
    });

    var self = this;
    if (!api.token()) {
      this.setData({ listingCount: 0, onSaleCount: 0, visitCount: 0 });
      return;
    }
    api.get('/api/listings/stats').then(function (s) {
      self.setData({
        listingCount: s.total || 0,
        onSaleCount: s.publicCount || 0,
        visitCount: s.visitCount || 0
      });
    }).catch(function () {
      self.setData({ listingCount: 0, onSaleCount: 0, visitCount: 0 });
    });
  },

  onMyListings: function () {
    wx.switchTab({ url: '/pages/index/index' });
  },

  onCustomers: function () {
    wx.switchTab({ url: '/pages/customer/index' });
  },

  onFavorites: function () {
    wx.showToast({ title: '收藏待接入', icon: 'none' });
  },

  onSettings: function () {
    wx.showToast({ title: '设置待接入', icon: 'none' });
  },

  onHelp: function () {
    wx.showToast({ title: '帮助与反馈待接入', icon: 'none' });
  },

  onLogin: function () {
    wx.navigateTo({ url: '/pages/login/index' });
  },

  onProfileAction: function () {
    if (this.data.name === '未登录') {
      this.onLogin();
      return;
    }
    wx.showModal({
      title: this.data.name,
      content: '红桥 · 邵公庄店 · ' + this.data.roleText + '\n安泰小智 · 门店经纪人',
      showCancel: false,
      confirmText: '知道了'
    });
  },

  onLogout: function () {
    var self = this;
    api.clearAuth();
    wx.removeStorageSync('antai_member');
    self.setData({
      name: '未登录',
      initial: '安',
      roleText: '经纪人',
      storeLine: '红桥 · 邵公庄店',
      listingCount: 0,
      onSaleCount: 0,
      visitCount: 0
    });
    wx.showToast({ title: '已退出', icon: 'none' });
  }
});
