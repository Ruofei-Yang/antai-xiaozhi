var api = require('../../utils/api.js');

Page({
  data: {
    loading: false,
    agreed: true,
    // 仅调试用：mock 模式下可以直接指定 openid 切换账号
    accounts: [
      { name: '张三（店长）', openid: 'mock_1' },
      { name: '李四（经纪人）', openid: 'mock_2' },
      { name: '未绑定用户', openid: 'mock_999' }
    ]
  },

  // 正常登录：微信给 code，后端换 openid
  onLogin: function () {
    var self = this;
    if (this.data.loading) return;
    if (!this.data.agreed) {
      wx.showToast({ title: '请先勾选协议', icon: 'none' });
      return;
    }
    this.setData({ loading: true });
    wx.login({
      success: function (res) {
        if (!res.code) {
          self.setData({ loading: false });
          wx.showToast({ title: '拿不到 code', icon: 'none' });
          return;
        }
        self.doLogin(res.code);
      },
      fail: function () {
        self.setData({ loading: false });
        wx.showToast({ title: '微信登录失败', icon: 'none' });
      }
    });
  },

  // 测试入口：直接指定 openid 登录，跳过 wx.login
  onAccount: function (e) {
    if (this.data.loading) return;
    this.setData({ loading: true });
    this.doLogin('mock:' + e.currentTarget.dataset.openid);
  },

  onToggleTerms: function () {
    this.setData({ agreed: !this.data.agreed });
  },

  doLogin: function (code) {
    var self = this;
    api.post('/api/auth/login', { code: code }, false)
      .then(function (data) {
        wx.setStorageSync(api.TOKEN_KEY, data.token);
        wx.setStorageSync(api.MEMBER_KEY, data.member);
        self.setData({ loading: false });
        wx.showToast({ title: '欢迎，' + data.member.name, icon: 'none' });
        setTimeout(function () {
          wx.switchTab({ url: '/pages/index/index' });
        }, 500);
      })
      .catch(function (err) {
        self.setData({ loading: false });
        if (err.code === 1003) {
          wx.showModal({
            title: '还没开通',
            content: err.msg,
            showCancel: false
          });
          return;
        }
        if (err.code === -1) {
          wx.showModal({
            title: '连不上后端',
            content: err.msg + '\n\n按顺序检查：\n1. 后端是否启动：浏览器打开 http://127.0.0.1:8080/api/auth/me 应返回 JSON\n2. 开发者工具「详情 → 本地设置」勾选「不校验合法域名」\n3. 手机预览时 127.0.0.1 指向手机自己，要改用电脑局域网 IP',
            showCancel: false
          });
          return;
        }
        wx.showToast({ title: err.msg, icon: 'none' });
      });
  }
});
