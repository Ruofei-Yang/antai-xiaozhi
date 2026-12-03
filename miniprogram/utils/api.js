// 所有后端请求都走这里：统一 baseUrl、token、错误处理
var BASE_URL = 'http://127.0.0.1:8080';

var TOKEN_KEY = 'antai_token';
var MEMBER_KEY = 'antai_member';

function token() {
  return wx.getStorageSync(TOKEN_KEY) || '';
}

function clearAuth() {
  wx.removeStorageSync(TOKEN_KEY);
  wx.removeStorageSync(MEMBER_KEY);
}

function request(method, path, data, needAuth) {
  return new Promise(function (resolve, reject) {
    var header = { 'content-type': 'application/json' };
    if (needAuth !== false) {
      var t = token();
      if (t) header.Authorization = 'Bearer ' + t;
    }
    wx.request({
      url: BASE_URL + path,
      method: method,
      data: data || {},
      header: header,
      success: function (res) {
        if (res.statusCode !== 200) {
          reject({ code: res.statusCode, msg: '服务异常(' + res.statusCode + ')' });
          return;
        }
        var body = res.data || {};
        if (body.code === 0) {
          resolve(body.data);
          return;
        }
        if (body.code === 1001) {
          clearAuth();
        }
        reject({ code: body.code, msg: body.msg || '请求失败' });
      },
      fail: function (err) {
        // 把工具给的原始 errMsg 带出来，方便判断是域名校验还是端口没开
        var detail = (err && err.errMsg) ? err.errMsg : '未知错误';
        reject({ code: -1, msg: '请求失败：' + detail });
      }
    });
  });
}

module.exports = {
  BASE_URL: BASE_URL,
  TOKEN_KEY: TOKEN_KEY,
  MEMBER_KEY: MEMBER_KEY,
  token: token,
  clearAuth: clearAuth,
  get: function (path, needAuth) {
    return request('GET', path, {}, needAuth);
  },
  post: function (path, data, needAuth) {
    return request('POST', path, data, needAuth);
  },
  put: function (path, data) {
    return request('PUT', path, data, true);
  },
  del: function (path) {
    return request('DELETE', path, {}, true);
  }
};
