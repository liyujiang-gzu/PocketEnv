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
    <h1>口袋环境（PocketEnv）隐私政策</h1>
    <p class="meta">更新日期：2026-12-31<br>生效日期：2026-12-31</p>

    <p>感谢您使用口袋环境（PocketEnv，以下简称「本应用」）。我们非常重视您的隐私。本政策向您说明本应用收集哪些信息、如何使用、如何存储、是否共享，以及您如何注销账号或撤回同意。</p>

    <h2>一、我们是谁</h2>
    <p>本应用是一款开源、免费的 Android 本地工具，用于在手机上免 root 运行 Ubuntu 系统，并提供语言运行时、数据库与 AI 编程智能体等开发能力。本项目在 <a href="https://github.com/liyujiang-gzu/PocketEnv">GitHub</a> 与 <a href="https://gitee.com/li_yu_jiang/PocketEnv">Gitee</a> 上以 MulanPSL-2.0 许可开源，源码地址见设置页「关于」中的「项目源码」。</p>

    <h2>二、收集范围</h2>
    <p>本应用<strong>无账号体系、无自有服务器、无第三方统计 SDK</strong>。我们默认<strong>不主动收集、不向任何服务器上传</strong>您的任何个人信息。</p>
    <p>本应用在设备本地处理以下数据，以满足核心功能需要：</p>
    <ul>
      <li><strong>应用内配置</strong>：如工作区路径、软件源选择、SSH 设置、已安装工具状态等，存储在本应用私有目录（<code>datastore</code>）。</li>
      <li><strong>环境数据</strong>：您在 Ubuntu 环境中创建的项目、代码、配置、密钥、数据库数据、SSH 公钥/密码等，存储在设备应用私有目录或您指定的存储位置。</li>
      <li><strong>系统权限使用</strong>：本应用会申请「忽略电池优化」「通知」等权限。本应用不申请「所有文件访问」；宿主备份目录固定为 `/sdcard/Download/backups/`，备份与 rootfs 归档经系统媒体库导出到公共下载目录。上述权限仅用于本地运行 Ubuntu、管理会话与备份恢复，不会因此收集或上传您的文件内容。</li>
      <li><strong>设备信息（如需调试）</strong>：当应用发生崩溃时，崩溃信息在设备本地记录，仅用于定位问题，不自动上传。</li>
    </ul>
    <p>我们不收集您的姓名、联系方式、精确地理位置、通讯录、照片等与核心功能无关的信息。</p>

    <h2>三、信息用途</h2>
    <p>收集到的本地数据仅用于：</p>
    <ul>
      <li>运行并管理 Ubuntu 环境与终端会话；</li>
      <li>安装、配置、卸载语言运行时、数据库与 AI 编程智能体等工具；</li>
      <li>提供 SSH 局域网访问、文件访问（SAF）、备份与恢复功能；</li>
      <li>响应用户主动发起的操作，如创建/克隆项目、Git 操作、向智能体发起请求。</li>
    </ul>
    <p><strong>我们不会</strong>将您的数据用于广告、画像、跨应用追踪或任何与上述功能无关的目的。</p>

    <h2>四、信息存储</h2>
    <ul>
      <li><strong>存储位置</strong>：您的数据仅存储在设备本机，分两类——<strong>应用私有数据</strong>（Ubuntu 环境、配置、已装工具等，位于应用私有目录，受 Android 沙箱保护）与<strong>用户主动保存到外部存储的数据</strong>（您在工作区创建/克隆的项目、代码、导出文件等）。本应用不提供、也不使用任何云端存储。</li>
      <li><strong>存储期限</strong>：数据在设备本地保存，直至您卸载应用、在系统设置中清除应用数据、执行「重置环境」或手动删除对应文件。</li>
      <li><strong>安全</strong>：应用私有数据受 Android 沙箱保护；SSH 密码等敏感信息建议您妥善保管。</li>
    </ul>

    <h2>五、信息共享</h2>
    <p>本应用<strong>不与任何第三方共享</strong>您的个人信息。</p>
    <p>仅在以下情形可能涉及对外联系：</p>
    <ul>
      <li>您主动通过「意见反馈」「联系作者」向开源项目提交问题或建议；</li>
      <li>您在 Ubuntu 环境内主动运行 Git push 到您自己的远端仓库、或主动调用您自行配置的 AI 服务 / Gen Image 服务时，数据经您本人发起流向对应服务，本应用不代为上传。</li>
      <li>版本更新检查：进入设置页「关于」时应用会静默请求公开的版本元数据（Gitee / GitHub 仓库中的 <code>update.json</code>，仅含版本号与更新说明，不含任何个人信息）；手动「检查更新」同理。该请求不携带任何设备或用户标识。</li>
      <li>「GitHub 加速」为可选功能：开启后 GitHub 下载（curl、git clone 等）经第三方运营的加速节点转发，节点运营方可能看到请求的域名与路径；应用内已附免责声明，可随时切回直连。本应用不运营该等节点，也不向其提供任何额外数据。</li>
    </ul>
    <p>除上述情形外，本应用不共享、不出售、不披露您的任何数据。</p>

    <h2>六、注销与撤回同意</h2>
    <ul>
      <li><strong>注销（删除数据）</strong>：本应用无账号，无需注销。
        <ul>
          <li>删除<strong>应用私有数据</strong>（Ubuntu 环境、配置、已装工具）：卸载本应用，或在系统设置中清除本应用数据，或在设置页「系统」执行「重置环境」。</li>
          <li>删除<strong>外部存储中的项目/导出文件</strong>：这些文件保存在您指定的存储位置，卸载不会自动删除，需您自行删除对应文件。</li>
        </ul>
      </li>
      <li><strong>撤回同意</strong>：您可随时撤回对隐私政策的同意。在应用内，撤回同意即清除应用数据（这会同时重置同意状态、删除应用私有数据，下次启动将重新弹出同意说明）；如需保留环境仅撤回同意，可联系作者说明。撤回后，下次启动会重新展示隐私政策与用户服务协议供您决定。</li>
      <li><strong>撤销权限</strong>：您可在系统设置或本应用设置页，随时撤销「忽略电池优化」「通知」等权限。撤销后相关功能将受限，但您的数据不会因此被上传。</li>
      <li><strong>联系我们</strong>：如对本政策或数据处理有任何疑问，或需行使撤回、删除等权利，可通过设置页「联系作者」或邮件联系我们：<a href="mailto:1032694760@qq.com">1032694760@qq.com</a>。</li>
    </ul>

    <h2>七、政策更新</h2>
    <p>如本政策发生变更，我们会更新本文件并同步生效日期。继续使用本应用即表示您接受更新后的政策。</p>

    <h2>八、免责声明</h2>
    <p>本应用为开源工具，按「现状」提供。您对自己在 Ubuntu 环境中存放、处理、对外传输的数据及行为负责。在法律允许的最大范围内，本应用不因数据处理问题承担超出适用法律要求的责任。</p>

    <p>—— 口袋环境（PocketEnv）</p>
  </main>
</template>
