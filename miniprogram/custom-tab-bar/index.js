Component({
  data: {
    selected: 0,
    list: [
      { path: '/pages/index/index', text: '房源', icon: '/assets/tab/at-home.png', iconActive: '/assets/tab/at-home-on.png' },
      { path: '/pages/create/index', text: '创作', icon: '/assets/tab/at-create.png', iconActive: '/assets/tab/at-create-on.png' },
      { path: '/pages/customer/index', text: '客户', icon: '/assets/tab/at-customer.png', iconActive: '/assets/tab/at-customer-on.png' },
      { path: '/pages/me/index', text: '个人', icon: '/assets/tab/at-me.png', iconActive: '/assets/tab/at-me-on.png' }
    ]
  },
  methods: {
    onTap: function (e) {
      var index = Number(e.currentTarget.dataset.index);
      var item = this.data.list[index];
      if (!item) return;
      wx.switchTab({ url: item.path });
    }
  }
});
