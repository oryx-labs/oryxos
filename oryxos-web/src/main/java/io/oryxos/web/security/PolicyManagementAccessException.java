package io.oryxos.web.security;

/** 强制策略管理授权失败：由统一异常处理映射为 401 或 403。 */
public final class PolicyManagementAccessException extends RuntimeException {

  private final int statusCode;

  PolicyManagementAccessException(int statusCode, String reason) {
    super(reason);
    this.statusCode = statusCode;
  }

  public int statusCode() {
    return statusCode;
  }
}
