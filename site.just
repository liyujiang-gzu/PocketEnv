# 官网模块（site/）：Vite + Vue 3 + SSG。
# 在仓库根执行：just site::<配方>；不带配方（just site）列出本模块配方。

set shell := ["bash", "-cu"]

# 列出官网侧配方（默认）
default:
    @just --justfile {{source_file()}} --list

# 安装前端依赖
install:
    cd site && npm install

# 开发服务器
dev:
    cd site && npm run dev

# 构建：海报 + 截图优化 + SSG 预渲染（产物 site/dist）
build: install
    cd site && npm run build

# 单测 + 集成测试（集成测试会先构建）
test: install
    cd site && npm run test

# 单测覆盖率（主题逻辑 100% 门禁）
coverage:
    cd site && npm run test:coverage

# E2E（Playwright，首次自动装 Chromium）
e2e: install
    cd site && npx playwright install chromium && npm run test:e2e

# 类型检查
typecheck: install
    cd site && npm run typecheck

# 预览构建产物
preview:
    cd site && npm run preview

# 清理构建产物
clean:
    rm -rf site/dist site/dist-ssr
