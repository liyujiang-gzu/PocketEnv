import test from 'node:test'
import assert from 'node:assert/strict'
import { categories, products, dimensions } from '../../src/data/compare.ts'

const NAMES_ZH = products.map(p => p.zh)

void test('对比数据：21 个产品、6 个类别', () => {
  assert.equal(products.length, 21)
  assert.equal(categories.length, 6)
})

void test('对比数据：产品 key 唯一、含 PocketEnv、不含 1Panel/宝塔', () => {
  const keys = products.map(p => p.key)
  assert.equal(new Set(keys).size, keys.length)
  assert.ok(products.some(p => p.key === 'pocketenv'))
  assert.ok(!NAMES_ZH.includes('1Panel'))
  assert.ok(!NAMES_ZH.some(n => n.includes('宝塔')))
})

void test('对比数据：用户点名产品都在', () => {
  for (const name of ['DSHA', 'MobileHarness', 'Termux', 'FlyEnv']) {
    assert.ok(NAMES_ZH.some(n => n.includes(name)), `缺 ${name}`)
  }
})

void test('对比数据：每个类别至少一个产品', () => {
  for (const c of categories) {
    assert.ok(products.some(p => p.category === c.key), `类别 ${c.zh} 无产品`)
  }
})

void test('对比数据：产品/类别/维度/单元格均含中英文', () => {
  for (const p of products) assert.ok(p.zh && p.en)
  for (const c of categories) assert.ok(c.zh && c.en)
  for (const d of dimensions) {
    assert.ok(d.zh && d.en)
    for (const p of products) {
      const cell = d.cells[p.key]
      assert.ok(cell, `维度 ${d.zh} 缺产品 ${p.zh}`)
      assert.ok(cell.zh && cell.en, `维度 ${d.zh}·${p.zh} 缺中英`)
    }
  }
})
