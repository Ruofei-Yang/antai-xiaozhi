// 自定义导航：顶部给微信胶囊留出空间，不覆盖胶囊
function getNav() {
  var top = 44;
  var height = 32;
  try {
    var menu = wx.getMenuButtonBoundingClientRect();
    if (menu && menu.top) {
      top = menu.top;
      height = menu.height || 32;
    }
  } catch (e) {}
  return { top: top, height: height };
}

module.exports = { get: getNav };
