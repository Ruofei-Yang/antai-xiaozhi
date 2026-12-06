var api = require('../../utils/api.js');
var nav = require('../../utils/nav.js');

/**
 * 小智对话页。
 * 只负责“把用户的话发给 /api/agent/chat，把真实返回渲染出来”：
 * - 房源卡来自后端 items，不在这里编数据；
 * - action=intake 时给出“去核对”入口，跳到录入页；
 * - 改状态/删除这类写操作，后端现在没有对应工具，就不显示假的确认卡。
 */
Page({
  data: {
    navTop: 44,
    messages: [],
    draft: '',
    canSend: false,
    sending: false
  },

  onLoad: function (options) {
    var self = this;
    var patch = { navTop: nav.get().top };
    this.setData(patch);

    // 首页录音结束会带 text 过来：进页面直接发送，不要求用户再按一次发送。
    if (options && options.text) {
      var text = '';
      try {
        text = decodeURIComponent(options.text);
      } catch (e) {
        text = options.text;
      }
      if (text) {
        setTimeout(function () { self.sendText(text); }, 120);
      }
    }
  },

  onBack: function () {
    var pages = getCurrentPages();
    if (pages.length > 1) {
      wx.navigateBack();
    } else {
      wx.switchTab({ url: '/pages/index/index' });
    }
  },

  onInput: function (e) {
    var value = e.detail.value;
    this.setData({ draft: value, canSend: !!value.trim() });
  },

  onSend: function () {
    this.sendText(this.data.draft);
  },

  onQuick: function (e) {
    this.sendText(e.currentTarget.dataset.text || '');
  },

  sendText: function (text) {
    var self = this;
    var value = (text || '').trim();
    if (!value || this.data.sending) return;

    if (!api.token()) {
      wx.showModal({
        title: '先登录一下',
        content: '小智要看到门店房源，登录后才能回答。',
        confirmText: '去登录',
        success: function (res) {
          if (res.confirm) wx.navigateTo({ url: '/pages/login/index' });
        }
      });
      return;
    }

    var messages = this.data.messages.slice();
    var history = messages.map(function (m) {
      return {
        role: m.role,
        content: m.role === 'user' ? m.text : (m.text || '')
      };
    }).filter(function (h) { return h.content; }).slice(-8);

    messages.push({
      id: 'u' + Date.now(),
      role: 'user',
      text: value
    });

    this.setData({
      messages: messages,
      draft: '',
      canSend: false,
      sending: true
    }, this.scrollToEnd);

    api.post('/api/agent/chat', { text: value, history: history }, true)
      .then(function (data) {
        var items = (data && data.items ? data.items : []).map(function (h) {
          var price = String(h.price || '');
          var m = price.match(/^([\d.]+)\s*(.*)$/);
          return {
            id: h.id,
            name: h.title || '',
            meta: h.meta || '',
            priceNum: m ? m[1] : price,
            priceUnit: m ? m[2] : ''
          };
        });
        var reply = (data && data.reply) ? data.reply : '我没听明白，换个说法再试试。';
        var assistant = {
          id: 'a' + Date.now(),
          role: 'assistant',
          text: reply,
          items: items,
          action: (data && data.action) || 'none',
          taskId: (data && data.taskId) || ''
        };
        self.setData({
          messages: self.data.messages.concat(assistant),
          sending: false
        }, self.scrollToEnd);
      })
      .catch(function (err) {
        var msg = '没连上后端：' + ((err && err.msg) || '请稍后再试');
        if (err && err.code === 1001) {
          msg = '登录过期了，重新登录一下再问。';
        }
        var assistant = {
          id: 'a' + Date.now(),
          role: 'assistant',
          text: msg,
          items: [],
          action: 'none',
          taskId: ''
        };
        self.setData({
          messages: self.data.messages.concat(assistant),
          sending: false
        }, self.scrollToEnd);
      });
  },

  scrollToEnd: function () {
    setTimeout(function () {
      wx.pageScrollTo({ scrollTop: 999999, duration: 200 });
    }, 60);
  },

  onOpenHouse: function (e) {
    var id = e.currentTarget.dataset.id;
    if (!id) return;
    wx.navigateTo({ url: '/pages/listing/detail?id=' + id });
  },

  onGoIntake: function (e) {
    var taskId = e.currentTarget.dataset.taskid;
    if (!taskId) return;
    wx.navigateTo({ url: '/pages/intake/index?taskId=' + encodeURIComponent(taskId) });
  },

  onMic: function () {
    wx.showToast({ title: '语音入口还没接，先用文字', icon: 'none' });
  }
});
