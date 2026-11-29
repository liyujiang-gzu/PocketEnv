package dev.ubox.pocketenv.util;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.termux.terminal.TerminalSession;
import dev.ubox.pocketenv.util.CommandExecutor.CommandSink;
import dev.ubox.pocketenv.util.CommandExecutor.SessionFactory;
import dev.ubox.pocketenv.util.CommandExecutor.SessionSource;
import org.junit.Test;

public class CommandExecutorTest {

  @Test
  public void 当前会话运行则写入当前会话() {
    TerminalSession current = mock(TerminalSession.class);
    when(current.isRunning()).thenReturn(true);
    CommandSink sink = mock(CommandSink.class);
    CommandExecutor executor =
        new CommandExecutor(() -> current, () -> failCreate(), sink);

    assertTrue(executor.execute("ls"));
    verify(sink).write(current, "ls");
  }

  @Test
  public void 无当前会话则新建并写入新会话() {
    TerminalSession created = mock(TerminalSession.class);
    CommandSink sink = mock(CommandSink.class);
    CommandExecutor executor = new CommandExecutor(() -> null, () -> created, sink);

    assertTrue(executor.execute("cd ~/work/PocketEnv"));
    verify(sink).write(created, "cd ~/work/PocketEnv");
  }

  @Test
  public void 当前会话已退出则新建并写入新会话() {
    TerminalSession exited = mock(TerminalSession.class);
    when(exited.isRunning()).thenReturn(false);
    TerminalSession created = mock(TerminalSession.class);
    CommandSink sink = mock(CommandSink.class);
    CommandExecutor executor = new CommandExecutor(() -> exited, () -> created, sink);

    assertTrue(executor.execute("make"));
    verify(sink).write(created, "make");
  }

  @Test
  public void 新建失败则不写入并返回false() {
    CommandSink sink = mock(CommandSink.class);
    CommandExecutor executor = new CommandExecutor(() -> null, () -> null, sink);

    assertFalse(executor.execute("ls"));
    verify(sink, never()).write(any(), any());
  }

  /** 不应走到新建：当前会话已运行。 */
  private TerminalSession failCreate() {
    throw new AssertionError("当前会话运行中不应新建会话");
  }
}
