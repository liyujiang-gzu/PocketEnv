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

import js from '@eslint/js'
import globals from 'globals'
import pluginVue from 'eslint-plugin-vue'
import tseslint from 'typescript-eslint'

/**
 * 官网前端（site/）ESLint 配置：对标 Gradle 侧 spotless。
 *
 * - 覆盖 ESLint 能解析的源码：ts / vue / mjs（含 scripts、tests、配置文件）；
 * - 版权头校验由本地插件 `license-header` 承担（等价 spotless 的 licenseHeaderFile）；
 * - 未覆盖的样式与入口 HTML 由 `scripts/license-header.mjs` 补齐（npm run lint 一并执行）。
 */

const HEADER = `/*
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
 */`

const licenseHeaderPlugin = {
  rules: {
    'license-header': {
      meta: {
        type: 'layout',
        docs: { description: '要求源文件顶部包含 Mulan PSL v2 版权头' },
        fixable: 'code',
        schema: [],
      },
      create(context) {
        return {
          Program(node) {
            const text = context.sourceCode.getText()
            if (text.includes(HEADER)) return
            context.report({
              node,
              message: '缺少 Mulan PSL v2 版权头（运行 npm run lint:fix 自动补齐）',
              fix(fixer) {
                // shebang 必须位于文件最开头，版权头插在其后
                const shebang = text.match(/^#![^\n]*\n/)
                const offset = shebang ? shebang[0].length : 0
                const prefix = shebang ? '' : ''
                return fixer.insertTextBeforeRange([offset, offset], prefix + HEADER + '\n\n')
              },
            })
          },
        }
      },
    },
  },
}

export default tseslint.config(
  {
    ignores: ['dist/**', 'dist-ssr/**', 'node_modules/**', 'public/**'],
  },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  ...pluginVue.configs['flat/essential'],
  {
    files: ['**/*.vue'],
    languageOptions: {
      parserOptions: { parser: tseslint.parser },
    },
  },
  {
    languageOptions: {
      globals: { ...globals.browser, ...globals.node },
    },
  },
  {
    plugins: { 'license-header': licenseHeaderPlugin },
    rules: { 'license-header/license-header': 'error' },
  },
  {
    rules: {
      '@typescript-eslint/no-explicit-any': 'off',
    },
  },
)
