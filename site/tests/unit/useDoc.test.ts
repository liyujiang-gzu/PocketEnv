import test from 'node:test'
import assert from 'node:assert/strict'
import { isAppEmbedded } from '../../src/composables/useDoc.ts'

function withSearch(search: string, run: () => void): void {
  const previous = globalThis.location
  Object.assign(globalThis, { location: { search } })
  try {
    run()
  } finally {
    Object.assign(globalThis, { location: previous })
  }
}

void test('isAppEmbedded：app=1 与 embed=1 均视为应用内嵌', () => {
  withSearch('?app=1', () => assert.equal(isAppEmbedded(), true))
  withSearch('?embed=1', () => assert.equal(isAppEmbedded(), true))
  withSearch('?app=1&embed=1', () => assert.equal(isAppEmbedded(), true))
})

void test('isAppEmbedded：参数缺失、值不为 1 或仅在路径中出现时返回 false', () => {
  withSearch('', () => assert.equal(isAppEmbedded(), false))
  withSearch('?app=0&embed=0', () => assert.equal(isAppEmbedded(), false))
  withSearch('?foo=app=1', () => assert.equal(isAppEmbedded(), false))
  withSearch('?foo=embed=1', () => assert.equal(isAppEmbedded(), false))
})
