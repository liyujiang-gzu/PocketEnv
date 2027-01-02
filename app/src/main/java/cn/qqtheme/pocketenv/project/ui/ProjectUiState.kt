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
package cn.qqtheme.pocketenv.project.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.qqtheme.pocketenv.acp.AgentTurnEvent
import cn.qqtheme.pocketenv.shared.model.GitChangeKind
import cn.qqtheme.pocketenv.shared.model.GitWorkspaceDir
import cn.qqtheme.pocketenv.shared.model.Projects
import cn.qqtheme.pocketenv.shared.model.Toolbox
import cn.qqtheme.pocketenv.shared.model.UpdateMeta
import cn.qqtheme.pocketenv.shared.state.DialogEvent
import cn.qqtheme.pocketenv.shared.state.DialogState
import cn.qqtheme.pocketenv.shared.ui.components.GitDrawerState
import cn.qqtheme.pocketenv.shared.ui.components.SessionItem

/** AI Agent 检测进度：区分「检测中 / 完成 / 失败」，避免把未加载完误报成「未安装」。 */
enum class AgentLoadState { LOADING, DONE, FAILED }

/** PADE 工作台底部标签：项目 / 派活 / 任务 / 我的。 */
enum class ProjectTab { PROJECT, DISPATCH, TASKS, MINE }

/** 任务分组：对齐 PADE 任务页原型的四组。 */
enum class TaskGroup {
    WAIT,
    REVIEW,
    RUN,
    DONE,
}

/** 任务筛选：全部或按分组筛选。 */
enum class TaskFilter {
    ALL,
    WAIT,
    REVIEW,
    RUN,
    DONE,
}

/** 任务卡片与详情的数据快照（由派活状态机实时更新，并持久化到 SQLite）。 */
data class DispatchTask(
    val id: String,
    val title: String,
    val task: String,
    val projectName: String,
    val agentId: String,
    val agentName: String,
    val workflow: String,
    val branch: String,
    val baseBranch: String,
    val worktreeDir: String,
    val group: TaskGroup,
    val events: List<AgentTurnEvent> = emptyList(),
    val error: String? = null,
    val stopped: Boolean = false,
    /** 创建时间戳（毫秒），用于任务列表持久化后的降序排序。 */
    val createdAt: Long = 0L,
)

/**
 * 派活（ACP）状态：选中的项目与智能体、任务描述、当前回合的事件流。
 *
 * <p>会话本身由控制器持有，这里只放界面渲染需要的可观察状态。
 */
class DispatchUiState {
    /** 派给的项目名（[ProjectUiState.projects] 中的 name）；空表示未选。 */
    var projectName by mutableStateOf("")

    /** 派给的智能体 id（opencode / dsh）。 */
    var agentId by mutableStateOf("")

    /** 任务描述输入。 */
    var task by mutableStateOf("")

    /** 项目本地分支基线列表；空表示未加载或项目不是 Git 仓库。 */
    var branches by mutableStateOf<List<String>>(emptyList())

    /** 当前选中的分支基线。 */
    var baseBranch by mutableStateOf("")

    /** 是否正在读取项目分支。 */
    var branchesLoading by mutableStateOf(false)

    /** 是否正在创建工作树（派活前置步骤）。 */
    var preparing by mutableStateOf(false)

    /** 是否正在派活（会话运行中）。 */
    var running by mutableStateOf(false)

    /** 当前回合的事件流（思考 / 文本 / 工具调用 / 完成 / 错误）。 */
    var events by mutableStateOf<List<AgentTurnEvent>>(emptyList())

    /** 派活失败原因；null 表示无错误。 */
    var error by mutableStateOf<String?>(null)
}

/** 项目上下文菜单：锚定在项目卡片上的下拉菜单内容；纯数据，动作由宿主路由。 */
data class ProjectContextMenu(
    val project: Projects.Project,
    val items: List<DialogState.MenuItem>,
    /** 破坏性操作条目 key（删除），用错误色并加分隔线；null 表示没有。 */
    val dangerKey: String? = null,
    /** 菜单顶部说明（项目名或智能体检测状态提示）；null 表示无。 */
    val message: String? = null,
    /** 警告色条目 key（如缺签名时的「先生成签名」）；空表示没有。 */
    val warningKeys: Set<String> = emptySet(),
    /** 二级菜单入口条目 key（如「打开方式」）；null 表示没有二级菜单。 */
    val submenuKey: String? = null,
    /** 二级菜单条目：点击 [submenuKey] 对应条目后在同一弹层内展示。 */
    val submenuItems: List<DialogState.MenuItem> = emptyList(),
)

/** 新建项目模板菜单：锚定「新建」按钮的下拉菜单内容；纯数据，动作由宿主路由。 */
data class NewProjectMenu(
    val items: List<DialogState.MenuItem>,
    /** 尚未实现的模板 key：用警告色展示，并与已实现项之间加分隔线。 */
    val warningKeys: Set<String>,
)

/** 项目上下文菜单动作 key：生产（ViewModel）与消费（Controller）共用，避免字面量漂移。 */
internal object ProjectMenuKeys {
    const val RUN = "run"
    const val GENERATE_RELEASE = "generate-release"
    const val RETRY_AGENTS = "retry-agents"
    const val GIT_MANAGE = "git-manage"
    const val GIT_INIT = "git-init"
    const val SETTINGS = "settings"
    const val RENAME = "rename"
    const val DELETE = "delete"

    /** 二级菜单入口：打开方式（列出已安装编程智能体）。 */
    const val OPEN_WITH = "open-with"

    /** 项目导出：先选格式（tar.gz / zip），再执行打包。 */
    const val EXPORT = "export"
    const val EXPORT_TAR = "export-tar"
    const val EXPORT_ZIP = "export-zip"

    /** 缺少 release 签名菜单：放弃 / 先生成签名。 */
    const val SIGNING_CANCEL = "signing-cancel"
    const val SIGNING_GENERATE = "signing-generate"
    const val AGENT_PREFIX = "agent:"

    /** Agent 打开项：id 为工具标识。 */
    fun agent(id: String) = AGENT_PREFIX + id
}

/** 新建项目模板 key：生产（ViewModel）与消费（Controller）共用，避免字面量漂移。 */
internal object ProjectTemplateKeys {
    /** 从 SD 卡导入项目（不是模板，固定可用）。 */
    const val IMPORT = "import"

    const val VUE = "vue"
    const val ANDROID = "android"
    const val HYPERFRAMES = "hyperframes"
}

/**
 * 项目台的可观察状态。Activity 负责业务与异步，Compose 只读取这里的状态渲染；
 * 两边都在主线程更新，无需额外同步。
 */
class ProjectUiState {
    var workspace by mutableStateOf("")
    var projects by mutableStateOf<List<Projects.Project>>(emptyList())
    var loading by mutableStateOf(true)
    var scanError by mutableStateOf<String?>(null)
    var agentState by mutableStateOf(AgentLoadState.LOADING)
    var installedAgents by mutableStateOf<List<Toolbox.Tool>>(emptyList())

    /** 当前激活的底部标签（PADE 工作台）。 */
    var activeTab by mutableStateOf(ProjectTab.PROJECT)

    /** 派活（ACP）状态。 */
    val dispatch = DispatchUiState()

    /** 任务列表（新任务在前，供任务页分组与详情展示）。 */
    var tasks by mutableStateOf<List<DispatchTask>>(emptyList())

    /** 任务页当前筛选。 */
    var taskFilter by mutableStateOf(TaskFilter.ALL)

    /** 当前打开详情层的任务 id；null 表示未打开。 */
    var selectedTaskId by mutableStateOf<String?>(null)

    /** 运行中的终端会话数（含普通终端与智能体会话）；0 表示无会话。 */
    var runningSessions by mutableStateOf(0)
    var agentError by mutableStateOf<String?>(null)

    /** SSH 服务运行状态，由 Activity 从 TerminalService 获取。 */
    var sshRunning by mutableStateOf(false)

    /** FTP 服务运行状态；当前为占位服务，待后续接入运行态后回写。 */
    var ftpRunning by mutableStateOf(false)

    /** HTTP 服务运行状态；当前仅提供 nginx 安装入口，待后续接入运行态后回写。 */
    var httpRunning by mutableStateOf(false)

    /** 当前弹窗；null 表示无弹窗。 */
    var dialog by mutableStateOf<DialogState?>(null)

    /** 启动后台检查发现的更新；null 表示无新版本或本次启动已读隐藏。 */
    var newVersion by mutableStateOf<UpdateMeta?>(null)

    /** 当前项目上下文菜单；null 表示关闭。 */
    var projectMenu by mutableStateOf<ProjectContextMenu?>(null)

    /** 当前新建项目模板菜单；null 表示关闭。 */
    var newProjectMenu by mutableStateOf<NewProjectMenu?>(null)

    /** 侧边栏抽屉是否展开。 */
    var drawerOpen by mutableStateOf(false)

    /** Git 管理抽屉内容：仓库根与受版本管理的文件树。 */
    var gitDrawer by mutableStateOf(GitDrawerState())

    /** Git 分组跟踪的目录：项目菜单打开时为项目目录，为空时回退工作区；抽屉重开按它刷新。 */
    var gitDir by mutableStateOf<String?>(null)

    /** 会话快照；由 TerminalService 的会话列表生成，项目台没有挂载终端视图，故无「当前」会话。 */
    var sessions by mutableStateOf<List<SessionItem>>(emptyList())
}

/** 项目台顶栏与列表的交互入口，由 Activity 实现。 */
interface WorkbenchCallbacks {
    fun onEditWorkspace()

    /** 切换底部标签（项目/派活/任务/我的）。 */
    fun onSelectTab(tab: ProjectTab)

    /** 派活：选择要派给的项目（[ProjectUiState.projects] 中的 name）。 */
    fun onDispatchProject(projectName: String)

    /** 派活：选择执行任务的智能体 id。 */
    fun onDispatchAgent(agentId: String)

    /** 派活：选择分支基线。 */
    fun onDispatchBaseBranch(branch: String)

    /** 派活：任务描述输入变化。 */
    fun onDispatchTaskChange(task: String)

    /** 派活：以当前选中的项目/智能体/任务发起一次 ACP 会话。 */
    fun onDispatchStart()

    /** 派活：停止当前会话。 */
    fun onDispatchStop()

    /** 任务页：切换筛选。 */
    fun onTaskFilter(filter: TaskFilter)

    /** 任务页：打开任务详情层。 */
    fun onTaskOpen(taskId: String)

    /** 任务页：关闭任务详情层。 */
    fun onTaskClose()

    fun onCloneProject()

    /** 打开锚定「新建」按钮的模板上下文菜单。 */
    fun onNewProject()

    /** 选中新建项目模板菜单项；key 为模板稳定标识。 */
    fun onNewProjectTemplate(key: String)

    /** 关闭新建项目模板菜单（点击外部或返回键）。 */
    fun onNewProjectMenuDismiss()

    /** 点击或长按项目条目：打开锚定该卡片的上下文菜单（行尾箭头为纯指示，不可交互）。 */
    fun onProjectLongClick(project: Projects.Project)

    /** 选中项目上下文菜单项；key 为菜单项稳定标识。 */
    fun onProjectMenuAction(key: String)

    /** 关闭项目上下文菜单（点击外部或返回键）。 */
    fun onProjectMenuDismiss()

    fun onOpenTerminal()

    fun onOpenSettings()

    /** 点击「发现新版本」徽标：打开更新详情弹窗。 */
    fun onOpenUpdate()

    fun onRestartEnvironment()

    fun onExit()

    /** 侧滑等纯打开入口：即使无会话也打开抽屉展示会话分组空态，不跳转终端。 */
    fun onOpenDrawer()

    /** 抽屉物理开合状态变化时同步状态；打开时按当前工作区静默加载 Git 分组（对齐终端页）。 */
    fun onDrawerChanged(open: Boolean)

    /** 从会话列表切换到指定会话：关闭抽屉并进入终端页。 */
    fun onSwitchSession(index: Int)

    /** 新建会话：进入终端页并新建一个会话。 */
    fun onNewSession()

    /** 长按会话条目结束该会话（服务会话列表下标）；运行中先弹确认。 */
    fun onStopSession(index: Int)

    /** Git 管理抽屉操作：refresh / commit / pull / push / log。 */
    fun onGitAction(key: String)

    /** 暂存单个变动文件。 */
    fun onGitStage(path: String)

    /** 查看修改文件的差异；kind 区分已暂存与工作区。 */
    fun onGitDiff(
        path: String,
        kind: GitChangeKind,
    )

    /** 取消暂存单个文件；重命名/复制同时带旧路径。 */
    fun onGitUnstage(
        path: String,
        originPath: String?,
    )

    /** 放弃单个文件的未提交改动（调用方先确认）；重命名/复制同时带旧路径。 */
    fun onGitDiscard(
        path: String,
        kind: GitChangeKind,
        originPath: String?,
    )

    /** 重命名/移动已跟踪文件：弹出路径输入表单。 */
    fun onGitRename(path: String)

    /** 删除已跟踪文件：弹出二次确认。 */
    fun onGitDelete(path: String)

    /** 点击 Git 文件树中的文件：以仓库相对路径打开代码编辑器。 */
    fun onOpenGitFile(path: String)

    /** Git 搜索框输入变化：同时用于文件名过滤。 */
    fun onGitQueryChange(query: String)

    /** 执行 Git 内容搜索（输入停顿后自动触发，键盘搜索键立即触发）。 */
    fun onGitSearch(query: String)

    /** 点击空态工作区目录：切换 Git 分组到该目录（非仓库目录提示可初始化）。 */
    fun onGitWorkspaceDir(dir: GitWorkspaceDir) {}

    /** 弹窗用户动作（单向数据流事件侧）：转发给 ViewModel 路由副作用。 */
    fun onDialogEvent(event: DialogEvent)
}
