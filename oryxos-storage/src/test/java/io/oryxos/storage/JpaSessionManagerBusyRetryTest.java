package io.oryxos.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

/** SQLite 单写锁冲突（SQLITE_BUSY_SNAPSHOT）必须整段重试，其他存储失败不得被吞掉。 */
class JpaSessionManagerBusyRetryTest {

  @Test
  @DisplayName("SQLITE_BUSY_SNAPSHOT_重试同一getOrCreate并成功")
  void retriesBusySnapshotForGetOrCreate() {
    SessionRepository repository = mock(SessionRepository.class);
    when(repository.findById(any())).thenReturn(Optional.empty());
    AtomicInteger attempts = new AtomicInteger();
    when(repository.save(any(Session.class)))
        .thenAnswer(
            invocation -> {
              if (attempts.incrementAndGet() == 1) {
                throw new DataAccessResourceFailureException(
                    "could not execute statement",
                    new SQLException("SQLITE_BUSY_SNAPSHOT: database is locked"));
              }
              return invocation.getArgument(0);
            });

    var session = new JpaSessionManager(repository).getOrCreate("scheduler", "scheduler", "alpha");

    assertEquals("scheduler:scheduler:alpha", session.sessionId());
    verify(repository, times(2)).save(any(Session.class));
  }

  @Test
  @DisplayName("非BUSY错误_不重试原样抛出")
  void doesNotRetryOtherFailures() {
    SessionRepository repository = mock(SessionRepository.class);
    when(repository.findById(any())).thenReturn(Optional.empty());
    when(repository.save(any(Session.class)))
        .thenThrow(new DataAccessResourceFailureException("database is corrupt"));

    assertThrows(
        DataAccessResourceFailureException.class,
        () -> new JpaSessionManager(repository).getOrCreate("scheduler", "scheduler", "alpha"));
    verify(repository, times(1)).save(any(Session.class));
  }
}
