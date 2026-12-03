var api = require('../../utils/api.js');

var MAX = 12;
var STYLES = [
  { key: 'moments', label: '朋友圈' },
  { key: 'group', label: '微信群' },
  { key: 'pro', label: '专业简介' },
  { key: 'price', label: '突出价格' }
];

Page({
  data: {
    listings: [],
    checkedCount: 0,
    max: MAX,
    styles: STYLES,
    style: 'moments',
    copyIndex: 0,
    copyNames: [],
    copyText: '',
    copyLoading: false,
    posterPath: '',
    posterCount: 0,
    posterLoading: false
  },

  onShow: function () {
    this.loadListings();
  },

  loadListings: function () {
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
      var list = rows.map(function (v) {
        return {
          id: v.id,
          name: v.communityName || '未命名房源',
          meta: buildMeta(v),
          checked: false
        };
      });
      self.setData({
        listings: list,
        copyNames: list.map(function (x) { return x.name; }),
        checkedCount: 0
      });
    }).catch(function (err) {
      wx.showToast({ title: err.msg || '加载失败', icon: 'none' });
    });
  },

  onGoListings: function () {
    wx.switchTab({ url: '/pages/index/index' });
  },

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

  checkedIds: function () {
    var out = [];
    for (var i = 0; i < this.data.listings.length; i++) {
      if (this.data.listings[i].checked) out.push(this.data.listings[i].id);
    }
    return out;
  },

  // ---------- 文案 ----------

  onStyle: function (e) {
    this.setData({ style: e.currentTarget.dataset.key });
  },

  onPickCopy: function (e) {
    this.setData({ copyIndex: Number(e.detail.value) });
  },

  onMakeCopy: function () {
    var self = this;
    var list = this.data.listings;
    if (!list.length) {
      wx.showToast({ title: '先选房源', icon: 'none' });
      return;
    }
    var target = list[this.data.copyIndex];
    if (!target) return;
    this.setData({ copyLoading: true });
    api.post('/api/copywriting', { listingIds: [target.id], styles: [this.data.style] })
      .then(function (data) {
        var byListing = data[target.id] || data[String(target.id)] || {};
        var c = byListing[self.data.style];
        self.setData({ copyLoading: false, copyText: c ? (c.body + lineBreak() + lineBreak() + (c.points || []).join(lineBreak())) : '' });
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
          self.setData({ posterLoading: false, posterPath: path, posterCount: data.count });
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

function buildMeta(v) {
  var parts = [];
  if (v.rooms) parts.push(v.rooms + '室' + (v.halls || 0) + '厅');
  if (v.area) parts.push(v.area + '㎡');
  if (v.dealType === '出租') {
    if (v.rentPrice) parts.push(v.rentPrice + '元/月');
  } else if (v.salePrice) {
    parts.push(v.salePrice + '万');
  }
  return parts.join(' · ');
}
