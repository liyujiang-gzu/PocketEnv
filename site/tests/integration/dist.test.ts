import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const siteRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const indexHtml = readFileSync(resolve(siteRoot, 'dist/index.html'), 'utf8')

function extractNavActions(html: string): string {
  const start = html.indexOf('<div class="nav-actions">')
  assert.notEqual(start, -1, 'dist/index.html 缺少 .nav-actions')
  const end = html.indexOf('</header>', start)
  assert.notEqual(end, -1, 'dist/index.html 导航缺少闭合标签')
  return html.slice(start, end)
}

void test('SSG 首页导航：主题切换替换下载，语言切换保留', () => {
  const nav = extractNavActions(indexHtml)

  assert.match(nav, /class="lang-switch"/)
  assert.match(nav, /class="theme-switch"[^>]*aria-label="主题"/)
  assert.doesNotMatch(nav, /releases/)
  assert.doesNotMatch(nav, />\s*下载\s*</)

  const darkButton = nav.match(/<button[^>]*data-theme-choice="dark"[^>]*>/)
  const lightButton = nav.match(/<button[^>]*data-theme-choice="light"[^>]*>/)
  assert.ok(darkButton, '缺少暗色主题按钮')
  assert.ok(lightButton, '缺少明亮主题按钮')
  assert.match(darkButton[0], /aria-pressed="true"/)
  assert.match(lightButton[0], /aria-pressed="false"/)
  assert.match(nav, />\s*暗\s*<\/button>/)
  assert.match(nav, />\s*明\s*<\/button>/)
})

void test('SSG 首页正文仍保留下载入口与中英文内容', () => {
  assert.match(indexHtml, /码云下载/)
  assert.match(indexHtml, /GitHub 下载/)
  assert.match(indexHtml, /手机上<em>完整的智能体开发环境<\/em>/)
})
