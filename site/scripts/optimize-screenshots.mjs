#!/usr/bin/env node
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
/**
 * 截图瘦身：缩到 720 宽，压到 150 KB 以内。
 *
 * 文字密集的浅色截图用 JPEG 很难压进 150 KB 又不糊，这类图自动改存 WebP
 * （同样是 720 宽、体积更小、文字更清晰），并删掉同名 JPG。
 *
 * 原图先备份到 tmp/<文件名>.bak；已经是 720 宽且不超限的图跳过，避免二次压缩。
 *
 * 用法：
 *     node scripts/optimize-screenshots.mjs 2a.jpg 2b.jpg   # 指定 screens 下的文件名
 *     node scripts/optimize-screenshots.mjs /path/to/any.png  # 也接受绝对/相对路径
 *     node scripts/optimize-screenshots.mjs                 # 无参：优化 screens 下所有超限图（build 流水线用，幂等）
 *
 * 依赖 @napi-rs/canvas（已在 site/package.json 的 devDependencies）。
 */
import {
  existsSync,
  readdirSync,
  statSync,
  writeFileSync,
  copyFileSync,
  mkdirSync,
  chmodSync,
  unlinkSync,
} from 'node:fs'
import { basename, dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { createCanvas, loadImage } from '@napi-rs/canvas'

const __dirname = dirname(fileURLToPath(import.meta.url))
const SITE_ROOT = resolve(__dirname, '..')
const SHOTS = join(SITE_ROOT, 'public/screens')
const BACKUP_DIR = join(SITE_ROOT, '..', 'tmp')

const TARGET_WIDTH = 680
const LIMIT_BYTES = 150 * 1024
const JPEG_QUALITY = 90
const JPEG_MIN_QUALITY = 75
const WEBP_QUALITY = 80

const kb = (n) => (n / 1024).toFixed(1)

function backup(src) {
  const dst = join(BACKUP_DIR, `${basename(src)}.bak`)
  if (!existsSync(dst)) {
    mkdirSync(BACKUP_DIR, { recursive: true })
    copyFileSync(src, dst)
  }
}

/** 按目标宽度等比缩放到 canvas；不超 720 宽则用原尺寸。白底铺底（JPEG 无 alpha）。 */
function scaled(img) {
  const w = Math.min(img.width, TARGET_WIDTH)
  const h = Math.round((img.height * w) / img.width)
  const c = createCanvas(w, h)
  const ctx = c.getContext('2d')
  ctx.fillStyle = '#fff'
  ctx.fillRect(0, 0, w, h)
  ctx.imageSmoothingEnabled = true
  ctx.imageSmoothingQuality = 'high'
  ctx.drawImage(img, 0, 0, w, h)
  return c
}

/** 尝试用 WebP 保存；keepSource 为真时不删除原文件（原文件本身就是 webp）。 */
async function saveWebp(src, img, keepSource) {
  const c = scaled(img)
  const dst = src.replace(/\.(jpe?g|png)$/i, '.webp')
  let quality = WEBP_QUALITY
  let buf
  for (;;) {
    buf = await c.encode('webp', quality)
    if (buf.length < LIMIT_BYTES || quality <= 60) break
    quality -= 3
  }
  writeFileSync(dst, buf)
  chmodSync(dst, 0o644)
  console.log(`${basename(dst)}: ${c.width}x${c.height} WebP q=${quality} -> ${kb(buf.length)} KB`)
  if (!keepSource && dst !== src) {
    unlinkSync(src)
    console.log(`  已用 WebP 替代 ${basename(src)}（JPEG 无法在 ${JPEG_MIN_QUALITY} 质量内压到 150 KB）`)
  }
}

async function resize(src) {
  const raw = await loadImage(src)
  const size = statSync(src).size
  if (raw.width <= TARGET_WIDTH && size < LIMIT_BYTES) {
    console.log(`${basename(src)}: 已是 ${raw.width}px / ${kb(size)} KB，跳过`)
    return
  }
  if (/\.webp$/i.test(src)) {
    await saveWebp(src, raw, true)
    return
  }

  backup(src)
  const c = scaled(raw)
  let quality = JPEG_QUALITY
  let buf
  for (;;) {
    buf = await c.encode('jpeg', quality)
    if (buf.length < LIMIT_BYTES) {
      writeFileSync(src, buf)
      chmodSync(src, 0o644)
      console.log(`${basename(src)}: ${c.width}x${c.height} JPEG q=${quality} -> ${kb(buf.length)} KB`)
      return
    }
    if (quality <= JPEG_MIN_QUALITY) break
    quality -= 2
  }
  // JPEG 压到这个质量仍超限：换 WebP，文字边缘明显更干净
  await saveWebp(src, c, false)
}

async function pending() {
  const out = []
  for (const name of readdirSync(SHOTS)) {
    if (!/\.(jpe?g|png|webp)$/i.test(name)) continue
    const p = join(SHOTS, name)
    const size = statSync(p).size
    if (size >= LIMIT_BYTES) {
      out.push(p)
      continue
    }
    const im = await loadImage(p)
    if (im.width > TARGET_WIDTH) out.push(p)
  }
  return out
}

async function main() {
  const args = process.argv.slice(2)
  if (args.length === 0) {
    // 无参：直接优化所有超限图（build 流水线用，幂等——已达标图在 resize 内跳过）。
    const todo = await pending()
    if (todo.length === 0) {
      console.log('所有截图都已是 720 宽 / 150 KB 以内')
      return
    }
    for (const p of todo) await resize(p)
    return
  }
  for (const arg of args) {
    const path = existsSync(arg) ? arg : join(SHOTS, arg)
    await resize(path)
  }
}

await main()
