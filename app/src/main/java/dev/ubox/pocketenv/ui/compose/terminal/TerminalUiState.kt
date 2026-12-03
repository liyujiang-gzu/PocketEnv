package dev.ubox.pocketenv.ui.compose.terminal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.ubox.pocketenv.ui.compose.components.DialogState

/** 抽屉里的一条会话快照；索引对应点击时的服务会话列表。 */
data class SessionItem(
    val label: String,
    val running: Boolean,
    val current: Boolean,
)

/**
 * 终端页可观察状态。Activity 负责终端会话与命令存储，Compose 只读取这里渲染。
 * 会话/命令使用快照列表，避免 Compose 直接持有 Termux 对象。
 */
class TerminalUiState {
  var title by mutableStateOf("")
  var installVisible by mutableStateOf(false)
  var installStatus by mutableStateOf("")
  var installProgress by mutableIntStateOf(0)

  var drawerOpen by mutableStateOf(false)
  var sessions by mutableStateOf<List<SessionItem>>(emptyList())
  var commands by mutableStateOf<List<String>>(emptyList())

  var ctrlDown by mutableStateOf(false)
  var altDown by mutableStateOf(false)
  var shiftDown by mutableStateOf(false)
  var wakeLock by mutableStateOf(false)
  /** 菜单「采集日志」是否运行中；控制「查看日志」项是否显示。 */
  var logcatRunning by mutableStateOf(false)

  /** 当前弹窗；null 表示无弹窗。 */
  var dialog by mutableStateOf<DialogState?>(null)
}

/** 终端页全部交互入口，由 Activity 实现。 */
interface TerminalCallbacks {
  fun onBack()
  fun onDrawerChanged(open: Boolean)
  fun onToggleDrawer()

  fun onOpenSettings()
  fun onShowKeyboard()
  fun onToggleWakeLock()
  fun onToggleLogcat()
  fun onViewLogcat()
  fun onRestartEnvironment()
  fun onExit()

  fun onExtraKey(label: String)

  fun onNewCommand()
  fun onNewSession()
  fun onRunCommand(index: Int)
  fun onEditCommand(index: Int)
  fun onDeleteCommand(index: Int)

  fun onSwitchSession(index: Int)
  fun onStopSession(index: Int)
}
