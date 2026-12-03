package io.oryxos.storage;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.oryxos.core.session.Message;
import io.oryxos.core.session.SessionManager;
import io.oryxos.core.session.SessionStats;
import io.oryxos.core.session.SessionSummary;
import io.oryxos.core.session.SessionUpdateConflictException;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * SessionManager 的 JPA 实现。
 *
 * <p>session_id 拼接（channel:user:profile）只发生在本类 {@link #sessionId} 一处（H4④）——
 * 所有入口只提供三元组；两处各拼一遍、格式差一个分隔符，同一个人就会出现两条互不相认的历史。 对话历史整体 JSON 序列化存 messages_json 一列，核心阶段不按条拆表。
 */
public class JpaSessionManager implements SessionManager {

  private static final int BUSY_RETRIES = 4;
  private static final long BUSY_BACKOFF_NANOS = 20_000_000L;

  private final SessionRepository repository;
  private final ObjectMapper mapper = new ObjectMapper();

  public JpaSessionManager(SessionRepository repository) {
    this.repository = repository;
  }

  @Override
  public io.oryxos.core.session.Session getOrCreate(
      String channel, String userId, String profileName) {
    String id = sessionId(channel, userId, profileName);
    return withSqliteBusyRetry(
        () -> {
          Optional<Session> existing = repository.findById(id);
          if (existing.isPresent()) {
            return restore(existing.get());
          }
          Session entity = new Session();
          entity.setSessionId(id);
          entity.setProfileName(profileName);
          entity.setChannel(channel);
          entity.setUserId(userId);
          entity.setStatus("active");
          repository.save(entity);
          return new io.oryxos.core.session.Session(id, profileName);
        });
  }

  @Override
  public Optional<String> findSessionId(String channel, String userId, String profileName) {
    // 复用与 getOrCreate 同一个私有算法：拼接只在这一处发生（接口注释的要求）
    String id = sessionId(channel, userId, profileName);
    return repository.findById(id).map(Session::getSessionId);
  }

  @Override
  public Optional<io.oryxos.core.session.Session> get(String sessionId) {
    return repository.findById(sessionId).map(this::restore);
  }

  @Override
  public void save(io.oryxos.core.session.Session session) {
    withSqliteBusyRetry(
        () -> {
          Session entity =
              repository
                  .findById(session.sessionId())
                  .orElseThrow(
                      () ->
                          new IllegalStateException(
                              "会话不存在，save 前必须先 getOrCreate: " + safeId(session)));
          entity.setMessagesJson(writeMessages(session.messages()));
          entity.setLastActiveAt(Instant.now());
          repository.save(entity);
          return null;
        });
  }

  @Override
  public void saveIfUnchanged(
      io.oryxos.core.session.Session session, List<Message> expectedMessages) {
    withSqliteBusyRetry(
        () -> {
          Session entity =
              repository
                  .findById(session.sessionId())
                  .orElseThrow(
                      () ->
                          new IllegalStateException(
                              "会话不存在，save 前必须先 getOrCreate: " + safeId(session)));
          // WHERE 必须用库里的原始 JSON：Message 增字段后「读→再序列化」可能与旧行字面量不一致，
          // 若用再序列化结果当 expected 会误报冲突（#385 media 字段真机踩中）。
          String dbRaw = normalizeStoredJson(entity.getMessagesJson());
          List<Message> expected = expectedMessages == null ? List.of() : expectedMessages;
          if (!writeMessages(readMessages(dbRaw)).equals(writeMessages(expected))) {
            throw new SessionUpdateConflictException(safeId(session));
          }
          String messagesJson = writeMessages(session.messages());
          int updated =
              repository.updateMessagesIfUnchanged(
                  session.sessionId(), dbRaw, messagesJson, Instant.now());
          if (updated != 1) {
            throw new SessionUpdateConflictException(safeId(session));
          }
          return null;
        });
  }

  private static String normalizeStoredJson(String messagesJson) {
    if (messagesJson == null || messagesJson.isBlank()) {
      return "[]";
    }
    return messagesJson;
  }

  @Override
  public boolean archive(String sessionId) {
    Optional<Session> found = repository.findById(sessionId);
    if (found.isEmpty()) {
      return false; // 不存在：调用方（Web）据此返 404，核心层不依赖 Web 异常
    }
    Session entity = found.get();
    entity.setStatus("archived");
    entity.setArchivedAt(Instant.now());
    repository.save(entity);
    return true;
  }

  @Override
  public boolean clearHistory(String sessionId) {
    Optional<Session> found = repository.findById(sessionId);
    if (found.isEmpty()) {
      return false;
    }
    Session entity = found.get();
    entity.setMessagesJson("[]");
    entity.setStatus("active");
    entity.setArchivedAt(null);
    entity.setLastActiveAt(Instant.now());
    repository.save(entity);
    return true;
  }

  @Override
  public SessionStats stats() {
    int active = (int) repository.countByStatus("active");
    int archived = (int) repository.countByStatus("archived");
    return new SessionStats(active, archived);
  }

  @Override
  public List<SessionSummary> listRecent(int limit) {
    // 按最后活跃倒序取前 N，只投影摘要字段（不反解析正文给外部）；条数从 messages_json 现算，≤N 条可接受
    return repository
        .findAll(PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "lastActiveAt")))
        .stream()
        .map(this::toSummary)
        .toList();
  }

  private SessionSummary toSummary(Session e) {
    return new SessionSummary(
        e.getSessionId(),
        e.getProfileName(),
        e.getChannel(),
        e.getUserId(),
        e.getStatus(),
        e.getCreatedAt(),
        e.getLastActiveAt(),
        readMessages(e.getMessagesJson()).size());
  }

  /**
   * SQLite 单机档的写冲突短重试：WAL 下事务「先读后写」遇到别的写者已提交时会直接返回 SQLITE_BUSY_SNAPSHOT（busy_timeout
   * 对它无效），只能整段重来。只重试这一个错误码，其他失败原样抛出； 重试有上限，避免把真故障变成长时间阻塞。PostgreSQL 不产生该错误，重试逻辑自然不触发。
   */
  private static <T> T withSqliteBusyRetry(Supplier<T> action) {
    for (int attempt = 0; ; attempt++) {
      try {
        return action.get();
      } catch (RuntimeException failure) {
        if (attempt >= BUSY_RETRIES || !isSqliteBusy(failure)) {
          throw failure;
        }
        LockSupport.parkNanos(BUSY_BACKOFF_NANOS * (attempt + 1L));
        if (Thread.currentThread().isInterrupted()) {
          throw failure;
        }
      }
    }
  }

  private static boolean isSqliteBusy(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException) {
        String message = cause.getMessage();
        if (message != null
            && (message.contains("SQLITE_BUSY") || message.contains("database is locked"))) {
          return true;
        }
      }
    }
    return false;
  }

  /** 全库唯一的 session_id 拼接点。 */
  private static String sessionId(String channel, String userId, String profileName) {
    return channel + ":" + userId + ":" + profileName;
  }

  private io.oryxos.core.session.Session restore(Session entity) {
    return new io.oryxos.core.session.Session(
        entity.getSessionId(), entity.getProfileName(), readMessages(entity.getMessagesJson()));
  }

  private String writeMessages(List<Message> messages) {
    try {
      return mapper.writeValueAsString(messages);
    } catch (JsonProcessingException e) {
      // 历史写不进去等于会话丢失，必须显式失败而不是静默存空
      throw new IllegalStateException("对话历史序列化失败: " + e.getOriginalMessage(), e);
    }
  }

  private List<Message> readMessages(String messagesJson) {
    if (messagesJson == null || messagesJson.isBlank()) {
      return List.of();
    }
    try {
      return mapper.readValue(messagesJson, new TypeReference<List<Message>>() {});
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("对话历史反序列化失败: " + e.getOriginalMessage(), e);
    }
  }

  private static String safeId(io.oryxos.core.session.Session session) {
    String id = session.sessionId();
    return id == null ? "" : id.replace('\r', '_').replace('\n', '_');
  }
}
