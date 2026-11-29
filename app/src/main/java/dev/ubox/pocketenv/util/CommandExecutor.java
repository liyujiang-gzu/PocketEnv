package dev.ubox.pocketenv.util;

import com.termux.terminal.TerminalSession;

/**
 * 命令执行协作：选择目标会话（当前运行中的会话，否则新建一个）并写入命令。
 *
 * <p>依赖通过构造注入的抽象提供，便于 JVM 单测（Mockito 可 mock final 的
 * {@link TerminalSession}）；TerminalActivity 只需接线真实实现。
 */
public final class CommandExecutor {
  /** 当前附加的会话（可能为 null）。 */
  public interface SessionSource {
    TerminalSession current();
  }

  /** 新建会话并附加；失败返回 null。 */
  public interface SessionFactory {
    TerminalSession create();
  }

  /** 向会话写入命令（追加换行由实现决定）。 */
  public interface CommandSink {
    void write(TerminalSession session, String command);
  }

  private final SessionSource source;
  private final SessionFactory factory;
  private final CommandSink sink;

  public CommandExecutor(SessionSource source, SessionFactory factory, CommandSink sink) {
    this.source = source;
    this.factory = factory;
    this.sink = sink;
  }

  /**
   * 执行命令：优先写入当前运行中的会话，否则新建一个再写入。
   *
   * @return true 表示命令已写入某个会话；false 表示无可用会话（新建失败），未写入。
   */
  public boolean execute(String command) {
    TerminalSession session = source.current();
    if (session == null || !session.isRunning()) {
      session = factory.create();
      if (session == null) return false;
    }
    sink.write(session, command);
    return true;
  }
}
