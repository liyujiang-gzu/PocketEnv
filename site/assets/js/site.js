/* ============================================================
 * PocketEnv 官网脚本：语言切换 + 终端打字机回放 + 滚动浮现
 * 纯原生 JS，无依赖，UTF-8
 * ============================================================ */

/* ---------- 语言切换 ---------- */
var LANG_KEY = 'pocketenv-lang';
var currentLang = localStorage.getItem(LANG_KEY) || 'zh';

function applyLang(lang) {
  currentLang = lang;
  document.documentElement.lang = lang === 'en' ? 'en' : 'zh-CN';
  var nodes = document.querySelectorAll('[data-zh]');
  for (var i = 0; i < nodes.length; i++) {
    var el = nodes[i];
    if (el.hasAttribute('data-en')) {
      var s = (lang === 'en') ? el.getAttribute('data-en') : el.getAttribute('data-zh');
      // 注意：data-html 仅用于静态作者内容里含 HTML（如 <em>）的元素；
      // 该路径走 innerHTML，严禁放置任何用户可控文本，否则会成为 XSS 注入点。
      if (el.getAttribute('data-html') === '1') {
        el.innerHTML = s;
      } else {
        el.textContent = s;
      }
    }
  }
  var title = document.getElementById('doc-title');
  if (title && title.hasAttribute('data-en')) {
    title.textContent = (lang === 'en') ? title.getAttribute('data-en') : title.getAttribute('data-zh');
  }
  var switches = document.querySelectorAll('.lang-switch button');
  for (var k = 0; k < switches.length; k++) {
    switches[k].setAttribute('aria-pressed', switches[k].getAttribute('data-lang') === lang ? 'true' : 'false');
  }
  localStorage.setItem(LANG_KEY, lang);
}

function setLang(lang) {
  applyLang(lang);
}

/* ---------- 终端打字机回放 ---------- */
var TERM_SCRIPT_ZH = [
  { txt: 'PocketEnv · Ubuntu 24.04', cls: 't-dim', wait: 600 },
  { txt: 'pwd', cmd: true, wait: 320 },
  { txt: '/data/data/cn.qqtheme.pocketenv/ubox/rootfs/projects/demo-app', cls: 't-out', wait: 500 },
  { txt: 'opencode', cmd: true, wait: 1000 },
  { txt: '> 打开项目并自举构建，跑单元测试验证', cls: 't-accent', wait: 800 },
  { txt: '· agent 正在读取项目结构…', cls: 't-dim', wait: 800 },
  { txt: '· 修改文件 .../repository/ToGuestPath.kt', cls: 't-dim', wait: 700 },
  { txt: '· 补充单元测试 ToGuestPathTest.kt', cls: 't-dim', wait: 700 },
  { txt: './gradlew :app:testDebugUnitTest', cmd: true, wait: 600 },
  { txt: '> Task :app:testDebugUnitTest', cls: 't-out', wait: 500 },
  { txt: 'BUILD SUCCESSFUL in 12s', cls: 't-accent', wait: 700 },
  { txt: '> 编辑 → 测试 → 构建，全部在手机完成。', cls: 't-accent', wait: 300 }
];

var TERM_SCRIPT_EN = [
  { txt: 'PocketEnv · Ubuntu 24.04', cls: 't-dim', wait: 600 },
  { txt: 'pwd', cmd: true, wait: 320 },
  { txt: '/data/data/cn.qqtheme.pocketenv/ubox/rootfs/projects/demo-app', cls: 't-out', wait: 500 },
  { txt: 'opencode', cmd: true, wait: 1000 },
  { txt: '> Open the project, self-host build, run unit tests', cls: 't-accent', wait: 800 },
  { txt: '· agent is reading the project structure…', cls: 't-dim', wait: 800 },
  { txt: '· editing .../repository/ToGuestPath.kt', cls: 't-dim', wait: 700 },
  { txt: '· adding unit test ToGuestPathTest.kt', cls: 't-dim', wait: 700 },
  { txt: './gradlew :app:testDebugUnitTest', cmd: true, wait: 600 },
  { txt: '> Task :app:testDebugUnitTest', cls: 't-out', wait: 500 },
  { txt: 'BUILD SUCCESSFUL in 12s', cls: 't-accent', wait: 700 },
  { txt: '> Edit → test → build, all done on the phone.', cls: 't-accent', wait: 300 }
];

function termScript() {
  return currentLang === 'en' ? TERM_SCRIPT_EN : TERM_SCRIPT_ZH;
}

var termTimer = null;
var termPlaying = false;
var termBody = null;
var termStatusEl = null;

function buildLine(step) {
  var lineEl = document.createElement('div');
  if (step.cmd) {
    lineEl.innerHTML = '<span class="t-prompt">$ </span>';
  }
  var span = document.createElement('span');
  span.className = step.cls || 't-out';
  lineEl.appendChild(span);
  termBody.appendChild(lineEl);
  termBody.scrollTop = termBody.scrollHeight;
  return span;
}

function playLine(idx) {
  if (idx >= termScript().length) {
    termPlaying = false;
    termStatusEl.textContent = currentLang === 'en' ? 'Replay complete' : '回放完成';
    appendCaret();
    return;
  }
  var step = termScript()[idx];
  var span = buildLine(step);
  typeChars(span, step.txt, idx);
}

function typeChars(span, text, idx) {
  if (!termPlaying) return;
  var i = 0;
  (function stepType() {
    if (!termPlaying) return;
    i++;
    span.textContent = text.slice(0, i);
    termBody.scrollTop = termBody.scrollHeight;
    if (i < text.length) {
      termTimer = setTimeout(stepType, 18);
    } else {
      termTimer = setTimeout(function () {
        playLine(idx + 1);
      }, termScript()[idx].wait || 400);
    }
  })();
}

function appendCaret() {
  var caret = document.createElement('span');
  caret.className = 't-caret';
  termBody.appendChild(caret);
  termBody.scrollTop = termBody.scrollHeight;
}

function startPlayback() {
  if (!termBody) {
    termBody = document.getElementById('term-body');
    termStatusEl = document.getElementById('term-status');
  }
  if (!termBody) return;
  termBody.innerHTML = '';
  termPlaying = true;
  if (termTimer) clearTimeout(termTimer);
  playLine(0);
}

function togglePlayback() {
  if (termPlaying) {
    termPlaying = false;
    if (termTimer) clearTimeout(termTimer);
    termStatusEl.textContent = currentLang === 'en' ? 'Paused' : '已暂停';
  } else {
    termBody.innerHTML = '';
    termPlaying = true;
    if (termTimer) clearTimeout(termTimer);
    playLine(0);
  }
}

/* ---------- 滚动浮现 ---------- */
function initReveal() {
  var els = document.querySelectorAll('.reveal');
  if (!('IntersectionObserver' in window)) {
    for (var i = 0; i < els.length; i++) els[i].classList.add('in');
    return;
  }
  var io = new IntersectionObserver(function (entries) {
    for (var i = 0; i < entries.length; i++) {
      if (entries[i].isIntersecting) {
        entries[i].target.classList.add('in');
        io.unobserve(entries[i].target);
      }
    }
  }, { threshold: 0.12 });
  for (var j = 0; j < els.length; j++) io.observe(els[j]);
}

/* ---------- 截图轮播图 ---------- */
function initCarousel() {
  var track = document.getElementById('carousel-track');
  if (!track) return;
  var cards = track.querySelectorAll('.shot');
  if (!cards.length) return;
  var dotsBox = document.getElementById('carousel-dots');
  var prevBtn = document.getElementById('carousel-prev');
  var nextBtn = document.getElementById('carousel-next');
  var current = 0;

  // 生成圆点导航
  for (var d = 0; d < cards.length; d++) {
    var dot = document.createElement('button');
    dot.className = 'carousel-dot';
    dot.setAttribute('aria-label', (currentLang === 'en' ? 'Slide ' : '第 ') + (d + 1));
    (function (idx) {
      dot.addEventListener('click', function () { goTo(idx); });
    })(d);
    dotsBox.appendChild(dot);
  }
  var dots = dotsBox.querySelectorAll('.carousel-dot');

  function refreshCurrent() {
    var w = track.clientWidth;
    var pos = track.scrollLeft;
    var best = 0;
    var bestDist = Infinity;
    for (var i = 0; i < cards.length; i++) {
      var center = cards[i].offsetLeft + cards[i].offsetWidth / 2 - w / 2;
      var dist = Math.abs(center - pos);
      if (dist < bestDist) { bestDist = dist; best = i; }
    }
    current = best;
    for (var k = 0; k < dots.length; k++) {
      dots[k].setAttribute('aria-current', k === current ? 'true' : 'false');
    }
    // 是否可再翻
    var maxScroll = track.scrollWidth - track.clientWidth;
    prevBtn.disabled = pos <= 1;
    nextBtn.disabled = pos >= maxScroll - 1;
  }

  var reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  function goTo(idx) {
    idx = Math.max(0, Math.min(cards.length - 1, idx));
    var card = cards[idx];
    track.scrollTo({ left: card.offsetLeft - (track.clientWidth - card.offsetWidth) / 2, behavior: reduced ? 'auto' : 'smooth' });
  }

  prevBtn.addEventListener('click', function () { goTo(current - 1); });
  nextBtn.addEventListener('click', function () { goTo(current + 1); });
  track.addEventListener('scroll', refreshCurrent, { passive: true });
  window.addEventListener('resize', refreshCurrent);

  // 自动播放：尊重减动效，暂停于 hover / 触摸
  var timer = null;
  if (!reduced) {
    timer = setInterval(function () { goTo(current + 1); }, 4500);
    track.addEventListener('mouseenter', function () { clearInterval(timer); });
    track.addEventListener('mouseleave', function () {
      clearInterval(timer);
      timer = setInterval(function () { goTo(current + 1); }, 4500);
    });
    track.addEventListener('touchstart', function () { clearInterval(timer); }, { passive: true });
  }

  refreshCurrent();
}

/* ---------- 初始化 ---------- */
document.addEventListener('DOMContentLoaded', function () {
  applyLang(currentLang);
  initReveal();
  initCarousel();
  var termSection = document.getElementById('term-body');
  if (termSection) {
    // 尊重系统「减少动态效果」偏好：跳过自动打字机，改为直接展示完成态。
    var reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (reduced) {
      renderStaticTerminal();
    } else if ('IntersectionObserver' in window) {
      var io = new IntersectionObserver(function (entries) {
        if (entries[0].isIntersecting) {
          startPlayback();
          io.disconnect();
        }
      }, { threshold: 0.4 });
      io.observe(termSection);
    } else {
      startPlayback();
    }
  }
});

/* 减少动态效果下：不播打字机，直接渲染最后一行内容并显示完成态 */
function renderStaticTerminal() {
  if (!termBody) {
    termBody = document.getElementById('term-body');
    termStatusEl = document.getElementById('term-status');
  }
  if (!termBody) return;
  termPlaying = false;
  if (termTimer) clearTimeout(termTimer);
  termBody.innerHTML = '';
  var script = termScript();
  for (var i = 0; i < script.length; i++) {
    var span = buildLine(script[i]);
    span.textContent = script[i].txt;
  }
  termBody.scrollTop = termBody.scrollHeight;
  termStatusEl.textContent = currentLang === 'en' ? 'Replay complete' : '回放完成';
}
