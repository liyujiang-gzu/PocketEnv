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

import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const siteRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const indexHtml = readFileSync(resolve(siteRoot, 'dist/index.html'), 'utf8')
const proHtml = readFileSync(resolve(siteRoot, 'dist/professional.html'), 'utf8')
const desktopHtml = readFileSync(resolve(siteRoot, 'dist/desktop.html'), 'utf8')
const privacyHtml = readFileSync(resolve(siteRoot, 'dist/privacy.html'), 'utf8')
const agreementHtml = readFileSync(resolve(siteRoot, 'dist/agreement.html'), 'utf8')
const compareHtml = readFileSync(resolve(siteRoot, 'dist/compare.html'), 'utf8')

function distFile(rel: string): string {
  return resolve(siteRoot, 'dist', rel)
}

function extractNavActions(html: string): string {
  const start = html.indexOf('<div class="nav-actions">')
  assert.notEqual(start, -1, 'dist/index.html 缺少 .nav-actions')
  const end = html.indexOf('</header>', start)
  assert.notEqual(end, -1, 'dist/index.html 导航缺少闭合标签')
  return html.slice(start, end)
}

void test('各 HTML 入口禁用浏览器缓存', () => {
  for (const html of [indexHtml, proHtml, desktopHtml, privacyHtml, agreementHtml, compareHtml]) {
    assert.match(html, /<meta http-equiv="Cache-Control" content="no-cache, no-store, must-revalidate">/)
    assert.match(html, /<meta http-equiv="Pragma" content="no-cache">/)
    assert.match(html, /<meta http-equiv="Expires" content="0">/)
  }
})

void test('首页顶部导航操作区由语言与主题偏好切换构成', () => {
  const nav = extractNavActions(indexHtml)

  assert.match(nav, /class="lang-switch"/)
  assert.match(nav, /class="theme-switch"/)
  assert.doesNotMatch(nav, /<a\b/)
  const groups = nav.match(/class="(?:lang-switch|theme-switch)"/g) ?? []
  assert.equal(groups.length, 2)

  const langButton = nav.match(/<button[^>]*data-lang-active="zh"[^>]*>/)
  const themeButton = nav.match(/<button[^>]*data-theme-active="light"[^>]*>/)
  assert.ok(langButton, '缺少语言切换按钮')
  assert.ok(themeButton, '缺少主题切换按钮')
  assert.match(langButton[0], /aria-label="切换语言"/)
  assert.match(themeButton[0], /aria-label="切换主题"/)
  assert.match(nav, /<svg/)
})

void test('首页默认渲染中文产品介绍与下载入口', () => {
  assert.match(indexHtml, /Gitee 下载/)
  assert.match(indexHtml, /GitHub 下载/)
  assert.match(indexHtml, /手机上的<em>全链路智能体开发环境<\/em>/)
})

void test('站点产物包含品牌 logo、官网截图与海报资源', () => {
  const resources = [
    'logo.svg',
    'screens/1.jpg',
    'posters/poster-square.jpg',
    'posters/poster-community.jpg',
  ]
  for (const rel of resources) {
    assert.ok(existsSync(distFile(rel)), `缺少产物资源 ${rel}`)
  }
})

void test('专业版页独立提供介绍、对比与下载引导', () => {
  assert.match(proHtml, /专业版/)
  assert.match(proHtml, /人工审查台/)
  assert.match(proHtml, /GitHub 加速/)
  assert.match(proHtml, /-pro\.apk/)
  assert.match(proHtml, /无广告/)
  assert.match(proHtml, /不设付费墙/)
  assert.match(proHtml, /为什么不开源/)
  assert.match(proHtml, /激活码/)
  assert.match(proHtml, /releases/)
})

void test('桌面版页展示规划中提示、产品副标题与返回官网入口', () => {
  assert.match(desktopHtml, /规划中，敬请期待/)
  assert.match(desktopHtml, /PADE（Portable Agentic Development Environment，派堤）——只管派活，固若金堤。/)
  assert.match(desktopHtml, /href="index\.html"/)
  assert.match(desktopHtml, /class="brand-name"/)
})

void test('首页导航与页脚提供专业版入口并承诺无广告', () => {
  assert.match(indexHtml, /href="\/professional\.html"/)
  assert.match(indexHtml, /无广告/)
})

void test('隐私政策与用户服务协议产物保留正文章节', () => {
  assert.match(privacyHtml, /收集范围/)
  assert.match(privacyHtml, /撤回同意/)
  assert.match(agreementHtml, /源码许可协议/)
  assert.match(agreementHtml, /用户服务协议/)
})

void test('文档页顶部品牌与首页一致（竖排双语）', () => {
  for (const html of [privacyHtml, agreementHtml]) {
    assert.match(html, /class="brand-name"/)
    assert.match(html, />口袋环境</)
    assert.match(html, />PocketEnv</)
  }
})

void test('产物样式包含暗/明主题且 logo 不再按主题切换', () => {
  const cssHref = indexHtml.match(/<link[^>]*rel="stylesheet"[^>]*href="([^"]+)"/)?.[1]
  assert.ok(cssHref, '首页产物缺少样式表引用')
  const siteCss = readFileSync(distFile(cssHref.replace(/^\//, '')), 'utf8')

  assert.match(siteCss, /\.theme-switch/)
  assert.match(siteCss, /\.lang-switch,\.theme-switch/)
  assert.doesNotMatch(siteCss, /logo-on-(?:light|dark)/)
  assert.match(indexHtml, /<link rel="icon" type="image\/svg\+xml" href="\/logo\.svg">/)
  assert.doesNotMatch(indexHtml, /logo\/logo\.svg|logo-inverse\.svg/)
})

void test('对比页展示核心差异化与相对竞品优势', () => {
  assert.match(compareHtml, /核心差异化/)
  assert.match(compareHtml, /相对竞品优势/)
  assert.match(compareHtml, /不做手机自动化/)
  assert.match(compareHtml, /rootfs 不预装进包/)
  assert.match(compareHtml, /国内网络优化/)
  assert.match(compareHtml, /Web（Vue 3 \/ TypeScript）与 Android（Kotlin）开发均为一等公民/)
  assert.doesNotMatch(compareHtml, /远程云端开发|开发容器|20 款同类产品|官方未披露的单元格/)
  assert.doesNotMatch(compareHtml, /class="compare"/)
  assert.doesNotMatch(compareHtml, /横向滑动/)
  assert.doesNotMatch(compareHtml, /1Panel|宝塔|Dev Containers|Devbox|DevPod|GitHub Codespaces|code-server|Termius|FlyEnv/)
})

void test('导航与页脚提供对比入口', () => {
  for (const html of [indexHtml, compareHtml]) {
    assert.match(html, /href="\/compare\.html"/)
  }
  assert.match(indexHtml, /对比/)
})
