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

import { readFileSync, writeFileSync, existsSync } from 'node:fs'
import { resolve, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

/**
 * SSG（Static Site Generation，静态站点生成）注入：vite build 产出客户端包后，
 * 本脚本用 @vue/server-renderer 把各页面组件渲染成静态正文，注入到产物 HTML
 * 的 <div id="app">，保证部署的静态页含正文。
 * 依赖 `vite build --ssr src/ssg-entry.ts --outDir dist-ssr` 产出的 SSR bundle。
 */
const __dirname = dirname(fileURLToPath(import.meta.url))
const root = resolve(__dirname, '..')

const entry = await import(resolve(root, 'dist-ssr/ssg-entry.js'))

const pages = [
  { file: 'index.html', page: 'home' },
  { file: 'professional.html', page: 'professional' },
  { file: 'desktop.html', page: 'desktop' },
  { file: 'privacy.html', page: 'privacy' },
  { file: 'agreement.html', page: 'agreement' },
  { file: 'compare.html', page: 'compare' },
]

for (const { file, page } of pages) {
  const path = resolve(root, 'dist', file)
  if (!existsSync(path)) throw new Error(`产物缺失: ${path}`)
  const html = readFileSync(path, 'utf-8')
  const body = await entry.renderPage(page)
  const out = html.replace('<div id="app"></div>', `<div id="app">${body}</div>`)
  if (out === html) throw new Error(`未能注入 SSG 正文: ${file}`)
  writeFileSync(path, out)
  console.log(`ssg: injected ${file} (${body.length} chars)`)
}
