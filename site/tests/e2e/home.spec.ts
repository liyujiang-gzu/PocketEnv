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

test('首页支持暗/明主题切换，偏好跨刷新保持且不影响语言切换', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'dark' })
  await page.goto('/')

  const navActions = page.locator('.nav-actions')
  await expect(navActions.locator('.lang-switch')).toBeVisible()
  await expect(navActions.locator('.theme-switch')).toBeVisible()

  const html = page.locator('html')
  const themeButton = page.locator('.theme-switch')
  const langButton = page.locator('.lang-switch')
  const bodyBg = () => page.evaluate(() => getComputedStyle(document.body).backgroundColor)

  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(themeButton).toHaveAttribute('data-theme-active', 'dark')
  await expect.poll(bodyBg).toBe('rgb(10, 11, 12)')

  await themeButton.click()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(themeButton).toHaveAttribute('data-theme-active', 'light')
  await expect(page.locator('.nav .brand img[src="/logo.svg"]')).toBeVisible()
  await expect.poll(bodyBg).toBe('rgb(244, 250, 251)')
  expect(await page.evaluate(() => localStorage.getItem('pocketenv-theme'))).toBe('light')

  await page.reload()
  await expect(html).toHaveAttribute('data-theme', 'light')
  await expect(themeButton).toHaveAttribute('data-theme-active', 'light')

  await themeButton.click()
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(themeButton).toHaveAttribute('data-theme-active', 'dark')
  expect(await page.evaluate(() => localStorage.getItem('pocketenv-theme'))).toBe('dark')

  await expect(langButton).toHaveAttribute('data-lang-active', 'zh')
  await langButton.click()
  await expect(page.locator('.lang-menu')).toBeVisible()
  await expect(page.locator('.lang-menu-item[data-lang="zh"]')).toHaveAttribute('aria-checked', 'true')

  await page.locator('.hero').click()
  await expect(page.locator('.lang-menu')).toBeHidden()

  await langButton.click()
  await page.locator('.lang-menu-item[data-lang="en"]').click()
  await expect(html).toHaveAttribute('lang', 'en')
  await expect(langButton).toHaveAttribute('data-lang-active', 'en')
  await expect(page.locator('.lang-menu')).toBeHidden()
  await expect(html).toHaveAttribute('data-theme', 'dark')

  await langButton.click()
  await page.locator('.lang-menu-item[data-lang="zh"]').click()
  await expect(html).toHaveAttribute('lang', 'zh-CN')
  await expect(langButton).toHaveAttribute('data-lang-active', 'zh')
  await expect(html).toHaveAttribute('data-theme', 'dark')
})

test('URL 的 ?theme= 参数优先于本地主题偏好，在首页与文档页一致生效', async ({ page }) => {
  const html = page.locator('html')
  const themeButton = page.locator('.theme-switch')

  await page.goto('/?theme=dark')
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(themeButton).toHaveAttribute('data-theme-active', 'dark')

  await page.evaluate(() => localStorage.setItem('pocketenv-theme', 'light'))
  await page.reload()
  await expect(html).toHaveAttribute('data-theme', 'dark')
  await expect(themeButton).toHaveAttribute('data-theme-active', 'dark')

  await page.evaluate(() => localStorage.setItem('pocketenv-theme', 'dark'))
  await page.goto('/privacy.html?foo=1&theme=light&bar=2')
  await expect(html).toHaveAttribute('data-theme', 'light')
})
