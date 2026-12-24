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

test('首页主题切换核心链路：替换下载、切换持久化、语言兼容', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'dark' })
  await page.goto('/')

  const navActions = page.locator('.nav-actions')
  await expect(navActions.locator('.lang-switch')).toBeVisible()
  await expect(navActions.locator('.theme-switch')).toBeVisible()
  await expect(navActions.locator('.theme-switch button')).toHaveText(['暗', '明'])
  await expect(navActions.locator('a')).toHaveCount(0)

  const html = page.locator('html')
  const darkButton = page.locator('.theme-switch button[data-theme-choice="dark"]')
  const lightButton = page.locator('.theme-switch button[data-theme-choice="light"]')
  const bodyBg = () => page.evaluate(() => getComputedStyle(document.body).backgroundColor)

  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'true')
  await expect.poll(bodyBg).toBe('rgb(10, 11, 12)')

  await lightButton.click()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(lightButton).toHaveAttribute('aria-pressed', 'true')
  await expect(page.locator('.nav .logo-on-light')).toBeVisible()
  await expect.poll(bodyBg).toBe('rgb(244, 250, 251)')
  expect(await page.evaluate(() => localStorage.getItem('pocketenv-theme'))).toBe('light')

  await page.reload()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(lightButton).toHaveAttribute('aria-pressed', 'true')

  await darkButton.click()
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(darkButton).toHaveAttribute('aria-pressed', 'true')
  expect(await page.evaluate(() => localStorage.getItem('pocketenv-theme'))).toBe('dark')

  await page.locator('.lang-switch button[data-lang="en"]').click()
  await expect(html).toHaveAttribute('lang', 'en')
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await page.locator('.lang-switch button[data-lang="zh"]').click()
  await expect(html).toHaveAttribute('lang', 'zh-CN')
  await expect(html).toHaveAttribute('data-theme', 'dark')
})

test('?theme= 查询参数优先于本地偏好，首页与文档页均生效', async ({ page }) => {
  const html = page.locator('html')

  await page.goto('/?theme=dark')
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(page.locator('.theme-switch button[data-theme-choice="dark"]')).toHaveAttribute('aria-pressed', 'true')

  await page.evaluate(() => localStorage.setItem('pocketenv-theme', 'light'))
  await page.reload()
  await expect(html).toHaveAttribute('data-theme', 'dark')

  await page.evaluate(() => localStorage.setItem('pocketenv-theme', 'dark'))
  await page.goto('/privacy.html?foo=1&theme=light&bar=2')
  await expect(html).toHaveAttribute('data-theme', 'light')
})
