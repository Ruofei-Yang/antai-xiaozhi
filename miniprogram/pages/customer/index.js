var nav = require('../../utils/nav.js');

var CUSTOMERS = [
  {
    id: 'demo-wang',
    initial: '王',
    name: '王姐',
    tag: '待回访',
    state: 'pending',
    group: 'pending',
    time: '12/2',
    line: '仁爱花园 · 120–140 万',
    next: '周五复看'
  },
  {
    id: 'demo-li',
    initial: '李',
    name: '李先生',
    tag: '待回访',
    state: 'pending',
    group: 'pending',
    time: '3 天前',
    line: '君隆广场 · 90–100 万',
    next: '今天回访'
  },
  {
    id: 'demo-chen',
    initial: '陈',
    name: '陈女士',
    tag: '已带看',
    state: 'visited',
    group: 'visited',
    time: '12/1',
    line: '万科城市之光 · 250–300 万',
    next: '已看 3 套，想再看'
  },
  {
    id: 'demo-zhao',
    initial: '赵',
    name: '赵先生',
    tag: '新客户',
    state: 'new',
    group: 'pending',
    time: '今天',
    line: '远洋新干线 · 300 万以上',
    next: '未联系'
  }
];

Page({
  data: {
    navTop: 44,
    stats: { total: 12, due: 3, week: 5 },
    activeFilter: 'all',
    customers: CUSTOMERS,
    filtered: CUSTOMERS
  },

  onLoad: function () {
    this.setData({ navTop: nav.get().top });
    this.applyFilter('all');
  },

  onShow: function () {
    var tab = this.getTabBar && this.getTabBar();
    if (tab) tab.setData({ selected: 2 });
  },

  applyFilter: function (filter) {
    var list = this.data.customers;
    var filtered = filter === 'all' ? list : list.filter(function (item) {
      return item.group === filter;
    });
    this.setData({ activeFilter: filter, filtered: filtered });
  },

  onFilter: function (e) {
    this.applyFilter(e.currentTarget.dataset.filter);
  },

  onAddCustomer: function () {
    wx.showToast({ title: '客户新增待接入', icon: 'none' });
  },

  onCustomer: function () {
    wx.showToast({ title: '客户档案待接入', icon: 'none' });
  },

  onAlert: function () {
    wx.showToast({ title: '客户提醒待接入', icon: 'none' });
  }
});
