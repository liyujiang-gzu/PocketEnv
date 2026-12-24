import { useI18n } from './useI18n'

interface TermStep {
  txt: string
  cls?: string
  cmd?: boolean
  wait: number
}

const TERM_SCRIPT_ZH: TermStep[] = [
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
  { txt: '> 编辑 → 测试 → 构建，全部在手机完成。', cls: 't-accent', wait: 300 },
]

const TERM_SCRIPT_EN: TermStep[] = [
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
  { txt: '> Edit → test → build, all done on the phone.', cls: 't-accent', wait: 300 },
]

/**
 * 终端打字机回放：尊重系统「减少动态效果」偏好，跳过自动播放改直接渲染完成态。
 * 依赖 `#term-body` / `#term-status` / `#term-toggle` 静态容器。
 */
export function initTerminal(): void {
  const { lang } = useI18n()
  const termBody = document.getElementById('term-body')
  const termStatusEl = document.getElementById('term-status')
  const toggleBtn = document.getElementById('term-toggle')
  if (!termBody || !termStatusEl) return

  const script = (): TermStep[] => (lang.value === 'en' ? TERM_SCRIPT_EN : TERM_SCRIPT_ZH)
  let timer: ReturnType<typeof setTimeout> | null = null
  let playing = false

  const buildLine = (step: TermStep): HTMLElement => {
    const lineEl = document.createElement('div')
    if (step.cmd) {
      lineEl.innerHTML = '<span class="t-prompt">$ </span>'
    }
    const span = document.createElement('span')
    span.className = step.cls || 't-out'
    lineEl.appendChild(span)
    termBody.appendChild(lineEl)
    termBody.scrollTop = termBody.scrollHeight
    return span
  }

  const appendCaret = (): void => {
    const caret = document.createElement('span')
    caret.className = 't-caret'
    termBody.appendChild(caret)
    termBody.scrollTop = termBody.scrollHeight
  }

  const playLine = (idx: number): void => {
    if (idx >= script().length) {
      playing = false
      termStatusEl.textContent = lang.value === 'en' ? 'Replay complete' : '回放完成'
      appendCaret()
      return
    }
    const step = script()[idx]
    const span = buildLine(step)
    let i = 0
    const typeStep = (): void => {
      if (!playing) return
      i++
      span.textContent = step.txt.slice(0, i)
      termBody.scrollTop = termBody.scrollHeight
      if (i < step.txt.length) {
        timer = setTimeout(typeStep, 18)
      } else {
        timer = setTimeout(() => playLine(idx + 1), script()[idx].wait || 400)
      }
    }
    typeStep()
  }

  const clearTimer = (): void => {
    if (timer) clearTimeout(timer)
    timer = null
  }

  const startPlayback = (): void => {
    termBody.innerHTML = ''
    playing = true
    clearTimer()
    playLine(0)
  }

  const togglePlayback = (): void => {
    if (playing) {
      playing = false
      clearTimer()
      termStatusEl.textContent = lang.value === 'en' ? 'Paused' : '已暂停'
    } else {
      startPlayback()
    }
  }

  const renderStaticTerminal = (): void => {
    playing = false
    clearTimer()
    termBody.innerHTML = ''
    for (const step of script()) {
      const span = buildLine(step)
      span.textContent = step.txt
    }
    termBody.scrollTop = termBody.scrollHeight
    termStatusEl.textContent = lang.value === 'en' ? 'Replay complete' : '回放完成'
  }

  toggleBtn?.addEventListener('click', togglePlayback)

  const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
  if (reduced) {
    renderStaticTerminal()
  } else if ('IntersectionObserver' in window) {
    const io = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting) {
          startPlayback()
          io.disconnect()
        }
      },
      { threshold: 0.4 },
    )
    io.observe(termBody)
  } else {
    startPlayback()
  }
}
