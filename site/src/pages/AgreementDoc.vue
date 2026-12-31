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

<script setup lang="ts">
import { onMounted } from 'vue'
import { initAppDoc } from '../composables/useDoc'

onMounted(initAppDoc)
</script>

<template>
  <nav class="doc-nav">
    <div class="inner">
      <a class="brand" href="index.html"><img src="/logo.svg" alt="PocketEnv"><span class="brand-name"><span class="brand-name-zh">口袋环境</span><span class="brand-name-sub">PocketEnv</span></span></a>
      <a class="back" href="index.html">← 返回官网</a>
    </div>
  </nav>
  <main>
    <h1>口袋环境（PocketEnv）用户服务协议</h1>
    <p class="meta">更新日期：2026-12-06<br>生效日期：2026-12-06</p>

    <p>欢迎使用口袋环境（PocketEnv，以下简称「本应用」）。本协议是您与本应用开发者之间就使用本应用达成的约定。首次启动时，请在阅读本协议与《隐私政策》后作出选择。</p>

    <h2>一、许可与授权</h2>
    <ul>
      <li>本应用为开源软件，自有代码依据 <strong>木兰宽松许可证第 2 版（MulanPSL-2.0）</strong> 授权，具体条款见应用内「源码许可协议」。</li>
      <li>在遵守本协议及适用许可的前提下，您可安装、使用本应用及其 Ubuntu 环境。</li>
    </ul>

    <h2>二、功能与环境</h2>
    <ul>
      <li>本应用用于在 Android 设备上免 root 运行 Ubuntu 系统，并提供语言运行时、数据库与 AI 编程智能体等开发能力。</li>
      <li>环境数据（项目、代码、配置、密钥、数据库等）默认保存在设备本机。除非您主动发起，本应用不会上传您的数据。</li>
      <li>环境依赖 PRoot 等机制运行，部分高级功能可能受设备架构、Android 版本与厂商策略影响，无法在所有设备上保证完全一致。</li>
    </ul>

    <h2>三、数据与隐私</h2>
    <ul>
      <li>我们仅在本地处理您的数据，详情见《隐私政策》。</li>
      <li>本应用不收集、不出售您的个人信息；您对自己在环境中存放、处理、对外传输的数据负责。</li>
    </ul>

    <h2>四、用户义务与禁止事项</h2>
    <p>您承诺：</p>
    <ul>
      <li>不将本应用用于任何违法、侵权或危害他人权益的活动；</li>
      <li>不在环境中存储、运行违反适用法律的内容；</li>
      <li>不利用本应用绕过系统安全机制或进行未授权访问；</li>
      <li>妥善保管您的 SSH 凭据、数据库口令等敏感信息。</li>
    </ul>

    <h2>五、AI 智能体与第三方服务</h2>
    <ul>
      <li>本应用提供的 AI 编程智能体、Gen Image 等服务，其模型与数据由对应第三方服务方提供。调用这些服务时，相关请求与数据可能按您所选服务方的规则处理，您应自行确认并同意对应服务的条款与隐私政策。</li>
      <li>本应用不对第三方服务的内容、可用性与数据处理行为负责。</li>
    </ul>

    <h2>六、免责声明</h2>
    <p>本应用按「现状」提供，不附带任何明示或默示的保证。在法律允许的最大范围内，开发者不因使用本应用（包括但不限于环境故障、数据丢失、第三方服务异常、智能体操作结果）而承担超出适用法律要求的责任。</p>
    <p>您应定期备份重要数据，并审慎使用具有文件访问、删除、重置等能力的操作。</p>

    <h2>七、协议终止</h2>
    <ul>
      <li>您可随时卸载本应用以终止本协议。卸载后，<strong>应用私有数据</strong>（Ubuntu 环境、配置等）随应用一并清除；您保存到外部存储的项目与导出文件不会随卸载删除，需您自行删除。如希望卸载前清除全部数据，请在系统设置中清除本应用数据或执行「重置环境」。</li>
      <li>如您违反本协议，我们可能停止向您提供本应用的服务。</li>
    </ul>

    <h2>八、联系我们</h2>
    <p>如对本协议有任何疑问，可通过设置页「联系作者」或邮件联系我们：<a href="mailto:1032694760@qq.com">1032694760@qq.com</a>。</p>

    <h2>九、协议变更</h2>
    <p>我们可能不时更新本协议，更新后会在应用内告知。继续使用本应用即表示您接受更新后的协议。</p>

    <p>—— 口袋环境（PocketEnv）</p>
  </main>
</template>
