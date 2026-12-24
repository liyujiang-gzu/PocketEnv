import test from 'node:test'
import assert from 'node:assert/strict'
import { initTheme, restoreTheme, setTheme, useTheme } from '../../src/composables/useTheme.ts'

interface FakeMedia {
  matches: boolean
  listeners: Set<() => void>
  addEventListener: (type: string, cb: () => void) => void
  removeEventListener: (type: string, cb: () => void) => void
  setMatches: (next: boolean) => void
}

interface EnvOptions {
  search?: string
  stored?: string
  systemLight?: boolean
  hasMatchMedia?: boolean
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

  const media: FakeMedia = {
    matches: options.systemLight ?? false,
    listeners: new Set(),
    addEventListener(_type, cb) {
      media.listeners.add(cb)
    },
    removeEventListener(_type, cb) {
      media.listeners.delete(cb)
    },
    setMatches(next) {
      media.matches = next
      for (const cb of [...media.listeners]) cb()
    },
  }

  const windowMock = {
    matchMedia: options.hasMatchMedia === false ? undefined : () => media,
  }

  Object.assign(globalThis, {
    document: documentMock,
    localStorage: localStorageMock,
    location: { search: options.search ?? '' },
    window: windowMock,
  })

  return { attrs, storage, media }
}

void test('initTheme：?theme= 查询参数优先于本地偏好与系统主题', () => {
  const env = setupEnv({ search: '?foo=1&theme=dark&bar=2', stored: 'light', systemLight: true })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'dark')
  assert.equal(useTheme().theme.value, 'dark')
  assert.equal(env.storage.get('pocketenv-theme'), 'light')
  assert.equal(env.media.listeners.size, 0)
})

void test('initTheme：查询参数为 light 时覆盖本地深色偏好', () => {
  const env = setupEnv({ search: '?theme=light', stored: 'dark', systemLight: false })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：非法查询参数被忽略，回退本地偏好', () => {
  const env = setupEnv({ search: '?theme=sepia', stored: 'light', systemLight: false })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：本地偏好优先于系统主题，且不监听系统变化', () => {
  const env = setupEnv({ stored: 'dark', systemLight: true })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'dark')
  assert.equal(useTheme().theme.value, 'dark')
  assert.equal(env.media.listeners.size, 0)
})

void test('initTheme：无本地偏好时跟随系统并响应系统切换', () => {
  const env = setupEnv({ systemLight: false })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'dark')
  assert.equal(useTheme().theme.value, 'dark')

  env.media.setMatches(true)
  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：本地偏好无效时回退系统主题', () => {
  const env = setupEnv({ stored: 'sepia', systemLight: true })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：读取本地偏好失败时回退系统主题', () => {
  const env = setupEnv({ readThrows: true, systemLight: true })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('initTheme：缺少 matchMedia 时保持默认深色', () => {
  const env = setupEnv({ stored: '', hasMatchMedia: false })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), undefined)
  assert.equal(useTheme().theme.value, 'dark')
})

void test('initTheme：重复初始化会移除旧的系统监听', () => {
  const first = setupEnv({ systemLight: false })
  initTheme()
  assert.equal(first.media.listeners.size, 1)

  const second = setupEnv({ systemLight: true })
  initTheme()
  restoreTheme()

  assert.equal(first.media.listeners.size, 0)
  assert.equal(second.media.listeners.size, 1)
  assert.equal(second.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('setTheme：更新 DOM/状态、持久化，并停止跟随系统', () => {
  const env = setupEnv({ systemLight: false })
  initTheme()
  restoreTheme()
  assert.equal(env.media.listeners.size, 1)

  setTheme('light')
  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
  assert.equal(env.storage.get('pocketenv-theme'), 'light')
  assert.equal(env.media.listeners.size, 0)

  env.media.setMatches(false)
  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})

void test('setTheme：未初始化时可直接切换；写入失败仍更新页面', () => {
  const env = setupEnv({ writeThrows: true, systemLight: false })
  setTheme('light')

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
  assert.equal(env.storage.has('pocketenv-theme'), false)
})

void test('restoreTheme：以 initTheme 写入 DOM 的主题为准同步状态', () => {
  const env = setupEnv({ search: '?theme=light', systemLight: false })
  initTheme()
  restoreTheme()

  assert.equal(env.attrs.get('data-theme'), 'light')
  assert.equal(useTheme().theme.value, 'light')
})
