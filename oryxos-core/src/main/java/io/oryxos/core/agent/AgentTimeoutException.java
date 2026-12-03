package io.oryxos.core.agent;

/** Agent 调用超过整体时限（默认 60 秒）→ web 层映射 504。 */
public class AgentTimeoutException extends RuntimeException {

  public AgentTimeoutException(String message) {
    super(message);
  }

  public AgentTimeoutException(String message, Throwable cause) {
    super(message, cause);
  }
}
