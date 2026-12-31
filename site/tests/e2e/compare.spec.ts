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
