/* ============================================================
 * PocketEnv 官网配色切换
 *
 * 优先认 ?theme=light|dark：应用内 WebView 按界面深浅在官网地址上
 * 追加该参数。没有参数时跟随系统深浅（prefers-color-scheme），并监听
 * 系统切换；禁用 JS 时保持 :root 的深色视觉。
 * 放在 <head> 中同步执行，避免浅色页面先闪一帧深色。
 * ============================================================ */
(function () {
  var root = document.documentElement;
  var match = /[?&]theme=(light|dark)(?:&|$)/.exec(location.search);
  if (match) {
    root.setAttribute('data-theme', match[1]);
    return;
  }
  if (!window.matchMedia) return;
  var media = window.matchMedia('(prefers-color-scheme: light)');
  var apply = function () {
    root.setAttribute('data-theme', media.matches ? 'light' : 'dark');
  };
  apply();
  if (media.addEventListener) {
    media.addEventListener('change', apply);
  } else if (media.addListener) {
    media.addListener(apply); // 旧版 Safari / WebView
  }
})();
