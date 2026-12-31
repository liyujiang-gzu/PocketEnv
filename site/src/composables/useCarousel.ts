/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the
 * Mulan PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */

/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */

import { useI18n } from './useI18n'

/**
 * 截图轮播：生成圆点导航、支持前后翻页与自动播放，尊重减动效偏好，
 * 悬停/触摸暂停。依赖 `#carousel-track` / `#carousel-dots` 等静态容器。
 */
export function initCarousel(): void {
  const track = document.getElementById('carousel-track')
  if (!track) return
  const cards = track.querySelectorAll<HTMLElement>('.shot')
  if (!cards.length) return
  const dotsBox = document.getElementById('carousel-dots')
  const prevBtn = document.getElementById('carousel-prev') as HTMLButtonElement | null
  const nextBtn = document.getElementById('carousel-next') as HTMLButtonElement | null
  if (!dotsBox || !prevBtn || !nextBtn) return
  const { lang } = useI18n()

  let current = 0
  const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false

  const goTo = (idx: number): void => {
    const target = Math.max(0, Math.min(cards.length - 1, idx))
    const card = cards[target]
    track.scrollTo({
      left: card.offsetLeft - (track.clientWidth - card.offsetWidth) / 2,
      behavior: reduced ? 'auto' : 'smooth',
    })
  }

  // 生成圆点导航
  for (let d = 0; d < cards.length; d++) {
    const dot = document.createElement('button')
    dot.className = 'carousel-dot'
    dot.setAttribute('aria-label', (lang.value === 'en' ? 'Slide ' : '第 ') + (d + 1))
    const idx = d
    dot.addEventListener('click', () => goTo(idx))
    dotsBox.appendChild(dot)
  }
  const dots = dotsBox.querySelectorAll<HTMLButtonElement>('.carousel-dot')

  const refreshCurrent = (): void => {
    const w = track.clientWidth
    const pos = track.scrollLeft
    let best = 0
    let bestDist = Infinity
    for (let i = 0; i < cards.length; i++) {
      const center = cards[i].offsetLeft + cards[i].offsetWidth / 2 - w / 2
      const dist = Math.abs(center - pos)
      if (dist < bestDist) {
        bestDist = dist
        best = i
      }
    }
    current = best
    dots.forEach((dot, k) => dot.setAttribute('aria-current', k === current ? 'true' : 'false'))
    const maxScroll = track.scrollWidth - track.clientWidth
    prevBtn.disabled = pos <= 1
    nextBtn.disabled = pos >= maxScroll - 1
  }

  prevBtn.addEventListener('click', () => goTo(current - 1))
  nextBtn.addEventListener('click', () => goTo(current + 1))
  track.addEventListener('scroll', refreshCurrent, { passive: true })
  window.addEventListener('resize', refreshCurrent)

  // 自动播放：尊重减动效，暂停于 hover / 触摸
  let timer: ReturnType<typeof setInterval> | null = null
  const stopAuto = (): void => {
    if (timer) clearInterval(timer)
    timer = null
  }
  const startAuto = (): void => {
    stopAuto()
    timer = setInterval(() => goTo(current + 1), 4500)
  }
  if (!reduced) {
    startAuto()
    track.addEventListener('mouseenter', stopAuto)
    track.addEventListener('mouseleave', startAuto)
    track.addEventListener('touchstart', stopAuto, { passive: true })
  }

  refreshCurrent()
}
