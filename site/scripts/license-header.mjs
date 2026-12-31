#!/usr/bin/env node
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

/**
 * 未覆盖文件的版权头检查/补齐（对标 Gradle 侧 spotless 的 licenseHeaderFile）：
 * ESLint 无法解析的样式（css）与入口 HTML 由本脚本负责。
 *
 * 用法：
 *   node scripts/license-header.mjs          校验（缺头则失败，退出码 1）
 *   node scripts/license-header.mjs --fix    自动补齐
 */
import { readdirSync, readFileSync, statSync, writeFileSync } from 'node:fs'
import { dirname, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const FIX = process.argv.includes('--fix')

const HEADER_LINES = [
  'Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)',
  'PocketEnv is licensed under Mulan PSL v2.',
  'You can use this software according to the terms and conditions of the Mulan',
  'PSL v2.',
  'You may obtain a copy of Mulan PSL v2 at:',
  '         http://license.coscl.org.cn/MulanPSL2',
  'THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY',
  'KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO',
  'NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.',
  'See the Mulan PSL v2 for more details.',
]

const CSS_HEADER = `/*\n${HEADER_LINES.map((line) => ` * ${line}`).join('\n')}\n */\n\n`
const HTML_HEADER = `<!--\n${HEADER_LINES.map((line) => `  ${line}`).join('\n')}\n-->\n`

const TARGETS = [
  { dir: 'src', exts: ['.css'], header: CSS_HEADER },
  { dir: '.', exts: ['.html'], header: HTML_HEADER },
]

function walk(dir, exts) {
  const result = []
  for (const name of readdirSync(dir)) {
    if (name === 'node_modules' || name === 'dist' || name === 'dist-ssr' || name === 'public') continue
    const full = join(dir, name)
    if (statSync(full).isDirectory()) result.push(...walk(full, exts))
    else if (exts.some((ext) => name.endsWith(ext))) result.push(full)
  }
  return result
}

function applyHeader(file, header) {
  const text = readFileSync(file, 'utf8')
  if (text.includes('Copyright (c) 2026 gzu-liyujiang')) return false
  if (file.endsWith('.html')) {
    // 版权头放在 <!DOCTYPE html> 之后，避免影响文档模式判定
    const doctype = text.match(/^<!DOCTYPE html>\r?\n/i)
    if (!doctype) return false
    writeFileSync(file, text.slice(0, doctype[0].length) + header + text.slice(doctype[0].length), 'utf8')
  } else {
    writeFileSync(file, header + text, 'utf8')
  }
  return true
}

const files = TARGETS.flatMap(({ dir, exts }) => walk(join(ROOT, dir), exts))
const missing = []
for (const file of files) {
  const text = readFileSync(file, 'utf8')
  if (text.includes('Copyright (c) 2026 gzu-liyujiang')) continue
  if (FIX) {
    const target = TARGETS.find(({ exts }) => exts.some((ext) => file.endsWith(ext)))
    if (applyHeader(file, target.header)) console.log(`license-header: 已补齐 ${relative(ROOT, file)}`)
  } else {
    missing.push(relative(ROOT, file))
  }
}

if (!FIX && missing.length > 0) {
  console.error('以下文件缺少 Mulan PSL v2 版权头：')
  for (const file of missing) console.error('  ' + file)
  console.error('运行 npm run lint:fix 自动补齐')
  process.exit(1)
}
console.log(`license-header: 检查完成（${files.length} 个文件）`)
