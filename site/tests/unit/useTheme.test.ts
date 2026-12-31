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
import { initTheme, restoreTheme, setTheme, useTheme } from '../../src/composables/useTheme.ts'

interface EnvOptions {
  search?: string
  stored?: string
  readThrows?: boolean
  writeThrows?: boolean
}

function setupEnv(options: EnvOptions) {
  const attrs = new Map<string, string>()
  const storage = new Map<string, string>()
  if (options.stored !== undefined) storage.set('pocketenv-theme', options.stored)

  const documentMock = {
    documentElement: {
      setAttribute(name: string, value: string) {
        attrs.set(name, value)
      },
      getAttribute(name: string) {
        return attrs.get(name) ?? null
      },
    },
  }

  const localStorageMock = {
    getItem(key: string) {
      if (options.readThrows) throw new Error('读取被拒绝')
      return storage.get(key) ?? null
    },
    setItem(key: string, value: string) {
      if (options.writeThrows) throw new Error('写入被拒绝')
      storage.set(key, value)
    },
  }

  Object.assign(globalThis, {
    document: documentMock,
    localStorage: localStorageMock,
    location: { search: options.search ?? '' },
  })

  return { attrs, storage }
}

void test('initTheme：?theme= 查询参数优先于本地偏好', () => {
  const env = setupEnv({ search: '?foo=1&theme=dark&bar=2', stored: 'light' })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'dark')
  assert.equal(useTheme().theme.value, 'dark')
  assert.equal(env.storage.get('pocketenv-theme'), 'light')
})

void test('initTheme：查询参数为 light 时覆盖本地深色偏好', () => {
  const env = setupEnv({ search: '?theme=light', stored: 'dark' })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：非法查询参数被忽略，回退本地偏好', () => {
  const env = setupEnv({ search: '?theme=sepia', stored: 'light' })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：本地偏好优先于默认浅色', () => {
  const env = setupEnv({ stored: 'dark' })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'dark')
  assert.equal(useTheme().theme.value, 'dark')
})

void test('initTheme：无本地偏好时默认浅色', () => {
  const env = setupEnv({})
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：本地偏好无效时回退默认浅色', () => {
  const env = setupEnv({ stored: 'sepia' })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：读取本地偏好失败时回退默认浅色', () => {
  const env = setupEnv({ readThrows: true })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('手动选择主题后持久化', () => {
  const env = setupEnv({})
  setTheme('dark')

  assert.equal(env.attrs.get('data-theme'), 'dark')
  assert.equal(useTheme().theme.value, 'dark')
  assert.equal(env.storage.get('pocketenv-theme'), 'dark')
})

void test('写入本地偏好失败时仍完成主题切换与页面更新', () => {
  const env = setupEnv({ writeThrows: true })
  setTheme('light')

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
  assert.equal(env.storage.has('pocketenv-theme'), false)
})

void test('客户端挂载后，主题切换状态同步页面实际生效主题', () => {
  const env = setupEnv({ search: '?theme=light' })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('客户端挂载后，非深色一律视为默认浅色', () => {
  const env = setupEnv({ stored: 'dark' })
  initTheme()
  restoreTheme()
  assert.equal(useTheme().theme.value, 'dark')

  env.attrs.set('data-theme', 'light')
  restoreTheme()
  assert.equal(useTheme().theme.value, 'light')
})
