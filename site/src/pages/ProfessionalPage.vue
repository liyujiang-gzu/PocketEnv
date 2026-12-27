<script setup lang="ts">
import { onMounted } from 'vue'
import SiteFooter from '../components/SiteFooter.vue'
import SiteNav from '../components/SiteNav.vue'
import { restoreLang } from '../composables/useI18n'
import { restoreTheme } from '../composables/useTheme'
import { initReveal } from '../composables/useReveal'

// 正文由 SSG 预渲染为静态 HTML；Vue 仅接管语言/主题/滚动显现等交互。
onMounted(() => {
  restoreLang()
  restoreTheme()
  initReveal()
})
</script>

<template>
  <!-- 顶部导航 -->
  <SiteNav active="professional" />

  <!-- 首屏 -->
  <section class="hero pro-hero">
    <div class="wrap">
      <div class="hero-copy">
        <p class="eyebrow" data-zh="专业版" data-en="Pro edition">专业版</p>
        <h1 data-html="1" data-zh="给<em>代码审查</em>加一层保障" data-en="A safety net for <em>code review</em>">给<em>代码审查</em>加一层保障</h1>
        <p class="hero-lede" data-zh="开源版的全部能力，加上 Git 审查台、Github 代理与模型供应商统一配置。专业版免费使用，但不开源；没有广告，也没有内购。获取它只需为本项目做点回馈：Gitee 或 Github Star、在社交媒体发文/图/视频宣传、微信赞赏任意金额，发截图凭证到作者邮箱即可获取专业版授权码。" data-en="Every open-source feature, plus the Git review workbench, Github proxy and unified model provider configuration. Pro is free to use but not open source — no ads, no in-app purchases. Getting it only takes a little give-back to the project: star it on Gitee or Github, post about it on social media (text/image/video), or tip any amount via WeChat, then email a screenshot as proof to the author for your Pro unlock code.">开源版的全部能力，加上 Git 审查台、Github 代理与模型供应商统一配置。专业版免费使用，但不开源；没有广告，也没有内购。获取它只需为本项目做点回馈：Gitee 或 Github Star、在社交媒体发文/图/视频宣传、微信赞赏任意金额，发截图凭证到作者邮箱即可获取专业版授权码。</p>
        <div class="hero-cta">
          <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="Gitee 下载专业版" data-en="Get Pro on Gitee">Gitee 下载专业版</span>
          </a>
          <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener">
            <span data-zh="Github 下载" data-en="Github release">Github 下载</span>
          </a>
          <a class="btn btn-ghost" href="/" data-zh="了解开源版" data-en="Explore open source">了解开源版</a>
          <p class="dl-note" data-zh="在 Releases 页面选择文件名带 -pro.apk 的安装包；与开源版同签名，可直接覆盖安装，环境与数据保留。安装后在设置页输入授权码即可开启 Pro 能力。" data-en="On the Releases page, pick the APK whose name ends with -pro.apk. It shares the open-source build's signature, so it installs over it and keeps your environment and data. Then enter your unlock code in settings to enable Pro features.">在 Releases 页面选择文件名带 -pro.apk 的安装包；与开源版同签名，可直接覆盖安装，环境与数据保留。安装后在设置页输入授权码即可开启 Pro 能力。</p>
        </div>
      </div>
    </div>
  </section>

  <!-- 专业能力 -->
  <section>
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="开源版全部能力" data-en="Everything in open source">开源版全部能力</p>
        <h2 data-zh="再加三项专业能力" data-en="Plus three Pro capabilities">再加三项专业能力</h2>
        <p data-zh="专业版不是另一款应用：它就是 PocketEnv，只是多了三项让代码审查更稳、国内下载更顺、模型配置更省心的能力。" data-en="Pro is not another app — it is PocketEnv with three extra capabilities that make code review safer, downloads in China smoother and model setup easier.">专业版不是另一款应用：它就是 PocketEnv，只是多了三项让代码审查更稳、国内下载更顺、模型配置更省心的能力。</p>
      </div>
      <div class="pro-grid">
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="Git 审查台" data-en="Git review workbench">Git 审查台</h3>
          <p data-zh="在差异之上多一层人工审查流程，智能体改了什么、哪里最危险，一眼看清。" data-en="A human review layer on top of diffs: see exactly what the agent changed and where the risk is.">在差异之上多一层人工审查流程，智能体改了什么、哪里最危险，一眼看清。</p>
          <ul class="pro-list">
            <li data-zh="风险分级与「只看高风险」过滤" data-en="Risk grading and a high-risk-only filter">风险分级与「只看高风险」过滤</li>
            <li data-zh="逐块标记已审 / 有疑问 / 跳过，带审查进度" data-en="Mark each hunk reviewed, questioned or skipped, with progress">逐块标记已审 / 有疑问 / 跳过，带审查进度</li>
            <li data-zh="可选审查基线：只看自某次提交以来的改动" data-en="Optional review baseline: only changes since a given commit">可选审查基线：只看自某次提交以来的改动</li>
            <li data-zh="提交前质量门禁，单 hunk 可直接问 AI" data-en="Pre-commit quality gate, plus ask-AI on a single hunk">提交前质量门禁，单 hunk 可直接问 AI</li>
          </ul>
        </article>
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="Github 代理" data-en="Github proxy">Github 代理</h3>
          <p data-zh="为国内网络准备：curl、git clone 等 Github 下载统一走代理，提高下载成功率。" data-en="Built for networks in China: route curl, git clone and other Github downloads through one proxy for higher success rates.">为国内网络准备：curl、git clone 等 Github 下载统一走代理，提高下载成功率。</p>
          <ul class="pro-list">
            <li data-zh="直连（默认）/ ghproxy.net / gh-proxy.com 一键切换" data-en="Direct (default) / ghproxy.net / gh-proxy.com, one tap to switch">直连（默认）/ ghproxy.net / gh-proxy.com 一键切换</li>
            <li data-zh="git clone / fetch 走 insteadOf 改写，不挑仓库" data-en="git clone / fetch rewritten via insteadOf, works with any repo">git clone / fetch 走 insteadOf 改写，不挑仓库</li>
            <li data-zh="curl 下载统一改写，安装脚本无需逐个适配" data-en="curl downloads rewritten centrally; install scripts need no changes">curl 下载统一改写，安装脚本无需逐个适配</li>
            <li data-zh="设置页一键切回直连，随时可撤销" data-en="Switch back to direct in settings anytime">设置页一键切回直连，随时可撤销</li>
          </ul>
        </article>
        <article class="pro-card reveal">
          <span class="pro-pill">PRO</span>
          <h3 data-zh="模型供应商统一配置" data-en="Unified model provider setup">模型供应商统一配置</h3>
          <p data-zh="一处配置，处处复用：在设置页统一填写各模型供应商的 API 地址与密钥，所有已装编程智能体自动适配并复用。" data-en="Configure once, reuse everywhere: set API endpoints and keys for each model provider in one place, and all installed coding agents adapt and reuse them automatically.">一处配置，处处复用：在设置页统一填写各模型供应商的 API 地址与密钥，所有已装编程智能体自动适配并复用。</p>
          <ul class="pro-list">
            <li data-zh="统一管理各模型供应商的 API 地址与密钥" data-en="Manage API endpoints and keys for every provider in one place">统一管理各模型供应商的 API 地址与密钥</li>
            <li data-zh="自动适配各种编程智能体，无需逐个修改配置" data-en="Automatically adapts to coding agents, no per-agent config edits">自动适配各种编程智能体，无需逐个修改配置</li>
            <li data-zh="一处更新，所有已装智能体同步生效" data-en="Update once and every installed agent picks it up">一处更新，所有已装智能体同步生效</li>
          </ul>
        </article>
      </div>
    </div>
  </section>

  <!-- 版本对比 -->
  <section class="scene">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="版本对比" data-en="Compare editions">版本对比</p>
        <h2 data-zh="只差三项能力，价格都是免费" data-en="Three capabilities apart, both free">只差三项能力，价格都是免费</h2>
      </div>
      <table class="compare reveal">
        <thead>
          <tr>
            <th data-zh="功能" data-en="Feature">功能</th>
            <th data-zh="开源版" data-en="Open source">开源版</th>
            <th data-zh="专业版" data-en="Pro">专业版</th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td data-zh="全部开发环境、智能体、Git 源码控制与文件互通" data-en="All runtimes, agents, Git source control and file access">全部开发环境、智能体、Git 源码控制与文件互通</td>
            <td class="yes">✓</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="Git 审查台" data-en="Git review workbench">Git 审查台</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="Github 代理（国内加速）" data-en="Github proxy (faster in China)">Github 代理（国内加速）</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="模型供应商统一配置" data-en="Unified model provider setup">模型供应商统一配置</td>
            <td class="no">—</td>
            <td class="yes">✓</td>
          </tr>
          <tr>
            <td data-zh="价格" data-en="Price">价格</td>
            <td data-zh="免费" data-en="Free">免费</td>
            <td data-zh="免费（社区解锁）" data-en="Free (community unlock)">免费（社区解锁）</td>
          </tr>
          <tr>
            <td data-zh="源码" data-en="Source">源码</td>
            <td data-zh="开源（MulanPSL-2.0）" data-en="Open source (MulanPSL-2.0)">开源（MulanPSL-2.0）</td>
            <td data-zh="不开源" data-en="Not open source">不开源</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>

  <!-- 承诺 -->
  <section class="priv">
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="我们的承诺" data-en="Our promise">我们的承诺</p>
        <h2 data-zh="免费、无广告、无内购" data-en="Free, no ads, no in-app purchases">免费、无广告、无内购</h2>
        <p data-zh="专业版不收钱，也不靠广告和弹窗变现；只给高端功能加了一点使用门槛：为本项目做回馈并发送截图凭证到作者邮箱，换取设备绑定授权码。" data-en="Pro costs nothing and makes nothing from ads or upsells. The only gate is a little give-back to the project plus a screenshot proof emailed to the author in exchange for a device-bound unlock code.">专业版不收钱，也不靠广告和弹窗变现；只给高端功能加了一点使用门槛：为本项目做回馈并发送截图凭证到作者邮箱，换取设备绑定授权码。</p>
      </div>
      <div class="priv-grid">
        <div class="priv-card reveal"><h4 data-zh="无广告" data-en="No ads">无广告</h4><p data-zh="没有开屏广告、没有信息流、没有推广弹窗。" data-en="No splash ads, no feed, no promo pop-ups.">没有开屏广告、没有信息流、没有推广弹窗。</p></div>
        <div class="priv-card reveal"><h4 data-zh="免费使用" data-en="Free to use">免费使用</h4><p data-zh="不卖订阅、不卖功能包、不做内购；为本项目做回馈并发送截图凭证到作者邮箱，即可获取专业版授权码。" data-en="No subscriptions, no feature packs, no in-app purchases — just give back to the project and email a screenshot as proof for a Pro unlock code.">不卖订阅、不卖功能包、不做内购；为本项目做回馈并发送截图凭证到作者邮箱，即可获取专业版授权码。</p></div>
        <div class="priv-card reveal"><h4 data-zh="数据留在本机" data-en="Data stays on device">数据留在本机</h4><p data-zh="与开源版同一套本地优先策略，代码只属于你。" data-en="Same local-first policy as open source: your code is yours alone.">与开源版同一套本地优先策略，代码只属于你。</p></div>
        <div class="priv-card reveal"><h4 data-zh="随时回到开源版" data-en="Back to open source anytime">随时回到开源版</h4><p data-zh="专业版与开源版同签名，可覆盖安装，也可随时装回开源版。" data-en="Pro shares the open-source signature, so you can install either over the other at any time.">专业版与开源版同签名，可覆盖安装，也可随时装回开源版。</p></div>
      </div>
    </div>
  </section>

  <!-- 为什么不开源 -->
  <section>
    <div class="wrap">
      <div class="sec-head reveal">
        <p class="eyebrow" data-zh="为什么不开源" data-en="Why closed source">为什么不开源</p>
        <h2 data-zh="为爱发电，也需要一点燃料" data-en="Built out of love, fueled by the community">为爱发电，也需要一点燃料</h2>
        <p data-zh="PocketEnv 是个人项目：开源版已经完整开放，专业版只是把作者投入最大的三项能力留给了愿意回馈社区的伙伴。" data-en="PocketEnv is a personal project: the open-source edition is fully open, while Pro keeps the three most expensive capabilities for people willing to give back to the community.">PocketEnv 是个人项目：开源版已经完整开放，专业版只是把作者投入最大的三项能力留给了愿意回馈社区的伙伴。</p>
      </div>
      <ol class="pro-steps">
        <li class="reveal">
          <h4 data-zh="为爱发电" data-en="Built out of love">为爱发电</h4>
          <p data-zh="项目由作者利用业余时间开发，开源版不设门槛，也没有商业团队。" data-en="The project is built in the author's spare time; the open-source edition has no gate and no commercial team.">项目由作者利用业余时间开发，开源版不设门槛，也没有商业团队。</p>
        </li>
        <li class="reveal">
          <h4 data-zh="AI 有真实成本" data-en="AI has a real cost">AI 有真实成本</h4>
          <p data-zh="Git 审查台、Github 代理与模型供应商统一配置的研发大量依赖指挥 AI 编程，消耗了大模型额度；这部分成本由作者自己承担。" data-en="Building the Git review workbench, Github proxy and unified model provider setup relies heavily on directing AI to write code, which consumes paid model credits — a cost the author covers.">Git 审查台、Github 代理与模型供应商统一配置的研发大量依赖指挥 AI 编程，消耗了大模型额度；这部分成本由作者自己承担。</p>
        </li>
        <li class="reveal">
          <h4 data-zh="回馈换门槛" data-en="Give back, get access">回馈换门槛</h4>
          <p data-zh="高端功能只设一道很轻的门槛：通过以下方式为本项目做回馈，发截图凭证到作者邮箱获取专业版授权码：Gitee 或 Github Star、在社交媒体发文/图/视频宣传、微信赞赏任意金额。回馈越多，继续投入的动力越足。" data-en="The only gate is light: give back to the project and email a screenshot as proof to the author for a Pro unlock code — star it on Gitee or Github, post about it on social media (text/image/video), or tip any amount via WeChat. More give-back means more motivation to keep building.">高端功能只设一道很轻的门槛：通过以下方式为本项目做回馈，发截图凭证到作者邮箱获取专业版授权码：Gitee 或 Github Star、在社交媒体发文/图/视频宣传、微信赞赏任意金额。回馈越多，继续投入的动力越足。</p>
        </li>
      </ol>
    </div>
  </section>

  <!-- 下载引导 -->
  <section class="license">
    <div class="wrap">
      <h2 class="reveal" data-zh="下载专业版" data-en="Get Pro">下载专业版</h2>
      <p class="reveal" data-zh="下载 -pro.apk 覆盖安装后：① 打开设置页查看设备码；② 任选一种方式为本项目做回馈：Gitee 或 Github Star、在社交媒体发文/图/视频宣传、微信赞赏任意金额，将截图凭证连同设备码发送到作者邮箱 1032694760@qq.com；③ 作者回复专业版授权码，输入后即可开启 Pro 能力。想回到开源版时，再安装 -oss.apk 即可。" data-en="Install the -pro.apk over your current build, then: 1) open settings to see your device code; 2) give back to the project in any of these ways — star it on Gitee or Github, post about it on social media (text/image/video), or tip any amount via WeChat — and email a screenshot along with your device code to 1032694760@qq.com; 3) enter the Pro unlock code the author replies with. Install -oss.apk to switch back.">下载 -pro.apk 覆盖安装后：① 打开设置页查看设备码；② 任选一种方式为本项目做回馈：Gitee 或 Github Star、在社交媒体发文/图/视频宣传、微信赞赏任意金额，将截图凭证连同设备码发送到作者邮箱 1032694760@qq.com；③ 作者回复专业版授权码，输入后即可开启 Pro 能力。想回到开源版时，再安装 -oss.apk 即可。</p>
      <div class="license-repos reveal">
        <a class="btn btn-primary" href="https://gitee.com/li_yu_jiang/PocketEnv/releases" target="_blank" rel="noopener" data-zh="Gitee发行版" data-en="Gitee Releases">Gitee发行版</a>
        <a class="btn btn-ghost" href="https://github.com/liyujiang-gzu/PocketEnv/releases" target="_blank" rel="noopener" data-zh="Github Releases" data-en="Github Releases">Github Releases</a>
      </div>
      <p class="dl-note reveal" data-zh="需要 arm64 Android 10（API 29）及以上；首次启动仍需联网下载 Ubuntu rootfs。" data-en="Requires arm64 Android 10 (API 29) or newer; the first launch still downloads the Ubuntu rootfs.">需要 arm64 Android 10（API 29）及以上；首次启动仍需联网下载 Ubuntu rootfs。</p>
    </div>
  </section>

  <!-- 页脚 -->
  <SiteFooter />
</template>
