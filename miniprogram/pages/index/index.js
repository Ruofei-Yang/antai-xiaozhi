var api = require('../../utils/api.js');
var fmt = require('../../utils/format.js');

Page({
  data: {
    keyword: '',
    status: '',
    list: [],
    total: 0,
    totalAll: 0,
    onSaleCount: 0,
    visitCount: 0,
    tabs: [
      { key: '', label: '全部' },
      { key: '公盘', label: '公盘' },
      { key: '待确认', label: '待确认' },
      { key: '私盘', label: '私盘' },
      { key: '已售', label: '已售' }
    ]
  },

  onShow: function () {
    this.load();
  },

  // 数据只有一个来源：后端接口（MySQL）
  load: function () {
    var self = this;
    if (!api.token()) {
      this.setData({ list: [], total: 0, totalAll: 0, onSaleCount: 0, visitCount: 0 });
      return;
    }
    var q = '/api/listings?page=1&size=50';
    if (this.data.status) q += '&status=' + encodeURIComponent(this.data.status);
    if (this.data.keyword) q += '&keyword=' + encodeURIComponent(this.data.keyword);

    api.get(q).then(function (data) {
      self.render(data);
    }).catch(function (err) {
      self.fail(err);
    });

    api.get('/api/listings/stats').then(function (s) {
      self.setData({ totalAll: s.total, onSaleCount: s.publicCount, visitCount: s.visitCount });
    }).catch(function () {});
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
    return {
      id: v.id,
      locText: fmt.locText(v),
      layoutText: fmt.layoutText(v),
      areaText: fmt.areaText(v.area),
      floorText: fmt.floorText(v),
      priceText: fmt.priceText(v),
      statusText: v.status,
      statusClass: fmt.statusClass(v.status),
      visitText: v.visitCount ? '带看 ' + v.visitCount + ' 次' : '未带看',
      source: v.crmNo || '小程序录入'
    };
  },

  fail: function (err) {
    this.setData({ list: [], total: 0 });
    if (err.code === 1001) {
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

  onOpen: function (e) {
    wx.navigateTo({ url: '/pages/listing/detail?id=' + e.currentTarget.dataset.id });
  },

  onAdd: function () {
    wx.navigateTo({ url: '/pages/intake/index' });
  }
});
