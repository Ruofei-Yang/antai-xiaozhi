var api = require('../../utils/api.js');
var fmt = require('../../utils/format.js');
var nav = require('../../utils/nav.js');

Page({
  data: {
    navTop: 44,
    keyword: '',
    status: '',
    list: [],
    total: 0,
    totalAll: 0,
    onSaleCount: 0,
    pendingCount: 0,
    poolCount: 0,
    visitCount: 0,
    alertText: '',
    needLogin: false,
    tabs: [
      { key: '', label: '全部', count: 0 },
      { key: '公盘', label: '在售', count: 0 },
      { key: '待确认', label: '待确认', count: 0 },
      { key: '淘宝池', label: '淘宝池', count: 0 }
    ]
  },

  onLoad: function () {
    this.setData({ navTop: nav.get().top });
  },

  onShow: function () {
    var tab = this.getTabBar && this.getTabBar();
    if (tab) tab.setData({ selected: 0 });
    this.load();
  },

  // 数据只有一个来源：后端接口（MySQL）
  load: function () {
    var self = this;
    if (!api.token()) {
      this.setData({ needLogin: true, list: [], total: 0, totalAll: 0, onSaleCount: 0, visitCount: 0, pendingCount: 0, poolCount: 0, alertText: '' }, function () {
        self.syncTabs();
      });
      return;
    }
    this.setData({ needLogin: false });
    var q = '/api/listings?page=1&size=50';
    if (this.data.status) q += '&status=' + encodeURIComponent(this.data.status);
    if (this.data.keyword) q += '&keyword=' + encodeURIComponent(this.data.keyword);

    api.get(q).then(function (data) {
      self.render(data);
    }).catch(function (err) {
      self.fail(err);
    });

    api.get('/api/listings/stats').then(function (s) {
      self.setData({ totalAll: s.total, onSaleCount: s.publicCount, visitCount: s.visitCount }, function () {
        self.syncTabs();
      });
    }).catch(function () {});

    this.loadCount('待确认', 'pendingCount');
    this.loadCount('淘宝池', 'poolCount');
  },

  // stats 接口没有待确认/淘宝池数，单独取 total，不改后端
  loadCount: function (status, field) {
    var self = this;
    var patch = {};
    api.get('/api/listings?page=1&size=1&status=' + encodeURIComponent(status)).then(function (d) {
      patch[field] = d.total || 0;
      if (field === 'pendingCount') {
        if (d.total && d.list && d.list[0]) {
          patch.alertText = fmt.locText(d.list[0]) + ' 待核对';
        } else {
          patch.alertText = '';
        }
      }
      self.setData(patch, function () {
        self.syncTabs();
      });
    }).catch(function () {});
  },

  syncTabs: function () {
    var d = this.data;
    var counts = { '': d.totalAll, '公盘': d.onSaleCount, '待确认': d.pendingCount, '淘宝池': d.poolCount };
    var tabs = [];
    for (var i = 0; i < d.tabs.length; i++) {
      tabs.push({ key: d.tabs[i].key, label: d.tabs[i].label, count: counts[d.tabs[i].key] || 0 });
    }
    this.setData({ tabs: tabs });
  },

  render: function (data) {
    var rows = data.list || [];
    var out = [];
    for (var i = 0; i < rows.length; i++) {
      out.push(this.decorate(rows[i]));
    }
    this.setData({ list: out, total: data.total || 0 });
  },

  decorate: function (v) {
    var priceMain = '—';
    var priceUnit = '';
    if (v.rentPrice !== undefined && v.rentPrice !== null && v.rentPrice !== '' && !v.salePrice) {
      priceMain = v.rentPrice;
      priceUnit = '元/月';
    } else if (v.salePrice !== undefined && v.salePrice !== null && v.salePrice !== '') {
      priceMain = v.salePrice;
      priceUnit = '万';
    }
    return {
      id: v.id,
      locText: fmt.locText(v),
      layoutText: fmt.layoutText(v),
      areaText: fmt.areaText(v.area),
      priceMain: priceMain,
      priceUnit: priceUnit,
      visitCount: v.visitCount || 0,
      pending: v.status === '待确认',
      pool: v.status === '淘宝池'
    };
  },

  fail: function (err) {
    this.setData({ list: [], total: 0 });
    if (err.code === 1001) {
      this.setData({ needLogin: true });
      wx.showModal({
        title: '需要登录',
        content: '房源数据都在门店服务器上，先登录再看。',
        confirmText: '去登录',
        success: function (res) {
          if (res.confirm) wx.navigateTo({ url: '/pages/login/index' });
        }
      });
      return;
    }
    wx.showToast({ title: err.msg || '加载失败', icon: 'none' });
  },

  onLogin: function () {
    wx.navigateTo({ url: '/pages/login/index' });
  },

  onSearch: function (e) {
    var self = this;
    this.setData({ keyword: e.detail.value });
    clearTimeout(this._timer);
    this._timer = setTimeout(function () {
      self.load();
    }, 300);
  },

  onTab: function (e) {
    this.setData({ status: e.currentTarget.dataset.key }, this.load.bind(this));
  },

  onPending: function () {
    this.setData({ status: '待确认' }, this.load.bind(this));
  },

  onOpen: function (e) {
    wx.navigateTo({ url: '/pages/listing/detail?id=' + e.currentTarget.dataset.id });
  },

  onAdd: function () {
    wx.navigateTo({ url: '/pages/intake/index' });
  },

  onAsk: function () {
    wx.navigateTo({ url: '/pages/chat/chat' });
  },

  onVoice: function () {
    wx.showToast({ title: '语音入口待接入', icon: 'none' });
  }
});
