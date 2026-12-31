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
