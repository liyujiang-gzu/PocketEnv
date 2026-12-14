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
      // data-zh / data-en 里含 HTML（如 <em>）的元素用 innerHTML 渲染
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
var TERM_SCRIPT = [
  { txt: '手机 · PocketEnv 终端 · Ubuntu 24.04', cls: 't-dim', wait: 600 },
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

var termTimer = null;
var termPlaying = false;
var termBody = null;
var termStatusEl = null;

function playLine(idx) {
  if (idx >= TERM_SCRIPT.length) {
    termPlaying = false;
    termStatusEl.textContent = '回放完成';
    appendCaret();
    return;
  }
  var step = TERM_SCRIPT[idx];
  var lineEl = document.createElement('div');
  if (step.cmd) {
    lineEl.innerHTML = '<span class="t-prompt">$ </span>';
  }
  var span = document.createElement('span');
  span.className = step.cls || 't-out';
  lineEl.appendChild(span);
  termBody.appendChild(lineEl);
  termBody.scrollTop = termBody.scrollHeight;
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
      }, TERM_SCRIPT[idx].wait || 400);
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
    termStatusEl.textContent = '已暂停';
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

/* ---------- 初始化 ---------- */
document.addEventListener('DOMContentLoaded', function () {
  applyLang(currentLang);
  initReveal();
  var termSection = document.getElementById('term-body');
  if (termSection) {
    if ('IntersectionObserver' in window) {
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
