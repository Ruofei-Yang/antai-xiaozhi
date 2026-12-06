var api = require('../../utils/api.js');
var nav = require('../../utils/nav.js');

var MAX = 12;
var STYLES = [
  { key: 'moments', label: '朋友圈' },
  { key: 'group', label: '微信群' },
  { key: 'pro', label: '专业介绍' },
  { key: 'price', label: '突出价格' }
];

Page({
  data: {
    navTop: 44,
    mode: 'copy',
    listings: [],
    checkedCount: 0,
    styles: STYLES,
    style: 'moments',
    copyIndex: 0,
    copyNames: [],
    copyText: '',
    copyLoading: false,
    posterPath: '',
    posterLoading: false
  },

  onLoad: function () {
    this.setData({ navTop: nav.get().top });
  },

  onShow: function () {
    var tab = this.getTabBar && this.getTabBar();
    if (tab) tab.setData({ selected: 1 });
    this.loadListings(true);
  },

  loadListings: function (keep) {
    var self = this;
    if (!api.token()) {
      wx.showModal({
        title: '需要登录',
        content: '房源数据在服务器上，请先登录',
        showCancel: false,
        success: function () { wx.navigateTo({ url: '/pages/login/index' }); }
      });
      return;
    }
    api.get('/api/listings?page=1&size=50').then(function (data) {
      var rows = data.list || [];
      var prev = self.data.listings || [];
      var prevTarget = prev[self.data.copyIndex];
      var prevChecked = prev.filter(function (x) { return x.checked; }).map(function (x) { return x.id; });
      var list = rows.map(function (v) {
        var price = priceOf(v);
        return {
          id: v.id,
          name: pickName(v),
          meta: buildMeta(v),
          price: price.value,
          priceUnit: price.unit,
          checked: prevChecked.indexOf(v.id) >= 0
        };
      });
      var targetIndex = 0;
      if (keep && prevTarget) {
        for (var i = 0; i < list.length; i++) {
          if (list[i].id === prevTarget.id) { targetIndex = i; break; }
        }
      }
      var keepCopy = keep && prevTarget && list[targetIndex] && list[targetIndex].id === prevTarget.id;
      self.setData({
        listings: list,
        copyNames: list.map(function (x) { return x.name; }),
        copyIndex: targetIndex,
        checkedCount: list.filter(function (x) { return x.checked; }).length,
        copyText: keepCopy ? self.data.copyText : ''
      });
    }).catch(function (err) {
      wx.showToast({ title: err.msg || '加载失败', icon: 'none' });
    });
  },

  onMode: function (e) {
    var mode = e.currentTarget.dataset.mode;
    if (mode !== 'copy' && mode !== 'poster') return;
    this.setData({ mode: mode });
  },

  // ---------- 海报选择 ----------

  onToggle: function (e) {
    var i = e.currentTarget.dataset.index;
    var item = this.data.listings[i];
    if (!item) return;
    var next = !item.checked;
    if (next && this.data.checkedCount >= MAX) {
      wx.showToast({ title: '最多选 ' + MAX + ' 条', icon: 'none' });
      return;
    }
    var d = {};
    d['listings[' + i + '].checked'] = next;
    this.setData(d);
    this.setData({ checkedCount: this.data.checkedCount + (next ? 1 : -1) });
  },

  onSelectAll: function () {
    var list = this.data.listings;
    if (!list.length) return;
    var all = this.data.checkedCount === list.length;
    var next = [];
    var count = 0;
    for (var i = 0; i < list.length; i++) {
      var checked = !all;
      if (checked && count >= MAX) checked = false;
      if (checked) count++;
      next.push({
        id: list[i].id,
        name: list[i].name,
        meta: list[i].meta,
        price: list[i].price,
        priceUnit: list[i].priceUnit,
        checked: checked
      });
    }
    if (!all && list.length > MAX) {
      wx.showToast({ title: '最多选 ' + MAX + ' 条', icon: 'none' });
    }
    this.setData({ listings: next, checkedCount: count });
  },

  checkedIds: function () {
    var out = [];
    for (var i = 0; i < this.data.listings.length; i++) {
      if (this.data.listings[i].checked) out.push(this.data.listings[i].id);
    }
    return out;
  },

  // ---------- 文案 ----------

  onStyle: function (e) {
    this.setData({ style: e.currentTarget.dataset.key, copyText: '' });
  },

  onPickCopy: function (e) {
    this.setData({ copyIndex: Number(e.detail.value), copyText: '' });
  },

  onMakeCopy: function () {
    var self = this;
    var list = this.data.listings;
    if (!list.length) {
      wx.showToast({ title: '先选房源', icon: 'none' });
      return;
    }
    if (this.data.copyLoading) return;
    var target = list[this.data.copyIndex];
    if (!target) return;
    this.setData({ copyLoading: true });
    api.post('/api/copywriting', { listingIds: [target.id], styles: [this.data.style] })
      .then(function (data) {
        var byListing = data[target.id] || data[String(target.id)] || {};
        var c = byListing[self.data.style];
        self.setData({
          copyLoading: false,
          copyText: c ? ((c.body || '') + lineBreak() + lineBreak() + (c.points || []).join(lineBreak())) : ''
        });
        if (!c) wx.showToast({ title: '没有生成内容', icon: 'none' });
      })
      .catch(function (err) {
        self.setData({ copyLoading: false });
        wx.showToast({ title: err.msg || '生成失败', icon: 'none' });
      });
  },

  onEditCopy: function (e) {
    this.setData({ copyText: e.detail.value });
  },

  onCopyText: function () {
    if (!this.data.copyText) {
      wx.showToast({ title: '先点生成', icon: 'none' });
      return;
    }
    wx.setClipboardData({
      data: this.data.copyText,
      success: function () { wx.showToast({ title: '已复制', icon: 'success' }); }
    });
  },

  // ---------- 海报 ----------

  onMakePoster: function () {
    var ids = this.checkedIds();
    if (!ids.length) {
      wx.showToast({ title: '先勾选房源', icon: 'none' });
      return;
    }
    if (this.data.posterLoading) return;
    var self = this;
    this.setData({ posterLoading: true });
    wx.showLoading({ title: '生成中', mask: true });

    api.post('/api/posters/render', { listingIds: ids }).then(function (data) {
      var path = wx.env.USER_DATA_PATH + '/poster_' + Date.now() + '.png';
      wx.getFileSystemManager().writeFile({
        filePath: path,
        data: data.imageBase64,
        encoding: 'base64',
        success: function () {
          wx.hideLoading();
          self.setData({ posterLoading: false, posterPath: path });
        },
        fail: function () {
          wx.hideLoading();
          self.setData({ posterLoading: false });
          wx.showToast({ title: '写入图片失败', icon: 'none' });
        }
      });
    }).catch(function (err) {
      wx.hideLoading();
      self.setData({ posterLoading: false });
      wx.showModal({ title: '生成失败', content: err.msg || '请稍后再试', showCancel: false });
    });
  },

  onPreview: function () {
    if (this.data.posterPath) wx.previewImage({ urls: [this.data.posterPath] });
  },

  onSavePoster: function () {
    var path = this.data.posterPath;
    if (!path) return;
    wx.saveImageToPhotosAlbum({
      filePath: path,
      success: function () { wx.showToast({ title: '已存相册', icon: 'success' }); },
      fail: function (err) {
        if (String(err.errMsg || '').indexOf('auth') >= 0) {
          wx.showModal({
            title: '需要相册权限',
            content: '请在设置里允许保存到相册',
            confirmText: '去设置',
            success: function (r) { if (r.confirm) wx.openSetting(); }
          });
          return;
        }
        wx.showToast({ title: '保存失败', icon: 'none' });
      }
    });
  }
});

function lineBreak() {
  return String.fromCharCode(10);
}

function pickName(v) {
  var parts = [];
  if (v.communityName) parts.push(v.communityName);
  if (v.building) parts.push(v.building);
  if (v.roomNo) parts.push(v.roomNo);
  return parts.join(' ') || '未命名房源';
}

function buildMeta(v) {
  var parts = [];
  if (v.area) parts.push(v.area + '㎡');
  if (v.rooms) parts.push(v.rooms + '室' + (v.halls || 0) + '厅');
  var price = priceOf(v);
  if (price.value) parts.push(price.value + price.unit);
  return parts.join(' · ');
}

function priceOf(v) {
  if (v.dealType === '出租') {
    if (v.rentPrice) return { value: String(v.rentPrice), unit: '元/月' };
    return { value: '', unit: '' };
  }
  if (v.salePrice) return { value: String(v.salePrice), unit: '万' };
  return { value: '', unit: '' };
}
