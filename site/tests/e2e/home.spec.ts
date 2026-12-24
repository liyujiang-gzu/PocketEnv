import { expect, test, type Page } from '@playwright/test'

const pageErrors = new WeakMap<Page, string[]>()

test.beforeEach(async ({ page }) => {
  const errors: string[] = []
  pageErrors.set(page, errors)
  page.on('pageerror', (error) => errors.push(`pageerror: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() === 'error') errors.push(`console: ${message.text()}`)
  })
})

test.afterEach(async ({ page }) => {
  expect(pageErrors.get(page)).toEqual([])
})

test('首页右上角用暗/明主题切换替换下载，且正文下载入口保留', async ({ page }) => {
  await page.goto('/')

  const navActions = page.locator('.nav-actions')
  await expect(navActions.locator('.lang-switch')).toBeVisible()
  await expect(navActions.locator('.theme-switch')).toBeVisible()
  await expect(navActions.locator('.theme-switch button')).toHaveText(['暗', '明'])
  await expect(navActions.locator('a')).toHaveCount(0)

  await expect(page.locator('.hero-cta a').filter({ hasText: '码云下载' })).toBeVisible()
  await expect(page.locator('.hero-cta a').filter({ hasText: 'GitHub 下载' })).toBeVisible()
})

test('主题切换更新页面配色、按钮状态并持久化到刷新后', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'dark' })
  await page.goto('/')

  const html = page.locator('html')
  const darkButton = page.locator('.theme-switch button[data-theme-choice="dark"]')
  const lightButton = page.locator('.theme-switch button[data-theme-choice="light"]')
  const bodyBg = () => page.evaluate(() => getComputedStyle(document.body).backgroundColor)

  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'true')
  await expect(lightButton).toHaveAttribute('aria-pressed', 'false')
  await expect.poll(bodyBg).toBe('rgb(10, 11, 12)')

  await lightButton.click()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(lightButton).toHaveAttribute('aria-pressed', 'true')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'false')
  await expect(page.locator('.nav .logo-on-light')).toBeVisible()
  await expect(page.locator('.nav .logo-on-dark')).toBeHidden()
  await expect.poll(bodyBg).toBe('rgb(244, 250, 251)')
  expect(await page.evaluate(() => localStorage.getItem('pocketenv-theme'))).toBe('light')

  await page.reload()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(lightButton).toHaveAttribute('aria-pressed', 'true')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'false')
  await expect(page.locator('.nav .logo-on-light')).toBeVisible()

  await darkButton.click()
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'true')
  await expect.poll(bodyBg).toBe('rgb(10, 11, 12)')
  expect(await page.evaluate(() => localStorage.getItem('pocketenv-theme'))).toBe('dark')
})

test('无本地偏好时跟随系统主题，手动选择后不再被系统切换覆盖', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'light' })
  await page.goto('/')

  const html = page.locator('html')
  const darkButton = page.locator('.theme-switch button[data-theme-choice="dark"]')
  const lightButton = page.locator('.theme-switch button[data-theme-choice="light"]')

  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(lightButton).toHaveAttribute('aria-pressed', 'true')

  await page.emulateMedia({ colorScheme: 'dark' })
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'true')

  await lightButton.click()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await page.emulateMedia({ colorScheme: 'dark' })
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(lightButton).toHaveAttribute('aria-pressed', 'true')
})

test('?theme= 查询参数优先于本地偏好，保留 WebView 注入语义', async ({ page }) => {
  await page.goto('/?theme=dark')

  const html = page.locator('html')
  const darkButton = page.locator('.theme-switch button[data-theme-choice="dark"]')
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'true')

  await page.evaluate(() => localStorage.setItem('pocketenv-theme', 'light'))
  await page.reload()
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'true')

  await page.goto('/?foo=1&theme=light&bar=2')
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(page.locator('.theme-switch button[data-theme-choice="light"]')).toHaveAttribute('aria-pressed', 'true')
})

test('语言切换与主题切换互不影响；文档页仍遵循 ?theme=', async ({ page }) => {
  await page.goto('/')
  const html = page.locator('html')

  await page.locator('.lang-switch button[data-lang="en"]').click()
  await expect(html).toHaveAttribute('lang', 'en')
  await page.locator('.theme-switch button[data-theme-choice="light"]').click()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await page.locator('.lang-switch button[data-lang="zh"]').click()
  await expect(html).toHaveAttribute('lang', 'zh-CN')
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(page.locator('.theme-switch button[data-theme-choice="light"]')).toHaveAttribute('aria-pressed', 'true')

  await page.goto('/privacy.html?theme=light')
  await expect(html).toHaveAttribute('data-theme', 'light')
})
