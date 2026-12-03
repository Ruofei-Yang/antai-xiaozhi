var api = require('../../utils/api.js');
var fmt = require('../../utils/format.js');

var STATUS_OPTIONS = ['公盘', '待确认', '私盘', '淘宝池', '已售', '暂不推荐'];

Page({
  data: {
    item: null,
    fields: [],
    statusText: '',
    statusClass: '',
    priceText: '',
    empty: true
  },

  onLoad: function (query) {
    this.id = query.id;
  },

  onShow: function () {
    this.load();
  },

  load: function () {
    var self = this;
    if (!api.token()) {
      this.setData({ empty: true });
      return;
    }
    var base = '/api/listings/' + this.id;
    Promise.all([api.get(base), api.get(base + '/visits'), api.get(base + '/comments')])
      .then(function (res) {
        self.render(res[0], res[1] || [], res[2] || []);
      })
      .catch(function (err) {
        if (err.code === 1001) {
          wx.showModal({
            title: '需要登录',
            content: '登录后才能看房源详情。',
            confirmText: '去登录',
            success: function (r) {
              if (r.confirm) wx.navigateTo({ url: '/pages/login/index' });
            }
          });
          return;
        }
        self.setData({ empty: true });
        wx.showToast({ title: err.msg || '加载失败', icon: 'none' });
      });
  },

  render: function (v, visits, comments) {
    var fields = [
      { label: '交易类型', value: v.dealType || '—' },
      { label: '用途', value: v.propertyType || '—' },
      { label: '区域', value: (v.district || '—') + ' ' + (v.areaName || '') },
      { label: '小区', value: v.communityName || '—' },
      { label: '座栋/单元', value: (v.building || '—') + ' / ' + (v.unit || '—') },
      { label: '房号', value: v.roomNo || '—' },
      { label: '楼层', value: fmt.floorText(v) },
      { label: '房型', value: fmt.layoutText(v) },
      { label: '建筑面积', value: fmt.areaText(v.area) },
      { label: '朝向', value: v.orientation || '—' },
      { label: '装修', value: v.decoration || '—' },
      { label: '产权', value: v.propertyNature || '—' },
      { label: '售价', value: v.salePrice ? v.salePrice + ' 万' : '—' },
      { label: '单价', value: v.unitPrice ? v.unitPrice + ' 元/㎡' : '—' },
      { label: '租价', value: v.rentPrice ? v.rentPrice + ' 元/月' : '—' },
      { label: '备注', value: v.remark || '—' }
    ];
    var visitList = [];
    for (var i = 0; i < visits.length; i++) {
      visitList.push({ at: visits[i].id, by: visits[i].memberName || '同事', count: visits[i].customerCount });
    }
    var commentList = [];
    for (var j = 0; j < comments.length; j++) {
      commentList.push({ at: comments[j].id, by: comments[j].memberName || '同事', text: comments[j].content });
    }
    this.setData({
      item: {
        locText: fmt.locText(v),
        dealType: v.dealType,
        propertyType: v.propertyType,
        source: v.crmNo ? ('CRM ' + v.crmNo) : '小程序录入',
        visits: visitList,
        comments: commentList
      },
      fields: fields,
      empty: false,
      statusText: v.status,
      statusClass: fmt.statusClass(v.status),
      priceText: fmt.priceText(v)
    });
  },

  onChangeStatus: function () {
    var self = this;
    wx.showActionSheet({
      itemList: STATUS_OPTIONS,
      success: function (res) {
        var status = STATUS_OPTIONS[res.tapIndex];
        wx.showLoading({ title: '保存中' });
        api.put('/api/listings/' + self.id + '/status', { status: status })
          .then(function () {
            wx.hideLoading();
            wx.showToast({ title: '已改为' + status, icon: 'none' });
            self.load();
          })
          .catch(function (err) {
            wx.hideLoading();
            wx.showToast({ title: err.msg || '保存失败', icon: 'none' });
          });
      }
    });
  },

  onAddVisit: function () {
    var self = this;
    wx.showModal({
      title: '记录带看',
      editable: true,
      placeholderText: '带看客户数，例如 2',
      success: function (res) {
        if (!res.confirm) return;
        var count = parseInt(res.content, 10) || 1;
        api.post('/api/listings/' + self.id + '/visits', { count: count })
          .then(function () {
            wx.showToast({ title: '已记录', icon: 'success' });
            self.load();
          })
          .catch(function (err) {
            wx.showToast({ title: err.msg || '记录失败', icon: 'none' });
          });
      }
    });
  },

  onAddComment: function () {
    var self = this;
    wx.showModal({
      title: '写评价 / 客户反馈',
      editable: true,
      placeholderText: '例如：采光一般 / 客户反馈朝北介意',
      success: function (res) {
        if (!res.confirm || !res.content) return;
        api.post('/api/listings/' + self.id + '/comments', { content: res.content })
          .then(function () {
            wx.showToast({ title: '已保存', icon: 'success' });
            self.load();
          })
          .catch(function (err) {
            wx.showToast({ title: err.msg || '保存失败', icon: 'none' });
          });
      }
    });
  },

  onCreate: function () {
    wx.navigateTo({ url: '/pages/create/index?id=' + this.id });
  },

  onDelete: function () {
    var self = this;
    wx.showModal({
      title: '删除房源',
      content: '删除后门店所有人都看不到这条记录，确定吗？',
      success: function (res) {
        if (!res.confirm) return;
        api.del('/api/listings/' + self.id)
          .then(function () {
            wx.showToast({ title: '已删除', icon: 'success' });
            setTimeout(function () { wx.navigateBack(); }, 500);
          })
          .catch(function (err) {
            wx.showToast({ title: err.msg || '删除失败', icon: 'none' });
          });
      }
    });
  }
});
