package dev.ubox.pocketenv.util;

import androidx.compose.material3.SnackbarHostState;

import dev.ubox.pocketenv.ui.compose.components.Snack;

import kotlin.Unit;
import kotlinx.coroutines.channels.BufferOverflow;
import kotlinx.coroutines.flow.MutableSharedFlow;
import kotlinx.coroutines.flow.SharedFlow;
import kotlinx.coroutines.flow.SharedFlowKt;

/**
 * 瞬时反馈中枢：每个 Activity 持有一个实例，Compose 宿主用 {@link #flow()} 收集并展示，
 * 业务代码调 {@link #show(CharSequence)} / {@link #show(CharSequence, boolean)} /
 * {@link #show(CharSequence, boolean, String, Runnable)} 投递，统一替代 {@code Toast}。
 * 投递不会阻塞调用线程。
 */
public final class SnackbarMixin {
  private final MutableSharedFlow<Snack> flow;
  /** 最近一次投递的消息，供单测断言（生产运行只读不依赖）。 */
  private volatile Snack last;

  public SnackbarMixin() {
    // replay=0 + 单槽 buffer + DROP_OLDEST：UI 未就绪时也不阻塞后台线程
    flow = SharedFlowKt.MutableSharedFlow(0, 1, BufferOverflow.DROP_OLDEST);
  }

  /** 供 Compose 宿主收集。 */
  public SharedFlow<Snack> flow() {
    return flow;
  }

  /** 最近一次投递的消息文本；尚未投递时为 null。 */
  public Snack lastSnack() {
    return last;
  }

  public void show(CharSequence message) {
    show(message, false);
  }

  public void show(CharSequence message, boolean longDuration) {
    Snack snack = new Snack(message.toString(), longDuration);
    last = snack;
    flow.tryEmit(snack);
  }

  /**
   * 带确认按钮的投递：展示 [actionLabel]，用户点击时执行 [onAction]；自动消失不触发。
   * 用于需要二次确认的高危操作。
   */
  public void show(CharSequence message, boolean longDuration, String actionLabel, Runnable onAction) {
    Snack snack =
        new Snack(
            message.toString(),
            longDuration,
            actionLabel,
            () -> {
              onAction.run();
              return Unit.INSTANCE;
            });
    last = snack;
    flow.tryEmit(snack);
  }
}
