var api = require('../../utils/api.js');

function uuid() {
  return 'z' + Date.now() + Math.floor(Math.random() * 1000);
}

Component({
  properties: {
    hiddenBall: {
      type: Boolean,
      value: false
    }
  },

  data: {
    open: false,
    text: '',
    loading: false,
    reply: '',
    items: [],
    recording: false,
    bubble: false,
    taskId: '',
    kb: 0
  },

  lifetimes: {
    attached: function () {
      var self = this;
      this.history = [];
      this.recorder = wx.getRecorderManager();
      this.recorder.onStop(function (res) {
        self.upload(res.tempFilePath);
      });
      this.recorder.onError(function () {
        self.setData({ recording: false });
        self.say('麦克风没开权限');
      });
    }
  },

  methods: {
    open: function () {
      this.setData({ open: true, bubble: false });
    },

    toggle: function () {
      this.setData({ open: !this.data.open, bubble: false });
    },

    onInput: function (e) {
      this.setData({ text: e.detail.value });
    },

    // 组件是 fixed 定位，键盘不会自动推上来，这里手动抬
    onKeyboard: function (e) {
      this.setData({ kb: e.detail.height || 0 });
    },

    onSend: function () {
      var text = (this.data.text || '').trim();
      if (!text) {
        this.say('想问点什么？比如「红桥区两室三百万以内」');
        return;
      }
      this.ask(text);
    },

    ask: function (text) {
      var self = this;
      if (!api.token()) {
        this.say('先登录再用小智');
        return;
      }
      this.setData({ loading: true });
      api.post('/api/agent/chat', { text: text, history: this.history || [] })
        .then(function (data) {
          self.push(text, data.reply);
          self.setData({
            loading: false,
            open: false,          // 收起面板，否则面板会盖住气泡
            text: '',
            reply: (data.reply && data.reply.length) ? data.reply : '没找到符合条件的房源',
            items: data.items || [],
            taskId: data.action === 'intake' ? (data.taskId || '') : '',
            bubble: true
          });
          self.autoHide();
        })
        .catch(function (err) {
          self.setData({ loading: false });
          self.say(err.msg || '小智开小差了');
        });
    },

    // 只保留最近 8 条，避免请求体越来越大
    push: function (userText, replyText) {
      if (!this.history) this.history = [];
      this.history.push({ role: 'user', content: userText });
      if (replyText) this.history.push({ role: 'assistant', content: replyText });
      while (this.history.length > 8) this.history.shift();
    },

    onGoIntake: function () {
      var taskId = this.data.taskId;
      if (!taskId) return;
      this.setData({ bubble: false });
      wx.navigateTo({ url: '/pages/intake/index?taskId=' + taskId });
    },

    autoHide: function () {
      var self = this;
      clearTimeout(this.timer);
      this.timer = setTimeout(function () {
        self.setData({ bubble: false });
      }, 6000);
    },

    say: function (msg) {
      this.setData({ reply: msg, items: [], bubble: true });
      this.autoHide();
    },

    onVoiceStart: function () {
      var self = this;
      if (this.data.recording) return;
      wx.authorize({
        scope: 'scope.record',
        success: function () {
          self.setData({ recording: true, bubble: false });
          self.recorder.start({
            duration: 60000, format: 'mp3', sampleRate: 16000,
            numberOfChannels: 1, encodeBitRate: 48000
          });
        },
        fail: function () { self.say('需要麦克风权限'); }
      });
    },

    onVoiceEnd: function () {
      if (!this.data.recording) return;
      this.setData({ recording: false, loading: true });
      this.recorder.stop();
    },

    upload: function (filePath) {
      var self = this;
      if (!filePath) return;
      wx.uploadFile({
        url: api.BASE_URL + '/api/intake/audio',
        filePath: filePath,
        name: 'file',
        formData: { reqId: uuid() },
        header: { Authorization: 'Bearer ' + api.token() },
        success: function (res) {
          var body = {};
          try { body = JSON.parse(res.data); } catch (e) { body = {}; }
          if (body.code === 0) {
            var d = body.data.draft || {};
            var text = [d.communityName, d.rooms ? d.rooms + '室' : '', d.area ? d.area + '平' : '',
              d.salePrice ? d.salePrice + '万' : ''].filter(Boolean).join(' ');
            self.setData({ loading: false, open: false });
            self.say('听到：' + (text || '（没听清房源信息）'));
            return;
          }
          self.setData({ loading: false });
          self.say(body.msg || '没听清');
        },
        fail: function () {
          self.setData({ loading: false });
          self.say('语音上传失败');
        }
      });
    },

    onItemTap: function (e) {
      var id = e.currentTarget.dataset.id;
      wx.navigateTo({ url: '/pages/listing/detail?id=' + id });
    },

    closeBubble: function () {
      this.setData({ bubble: false });
    }
  }
});
