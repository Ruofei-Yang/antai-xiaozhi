var api = require('../../utils/api.js');
var nav = require('../../utils/nav.js');

var DECORATIONS = ['毛坯', '简装', '精装', '豪装', '其他'];

function uuid() {
  return 'r' + Date.now() + Math.floor(Math.random() * 1000);
}

function isLink(s) {
  return /^https?:[/][/]/i.test(s);
}

Page({
  data: {
    navTop: 44,
    text: '',
    draft: null,
    warnings: [],
    matched: [],
    matchedText: '',
    resultMeta: '',
    parsed: false,
    loading: false,
    sourceHint: '',
    dedupeHint: '',
    imageLoading: false,
    recording: false,
    decorations: DECORATIONS,
    decorIndex: -1
  },

  onLoad: function (query) {
    var self = this;
    this.setData({ navTop: nav.get().top });
    if (query && query.taskId) {
      this.loadTask(query.taskId);
    }
    this.recorder = wx.getRecorderManager();
    this.recorder.onStop(function (res) {
      self.uploadAudio(res.tempFilePath);
    });
    this.recorder.onError(function () {
      self.setData({ recording: false });
      wx.showToast({ title: '录音失败，请检查麦克风权限', icon: 'none' });
    });
  },

  // 从小智带过来的解析任务：直接填表
  loadTask: function (taskId) {
    var self = this;
    api.get('/api/intake/' + taskId).then(function (res) {
      self.applyBackend(res, false);
    }).catch(function (err) {
      wx.showToast({ title: err.msg || '任务已失效', icon: 'none' });
    });
  },

  // ---------- 截图 ----------

  onPickImage: function () {
    var self = this;
    if (this.data.imageLoading) return;
    wx.chooseMedia({
      count: 1,
      mediaType: ['image'],
      sizeType: ['compressed'],
      success: function (r) {
        var file = r.tempFiles[0];
        self.setData({ imageLoading: true });
        wx.getFileSystemManager().readFile({
          filePath: file.tempFilePath,
          encoding: 'base64',
          success: function (data) {
            api.post('/api/intake/image', {
              reqId: uuid(),
              imageBase64: data.data,
              mime: 'image/jpeg'
            }).then(function (res) {
              self.setData({ imageLoading: false });
              self.applyBackend(res, false);
            }).catch(function (err) {
              self.setData({ imageLoading: false });
              wx.showModal({ title: '截图识别失败', content: err.msg || '请换一张试试', showCancel: false });
            });
          },
          fail: function () {
            self.setData({ imageLoading: false });
            wx.showToast({ title: '读取图片失败', icon: 'none' });
          }
        });
      }
    });
  },

  // ---------- 语音 ----------

  onVoiceStart: function () {
    if (this.data.recording) return;
    var self = this;
    this._pressing = true;
    wx.authorize({
      scope: 'scope.record',
      success: function () {
        // 用户可能授权弹窗还没关就松手了，这时不要再开始录音。
        if (!self._pressing) return;
        self.setData({ recording: true });
        self.recorder.start({
          duration: 60000,
          format: 'mp3',
          sampleRate: 16000,
          numberOfChannels: 1,
          encodeBitRate: 48000
        });
      },
      fail: function () {
        self._pressing = false;
        wx.showModal({
          title: '需要麦克风权限',
          content: '请在设置里允许录音',
          confirmText: '去设置',
          success: function (r) { if (r.confirm) wx.openSetting(); }
        });
      }
    });
  },

  onVoiceEnd: function () {
    this._pressing = false;
    if (!this.data.recording) return;
    this.setData({ recording: false });
    this.recorder.stop();
  },

  uploadAudio: function (filePath) {
    var self = this;
    if (!filePath) return;
    wx.showLoading({ title: '转文字', mask: true });
    wx.uploadFile({
      url: api.BASE_URL + '/api/intake/audio',
      filePath: filePath,
      name: 'file',
      formData: { reqId: uuid() },
      header: { Authorization: 'Bearer ' + api.token() },
      success: function (res) {
        wx.hideLoading();
        var body = {};
        try { body = JSON.parse(res.data); } catch (e) { body = {}; }
        if (body.code === 0) {
          self.applyBackend(body.data, false);
          return;
        }
        wx.showModal({ title: '没听清', content: body.msg || '请再说一遍', showCancel: false });
      },
      fail: function () {
        wx.hideLoading();
        wx.showToast({ title: '上传失败', icon: 'none' });
      }
    });
  },

  onInput: function (e) {
    this.setData({ text: e.detail.value });
  },

  onParse: function () {
    var text = (this.data.text || '').trim();
    if (!text) {
      wx.showToast({ title: '先粘贴房源文本或链接', icon: 'none' });
      return;
    }
    if (this.data.loading) return;

    var self = this;
    var link = isLink(text);
    this.setData({ loading: true, sourceHint: '', dedupeHint: '' });

    var req = link
      ? api.post('/api/intake/link', { reqId: uuid(), url: text })
      : api.post('/api/intake', { reqId: uuid(), type: 'text', text: text });

    req.then(function (res) {
      self.setData({ loading: false });
      self.applyBackend(res, link);
    }).catch(function (err) {
      self.setData({ loading: false });
      if (err.code === 1001) {
        wx.showModal({
          title: '需要登录',
          content: '解析在服务端做，请先登录。',
          confirmText: '去登录',
          success: function () { wx.navigateTo({ url: '/pages/login/index' }); }
        });
        return;
      }
      if (err.code === -1) {
        wx.showModal({
          title: '连不上后端',
          content: '解析必须在服务端完成。检查后端是否启动（http://127.0.0.1:8080），并在开发者工具里勾选「不校验合法域名」。',
          showCancel: false
        });
        return;
      }
      wx.showModal({
        title: '解析失败',
        content: err.msg,
        showCancel: false
      });
    });
  },

  applyBackend: function (res, isLinkInput) {
    this.lastTaskId = res.taskId;
    var d = res.draft || {};
    var unitPrice = null;
    if (d.salePrice && d.area) {
      unitPrice = Math.round((d.salePrice * 10000) / d.area);
    }
    var idx = DECORATIONS.indexOf(d.decoration);
    var dedupeHint = '';
    if (res.dedupe && res.dedupe.exactId) {
      dedupeHint = '门店已有这条：' + res.dedupe.exactText + '（确认会提示重复）';
    } else if (res.dedupe && res.dedupe.candidates && res.dedupe.candidates.length) {
      dedupeHint = '同小区还有 ' + res.dedupe.candidates.length + ' 条，注意别录重';
    }

    var loc = [d.communityName, d.building, d.unit, d.roomNo].filter(function (x) { return x; }).join('');
    var areaText = d.area ? d.area + '㎡' : '';
    var priceText = d.salePrice ? d.salePrice + '万' : (d.rentPrice ? d.rentPrice + '元/月' : '');
    var resultMeta = [loc, areaText, priceText].filter(function (x) { return x; }).join(' · ');
    var matchedText = (res.matched || []).join(' · ');

    this.setData({
      parsed: true,
      sourceHint: isLinkInput && res.sourceUrl ? ('来源链接：' + res.sourceUrl) : '',
      dedupeHint: dedupeHint,
      warnings: res.warnings || [],
      matched: res.matched || [],
      matchedText: matchedText,
      resultMeta: resultMeta,
      decorIndex: idx,
      draft: {
        dealType: d.dealType || '出售',
        propertyType: d.propertyType || '住宅',
        community: d.communityName || '',
        building: d.building || '',
        unit: d.unit || '',
        roomNo: d.roomNo || '',
        floor: d.floor,
        floorTotal: d.floorTotal,
        rooms: d.rooms,
        halls: d.halls,
        baths: d.baths,
        area: d.area,
        decoration: d.decoration || '',
        salePrice: d.salePrice,
        unitPrice: unitPrice,
        rentPrice: d.rentPrice,
        remark: d.remark || ''
      }
    });
  },

  onField: function (e) {
    var f = e.currentTarget.dataset.field;
    var v = e.detail.value;
    var o = {};
    o['draft.' + f] = v;
    this.setData(o);
    if (f === 'salePrice' || f === 'area') {
      this.recalcUnit();
    }
  },

  recalcUnit: function () {
    var d = this.data.draft;
    if (!d) return;
    var price = parseFloat(d.salePrice);
    var area = parseFloat(d.area);
    if (price > 0 && area > 0) {
      this.setData({ 'draft.unitPrice': Math.round((price * 10000) / area) });
    }
  },

  onDecor: function (e) {
    var i = parseInt(e.detail.value, 10);
    this.setData({ decorIndex: i, 'draft.decoration': DECORATIONS[i] });
  },

  onDealType: function (e) {
    this.setData({ 'draft.dealType': e.currentTarget.dataset.type });
  },

  onSave: function () {
    var d = this.data.draft;
    if (!d) return;
    if (!d.community) {
      wx.showToast({ title: '小区名必填', icon: 'none' });
      return;
    }
    if (!d.salePrice && !d.rentPrice) {
      wx.showToast({ title: '售价或租价至少填一个', icon: 'none' });
      return;
    }
    if (!this.lastTaskId) {
      wx.showToast({ title: '请先解析一次', icon: 'none' });
      return;
    }

    var self = this;
    this.setData({ loading: true });
    wx.showLoading({ title: '入库中' });
    api.post('/api/listings', {
      reqId: uuid(),
      taskId: this.lastTaskId,
      tags: [],
      draft: {
        dealType: d.dealType,
        propertyType: d.propertyType,
        communityName: d.community,
        building: d.building,
        unit: d.unit,
        roomNo: d.roomNo,
        floor: d.floor ? parseInt(d.floor, 10) : null,
        floorTotal: d.floorTotal ? parseInt(d.floorTotal, 10) : null,
        rooms: d.rooms ? parseInt(d.rooms, 10) : null,
        halls: d.halls ? parseInt(d.halls, 10) : null,
        baths: d.baths ? parseInt(d.baths, 10) : null,
        area: d.area ? parseFloat(d.area) : null,
        decoration: d.decoration,
        salePrice: d.salePrice ? parseFloat(d.salePrice) : null,
        rentPrice: d.rentPrice ? parseFloat(d.rentPrice) : null,
        remark: d.remark
      }
    }).then(function () {
      wx.hideLoading();
      self.setData({ loading: false });
      wx.showToast({ title: '已入库', icon: 'success' });
      setTimeout(function () { wx.navigateBack(); }, 600);
    }).catch(function (err) {
      wx.hideLoading();
      self.setData({ loading: false });
      if (err.code === 4001) {
        var id = err.data ? err.data.id : null;
        wx.showModal({
          title: '已经录过了',
          content: err.msg,
          confirmText: id ? '去看这条' : '知道了',
          success: function (r) {
            if (r.confirm && id) {
              wx.redirectTo({ url: '/pages/listing/detail?id=' + id });
            }
          }
        });
        return;
      }
      if (err.code === 1001) {
        wx.showModal({
          title: '需要登录',
          content: '入库要求登录。',
          confirmText: '去登录',
          success: function () { wx.navigateTo({ url: '/pages/login/index' }); }
        });
        return;
      }
      wx.showModal({ title: '入库失败', content: err.msg, showCancel: false });
    });
  },

  onBack: function () {
    var pages = getCurrentPages();
    if (pages.length > 1) {
      wx.navigateBack();
    } else {
      wx.switchTab({ url: '/pages/index/index' });
    }
  },

  onRepaste: function () {
    this.setData({
      parsed: false,
      text: '',
      draft: null,
      warnings: [],
      matched: [],
      matchedText: '',
      resultMeta: '',
      sourceHint: '',
      dedupeHint: '',
      decorIndex: -1
    });
    wx.pageScrollTo({ scrollTop: 0, duration: 160 });
  },

  onCancel: function () {
    wx.navigateBack();
  }
});
