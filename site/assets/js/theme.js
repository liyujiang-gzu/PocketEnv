/* ============================================================
 * PocketEnv 官网配色切换：只认 ?theme=light|dark
 *
 * 应用内 WebView 会按界面深浅在官网地址上追加该参数；普通浏览器
 * 访问不带参数，保持站点默认的深色视觉。
 * 放在 <head> 中同步执行，避免浅色页面先闪一帧深色。
 * ============================================================ */
(function () {
  var match = /[?&]theme=(light|dark)(?:&|$)/.exec(location.search);
  if (match) {
    document.documentElement.setAttribute('data-theme', match[1]);
  }
})();
