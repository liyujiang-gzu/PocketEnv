import { test, expect } from '@playwright/test'

const DESKTOP = { viewport: { width: 1440, height: 900 } }
const MOBILE = { viewport: { width: 390, height: 844 } }

for (const [label, cfg] of [['桌面', DESKTOP], ['手机', MOBILE]] as const) {
  test(`对比页在${label}视口可横向滚动且 PocketEnv 列可见`, async ({ page }) => {
    await page.setViewportSize(cfg.viewport)
    await page.goto('/compare.html')
    const table = page.locator('.compare-scroll')
    await expect(table).toBeVisible()
    await expect(table).toHaveCSS('overflow-x', 'auto')
    await expect(page.locator('.compare th.me, .compare td.me').first()).toBeVisible()
    await expect(page.locator('.compare-scroll thead th:first-child').first()).toHaveCSS('position', 'sticky')
    await expect(page.getByRole('link', { name: /对比/ }).first()).toBeVisible()
  })
}
