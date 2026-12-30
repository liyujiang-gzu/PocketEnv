import { test, expect } from '@playwright/test'

const DESKTOP = { viewport: { width: 1440, height: 900 } }
const MOBILE = { viewport: { width: 390, height: 844 } }

for (const [label, cfg] of [['桌面', DESKTOP], ['手机', MOBILE]] as const) {
  test(`对比页在${label}视口展示核心差异化卡片与对比入口`, async ({ page }) => {
    await page.setViewportSize(cfg.viewport)
    await page.goto('/compare.html')
    // 导航对比入口可见
    await expect(page.getByRole('link', { name: /对比/ }).first()).toBeVisible()
    // 核心差异化卡片网格
    await expect(page.locator('.compare-section')).toBeVisible()
    await expect(page.locator('.diff-grid .diff-card').first()).toBeVisible()
    // 相对竞品优势卡片
    await expect(page.locator('.adv-grid .adv-card').first()).toBeVisible()
    // 怎么选卡片
    await expect(page.locator('.picks-grid .pick-card').first()).toBeVisible()
  })
}
