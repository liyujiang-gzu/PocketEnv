<script setup lang="ts">
import { onMounted } from 'vue'
import SiteFooter from '../components/SiteFooter.vue'
import SiteNav from '../components/SiteNav.vue'
import { categories, products, dimensions } from '../data/compare.ts'
import { restoreLang } from '../composables/useI18n'
import { restoreTheme } from '../composables/useTheme'
import { initReveal } from '../composables/useReveal'

// 正文由 SSG 预渲染为静态 HTML；Vue 仅接管语言/主题/滚动显现等交互。
onMounted(() => {
  restoreLang()
  restoreTheme()
  initReveal()
})

// PocketEnv 列（本产品）标识：高亮 + 「本产品」标签。
const ME_KEY = 'pocketenv'

/** 产品列头：PocketEnv 高亮并附本产品标记。 */
function isMe(key: string): boolean {
  return key === ME_KEY
}

/** 「怎么选」场景条目。 */
const picks: Array<{ need: { zh: string; en: string }; pick: { zh: string; en: string } }> = [
  { need: { zh: '装一个 APK 就开干，要完整智能体环境', en: 'One APK and you are coding, want a full agent environment' }, pick: { zh: 'PocketEnv', en: 'PocketEnv' } },
  { need: { zh: '只要 DeepSeek Harness，且要完全离线', en: 'Only DeepSeek Harness, and fully offline' }, pick: { zh: 'DSHA', en: 'DSHA' } },
  { need: { zh: '只要智能体三件套，且要轻', en: 'Just the agent trio, and lightweight' }, pick: { zh: 'MobileHarness', en: 'MobileHarness' } },
  { need: { zh: '要最大自由度，什么都自己装', en: 'Maximum freedom, install everything yourself' }, pick: { zh: 'Termux+proot-distro', en: 'Termux+proot-distro' } },
  { need: { zh: '编辑器优先，终端只做补充', en: 'Editor first, terminal as a bonus' }, pick: { zh: 'Acode', en: 'Acode' } },
  { need: { zh: '只想跑一个发行版，偶尔要桌面', en: 'Just run a distro, occasional desktop' }, pick: { zh: 'Andronix / UserLAnd', en: 'Andronix / UserLAnd' } },
  { need: { zh: '要连已有的电脑或云端环境', en: 'Reuse an existing PC or cloud environment' }, pick: { zh: 'Codespaces / code-server', en: 'Codespaces / code-server' } },
  { need: { zh: '要在手机上构建 Android APK', en: 'Build Android APKs on the phone' }, pick: { zh: 'AIDE+', en: 'AIDE+' } },
  { need: { zh: '主要在电脑上做本地开发', en: 'Develop locally on a desktop' }, pick: { zh: 'FlyEnv', en: 'FlyEnv' } },
  { need: { zh: '要容器化、可复现的开发环境', en: 'Want containerized, reproducible envs' }, pick: { zh: 'Dev Containers / Devbox / DevPod', en: 'Dev Containers / Devbox / DevPod' } },
]

/** 来源：官方仓库/文档/商店页（仅列已核实的链接，存疑者不臆测链接）。 */
const sources: Array<{ name: string; href?: string }> = [
  { name: 'PocketEnv', href: 'https://github.com/liyujiang-gzu/PocketEnv' },
  { name: 'DSHA' },
  { name: 'MobileHarness' },
  { name: 'OpenCode Mobile' },
  { name: 'AntiGem' },
  { name: 'Buddy' },
  { name: 'cl0udly' },
  { name: 'Horus' },
  { name: 'Termux', href: 'https://github.com/termux/termux-app' },
  { name: 'Andronix', href: 'https://andronix.app' },
  { name: 'UserLAnd', href: 'https://github.com/CypherpunkArmory/UserLAnd' },
  { name: 'Acode', href: 'https://github.com/deadlyjack/Acode' },
  { name: 'AIDE+' },
  { name: 'Spck Editor' },
  { name: 'Github Codespaces', href: 'https://github.com/features/codespaces' },
  { name: 'code-server', href: 'https://github.com/coder/code-server' },
  { name: 'Termius/Blink Shell', href: 'https://termius.com' },
  { name: 'FlyEnv' },
  { name: 'Dev Containers', href: 'https://containers.dev' },
  { name: 'Devbox', href: 'https://github.com/jetify-com/devbox' },
  { name: 'DevPod', href: 'https://github.com/loft-sh/devpod' },
]
</script>

<template>
  <!-- 顶部导航 -->
  <SiteNav active="compare" />

  <!-- 首屏 -->
  <section class="hero">
    <div class="wrap">
      <div class="hero-copy">
        <p class="eyebrow" data-zh="横向对比" data-en="Side-by-side">横向对比</p>
        <h1 data-zh="同样想跑智能体，手机上有哪些选择" data-en="Want to run agents? What phones actually offer">同样想跑智能体，手机上有哪些选择</h1>
        <p class="hero-lede" data-zh="PocketEnv 是免 root 的完整 Ubuntu + 10 个智能体 + 数据库 + Git 审查 + SSH，装包约 3MB、rootfs 按需下载。这里把它与 20 款同类产品放在同一张表里，按形态分 6 类，逐个维度诚实对比。" data-en="PocketEnv is a root-free, complete Ubuntu with 10 agents, a database, Git review and SSH — a ~3MB APK with the rootfs downloaded on demand. Here it sits on one table with 20 peers, grouped into 6 form factors, compared honestly dimension by dimension.">PocketEnv 是免 root 的完整 Ubuntu + 10 个智能体 + 数据库 + Git 审查 + SSH，装包约 3MB、rootfs 按需下载。这里把它与 20 款同类产品放在同一张表里，按形态分 6 类，逐个维度诚实对比。</p>
        <div class="hero-cta">
          <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="Gitee 下载" data-en="Get it on Gitee">Gitee 下载</span>
          </a>
          <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="Github 下载" data-en="Get it on Github">Github 下载</span>
          </a>
        </div>
      </div>
    </div>
  </section>

  <!-- 分组对比表 -->
  <section class="compare-section">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="分组对比表" data-en="Comparison table">分组对比表</p>
        <h2 data-zh="21 款产品 · 6 类形态 · 22 个维度" data-en="21 products · 6 form factors · 22 dimensions">21 款产品 · 6 类形态 · 22 个维度</h2>
        <p data-zh="行是维度、列是产品。PocketEnv 列高亮；表宽超出屏幕时可左右滑动，维度名一列会吸附在左侧不动。官方未披露的格子用「—」表示，不臆测。" data-en="Rows are dimensions, columns are products. The PocketEnv column is highlighted; when the table is wider than the screen it scrolls sideways while the dimension column stays pinned. Cells the vendor does not disclose are shown as “—” rather than guessed.">行是维度、列是产品。PocketEnv 列高亮；表宽超出屏幕时可左右滑动，维度名一列会吸附在左侧不动。官方未披露的格子用「—」表示，不臆测。</p>
      </div>

      <p class="compare-hint" data-zh="← 横向滑动查看全部产品 →" data-en="← swipe to see all products →">← 横向滑动查看全部产品 →</p>

      <div class="compare-scroll" aria-label="对比表可横向滚动" tabindex="0">
        <table class="compare">
          <thead>
            <tr v-for="cat in categories" :key="'cat-' + cat.key" class="cat">
              <th class="dim-col" scope="col" aria-hidden="true"></th>
              <th class="cat cat-band" scope="colgroup" :colspan="products.length" :data-zh="cat.zh" :data-en="cat.en">{{ cat.zh }}</th>
            </tr>
            <tr class="prod-head">
              <th class="dim-col" scope="col" data-zh="维度" data-en="Dimension">维度</th>
              <th
                v-for="p in products"
                :key="'prod-' + p.key"
                scope="col"
                :class="{ me: isMe(p.key) }"
                :data-zh="p.zh"
                :data-en="p.en"
              >
                {{ p.zh }}
                <span
                  v-if="isMe(p.key)"
                  class="me-flag"
                  aria-hidden="true"
                  style="position:absolute;width:1px;height:1px;overflow:hidden;clip:rect(0 0 0 0);"
                  :data-zh="p.zh"
                  :data-en="'compare/this'"
                >{{ p.zh }}</span>
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="d in dimensions" :key="'dim-' + d.key">
              <th class="dim-col" scope="row" :data-zh="d.zh" :data-en="d.en">{{ d.zh }}</th>
              <td
                v-for="p in products"
                :key="'cell-' + d.key + '-' + p.key"
                :class="{ me: isMe(p.key) }"
                :data-zh="d.cells[p.key].zh"
                :data-en="d.cells[p.key].en"
              >{{ d.cells[p.key].zh }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </section>

  <!-- 怎么选 -->
  <section class="scene">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="怎么选" data-en="How to choose">怎么选</p>
        <h2 data-zh="按你的需求挑一个" data-en="Pick one by what you need">按你的需求挑一个</h2>
        <p data-zh="不同形态不是同一类东西。先看你要在哪个设备上干活、要不要手机里的智能体，再对号入座。" data-en="These form factors are not the same category. Decide where you want to work and whether you need on-device agents, then match the scenario.">不同形态不是同一类东西。先看你要在哪个设备上干活、要不要手机里的智能体，再对号入座。</p>
      </div>
      <div class="picks-grid">
        <article v-for="(it, i) in picks" :key="i" class="pick-card reveal">
          <p class="pick-need" :data-zh="it.need.zh" :data-en="it.need.en">{{ it.need.zh }}</p>
          <p class="pick-target" :data-zh="it.pick.zh" :data-en="it.pick.en">{{ it.pick.zh }}</p>
        </article>
      </div>
    </div>
  </section>

  <!-- 诚实说明与来源 -->
  <section>
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="诚实说明" data-en="Honest notes">诚实说明</p>
        <h2 data-zh="不同形态，不硬比；未披露，不臆测" data-en="Different form factors, not forced into one; undisclosed, not guessed">不同形态，不硬比；未披露，不臆测</h2>
      </div>
      <div class="honest-list">
        <p class="reveal" data-zh="① 手机里的智能体（PocketEnv、DSHA、MobileHarness、OpenCode Mobile 等）与手机 Linux 运行器、原生 IDE、远程/云端、桌面、容器，是不同形态。PocketEnv 的「智能体操作手机」「本机构建 APK」能力，对桌面/云端/容器方案并不适用，表中用「不适用」标注，不做优劣评判。" data-en="1) On-phone agents (PocketEnv, DSHA, MobileHarness, OpenCode Mobile…) versus mobile Linux runtimes, native IDEs, remote/cloud, desktop and containers are different form factors. PocketEnv’s “agent controls the phone” and “on-device APK builds” simply do not apply to desktop/cloud/container options, so the table marks them “N/A” rather than ranking them.">① 手机里的智能体（PocketEnv、DSHA、MobileHarness、OpenCode Mobile 等）与手机 Linux 运行器、原生 IDE、远程/云端、桌面、容器，是不同形态。PocketEnv 的「智能体操作手机」「本机构建 APK」能力，对桌面/云端/容器方案并不适用，表中用「不适用」标注，不做优劣评判。</p>
        <p class="reveal" data-zh="② proot 这类免 root 机制在手机上都有性能税（ptrace I/O 开销），这不是某一家的缺点，而是「免 root 跑完整 Linux」的共同前提。PocketEnv、DSHA、Termux 都在同一前提下比较。" data-en="2) Root-free mechanisms like proot carry a performance tax on phones (ptrace I/O overhead) — a shared premise of running a full Linux without root, not a flaw of any one product. PocketEnv, DSHA and Termux are all compared under that same premise.">② proot 这类免 root 机制在手机上都有性能税（ptrace I/O 开销），这不是某一家的缺点，而是「免 root 跑完整 Linux」的共同前提。PocketEnv、DSHA、Termux 都在同一前提下比较。</p>
        <p class="reveal" data-zh="③ 数据事实截至 2026-12，来源为各项目官方仓库 / 官方文档 / 商店页；官方未披露的单元格以「—」标注，不做推测。表格会随各项目官方信息变化而修订。" data-en="3) Facts are as of 2026-12, sourced from each project’s official repo, docs and store page; undisclosed cells are “—” and never guessed. The table is revised as official info changes.">③ 数据事实截至 2026-12，来源为各项目官方仓库 / 官方文档 / 商店页；官方未披露的单元格以「—」标注，不做推测。表格会随各项目官方信息变化而修订。</p>
      </div>
      <ul class="source-list reveal">
        <li v-for="s in sources" :key="s.name">
          <a v-if="s.href" :href="s.href" target="_blank" rel="noopener">{{ s.name }}</a>
          <span v-else>{{ s.name }}</span>
        </li>
      </ul>
      <p class="source-note reveal" data-zh="注：带链接者为已核实的官方仓库/文档/商店页；仅列名称者暂未核实到官方链接，其数据出自公开渠道，存疑处一律以「—」标注。" data-en="Note: linked entries are verified official repos/docs/store pages; name-only entries have no verified official link yet — their data comes from public channels and anything uncertain is marked “—”.">注：带链接者为已核实的官方仓库/文档/商店页；仅列名称者暂未核实到官方链接，其数据出自公开渠道，存疑处一律以「—」标注。</p>
    </div>
  </section>

  <!-- 页脚 -->
  <SiteFooter />
</template>
