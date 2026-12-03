package io.oryxos.core.agent;

import java.time.Duration;
import java.util.concurrent.locks.LockSupport;

/**
 * 一次 Agent 调用的整体截止时间（默认 60 秒）：到点由看门狗中断执行线程，ReAct 在轮次/工具边界协作退出。
 *
 * <p>只做协作式中止：看门狗标记过期并 {@link Thread#interrupt()} 当前线程；{@link ReActLoop#checkCancel()} 在下一处检查点抛
 * {@link AgentTimeoutException}。阻塞在不可中断 IO 上的调用仍可能在系统/客户端超时后才退出，但不会再继续下一轮或下一个工具。
 *
 * <p>Scope 必须在执行线程上 try-with-resources 关闭：清除 ThreadLocal 与中断位，避免线程复用后把超时状态带给下一个请求。
 * 零/负时限表示关闭超时（不安装看门狗），供长任务显式选择。
 */
public final class AgentCallDeadline {

  private static final ThreadLocal<Deadline> CURRENT = new ThreadLocal<>();

  private AgentCallDeadline() {}

  /** 在当前线程安装截止时间；已有截止时间时嵌套为 no-op（外层负责收口）。 */
  public static Scope start(Duration timeout) {
    if (timeout == null || timeout.isZero() || timeout.isNegative()) {
      return new Scope(null);
    }
    if (CURRENT.get() != null) {
      return new Scope(null);
    }
    Deadline deadline = new Deadline(timeout, Thread.currentThread());
    CURRENT.set(deadline);
    deadline.startWatchdog();
    return new Scope(deadline);
  }

  /** ReAct 检查点：已过期则抛出超时异常（不依赖中断是否及时生效）。 */
  public static void check() {
    Deadline deadline = CURRENT.get();
    if (deadline != null && deadline.isExpired()) {
      throw new AgentTimeoutException(deadline.message());
    }
  }

  /** 当前线程是否已安装且已过期（供调用方在 run 返回后补查）。 */
  public static boolean expired() {
    Deadline deadline = CURRENT.get();
    return deadline != null && deadline.isExpired();
  }

  /** 截止时间作用域。 */
  public static final class Scope implements AutoCloseable {

    private final Deadline deadline;
    private boolean closed;

    private Scope(Deadline deadline) {
      this.deadline = deadline;
    }

    /** run 正常返回后调用：期间已过期同样转成超时异常。 */
    public void throwIfExpired() {
      if (deadline != null && deadline.isExpired()) {
        throw new AgentTimeoutException(deadline.message());
      }
    }

    public boolean expired() {
      return deadline != null && deadline.isExpired();
    }

    @Override
    public void close() {
      if (closed || deadline == null) {
        return;
      }
      closed = true;
      if (CURRENT.get() == deadline) {
        CURRENT.remove();
      }
      deadline.close();
    }
  }

  private static final class Deadline {
    private static final int RUNNING = 0;
    private static final int EXPIRED = 1;
    private static final int CANCELLED = 2;
    private static final int CLOSED = 3;

    private final long timeoutNanos;
    private final long timeoutMillis;
    private final Thread owner;
    private int state = RUNNING;
    private Thread watchdog;

    private Deadline(Duration timeout, Thread owner) {
      this.timeoutNanos = timeout.toNanos();
      this.timeoutMillis = timeout.toMillis();
      this.owner = owner;
    }

    private String message() {
      return "Agent 调用超过 " + (timeoutMillis / 1000.0) + " 秒，已中止";
    }

    private synchronized boolean isExpired() {
      return state == EXPIRED;
    }

    private void startWatchdog() {
      watchdog =
          Thread.ofVirtual()
              .name("agent-call-deadline")
              .start(
                  () -> {
                    long deadlineAt = System.nanoTime() + timeoutNanos;
                    long remaining = timeoutNanos;
                    while (!Thread.currentThread().isInterrupted() && remaining > 0) {
                      LockSupport.parkNanos(remaining);
                      remaining = deadlineAt - System.nanoTime();
                    }
                    expire();
                  });
    }

    private synchronized void expire() {
      if (state != RUNNING) {
        return;
      }
      state = EXPIRED;
      owner.interrupt();
    }

    private synchronized void close() {
      if (state == RUNNING) {
        state = CANCELLED;
      } else if (state == EXPIRED) {
        Thread.interrupted(); // 清掉看门狗留下的中断位；本线程即将复用
        state = CLOSED;
      } else {
        state = CLOSED;
      }
      Thread watcher = watchdog;
      if (watcher != null) {
        watcher.interrupt();
      }
    }
  }
}
