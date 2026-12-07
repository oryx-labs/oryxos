package io.oryxos.memory;

import io.oryxos.core.agent.ToolExecutionContext;
import io.oryxos.core.memory.MemoryEntryView;
import io.oryxos.core.memory.MemoryRecallCapability;
import io.oryxos.core.memory.MemoryScope;
import io.oryxos.storage.MemoryEntry;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 档一（默认）：长期记忆存 Markdown 文件，按 `## 核心记忆` / `## 归档记忆` 两个区块组织。零依赖、人可读、git 可跟踪。
 *
 * <p>Agent 专属（30 节）：目标文件由 {@link ToolExecutionContext#agentName()} 决定——有 Agent 上下文时落
 * `.oryxos/agents/&lt;name&gt;/MEMORY.md`（这个 Agent 自己的成长记录，跟它的 AGENT.md/skills/ 同目录，合宪法四）；无上下文（非
 * Agent 触发的直接调用、单测）时回退全局 `.oryxos/memory/MEMORY.md`，保持向后兼容。Agent 名做安全校验，非法段一律回退全局，防目录穿越。
 *
 * <p>契约落地：load 每次读盘不缓存（契约一；超 10 MiB fail-loud）；truncateIfNeeded 只接归档区那段字符串裁尾、
 * 物理上碰不到核心区（契约二）；recallByKeyword 只搜归档区（契约四）。
 */
public class MarkdownMemoryStore implements LongTermMemoryStore {

  private static final String CORE_HEADER = "## 核心记忆";
  private static final String ARCHIVE_HEADER = "## 归档记忆";

  /** 仅匹配独立成行的区块头，避免条目内容里的同名子串被当成结构。 */
  private static final Pattern CORE_HEADER_LINE =
      Pattern.compile("(?m)^" + Pattern.quote(CORE_HEADER) + "\\s*$");

  private static final Pattern ARCHIVE_HEADER_LINE =
      Pattern.compile("(?m)^" + Pattern.quote(ARCHIVE_HEADER) + "\\s*$");
  private static final int MAX_ARCHIVE_CHARS = 4000;

  /** MEMORY.md 整文件上限（与 FileTools / workspace /file / ContextLoader 的 10 MiB 对齐）；超限 fail-loud。 */
  static final long MAX_MEMORY_FILE_BYTES = 10L * 1024 * 1024;

  private static final Pattern SAFE_AGENT = Pattern.compile("[A-Za-z0-9_-]+");
  private static final DateTimeFormatter TIMESTAMP =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  /** 条目行首时间戳（015 时间新近路取数）：秒段可选，兼容手工补录的 `HH:mm` 形态。 */
  private static final Pattern ENTRY_TIMESTAMP =
      Pattern.compile("^- \\[(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}(?::\\d{2})?)\\]");

  private static final DateTimeFormatter ENTRY_TIME_PARSER =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss]");

  /** 每个 MEMORY.md 一把锁（静态：多个 store 实例指向同一文件也互斥），条目数上限 = Agent 数 + 1，不会膨胀。 */
  private static final Map<Path, Object> FILE_LOCKS = new ConcurrentHashMap<>();

  private final Path oryxosRoot;

  public MarkdownMemoryStore(Path oryxosRoot) {
    this.oryxosRoot = oryxosRoot;
  }

  /**
   * 当前该读写哪个 MEMORY.md：有合法 Agent 上下文 → 该 Agent 目录；否则回退全局。
   *
   * <p>全局占位名 {@link MemoryEntry#GLOBAL_AGENT} 必须与「无上下文」解析到同一份文件：索引与检索按作用域名圈定（FR-014）， sqlite
   * 档已把两者归一成同一个 {@code __global__}，启动对账也是带这个名字进来的。若它落到第二份文件
   * `agents/&lt;__global__&gt;/MEMORY.md`，对账读到的是空归档——真实全局条目的索引行会被当孤儿删掉，全局文件里的存量条目也永不入索引。
   */
  private Path memoryFile() {
    String agent = ToolExecutionContext.agentName();
    if (agent != null
        && !MemoryEntry.GLOBAL_AGENT.equals(agent)
        && SAFE_AGENT.matcher(agent).matches()) {
      return oryxosRoot.resolve("agents").resolve(agent).resolve("MEMORY.md");
    }
    return oryxosRoot.resolve("memory").resolve("MEMORY.md");
  }

  @Override
  public MemoryEntryView append(String content, MemoryScope scope) {
    LocalDateTime now = LocalDateTime.now();
    String entry = "- [" + now.format(TIMESTAMP) + "] " + sanitizeEntryContent(content);
    Path file = memoryFile();
    // 读-改-写必须整段互斥：并发会话/定时任务同时 append 时，不加锁会互相覆盖对方刚写的条目。
    synchronized (lockFor(file)) {
      String raw = read(file);
      String core = extractSection(raw, CORE_HEADER);
      String archive = extractSection(raw, ARCHIVE_HEADER);
      if (scope == MemoryScope.CORE) {
        core = core.isEmpty() ? entry : core + "\n" + entry;
      } else {
        archive = archive.isEmpty() ? entry : archive + "\n" + entry;
      }
      write(file, CORE_HEADER + "\n" + core + "\n" + ARCHIVE_HEADER + "\n" + archive);
    }
    return new MemoryEntryView(entry, now.atZone(ZoneId.systemDefault()).toInstant());
  }

  /**
   * 条目压成单行，并中和区块头字面量——否则 {@code indexOf}/{@link #extractSection} 会把内容当成分区边界，
   * 导致核心记忆被截断或串区（save_memory 可写入用户可控文本）。
   */
  static String sanitizeEntryContent(String content) {
    if (content == null || content.isBlank()) {
      return "";
    }
    String oneLine = content.replace('\r', ' ').replace('\n', ' ').replaceAll(" {2,}", " ").strip();
    return oneLine.replace(CORE_HEADER, "「核心记忆」").replace(ARCHIVE_HEADER, "「归档记忆」");
  }

  private static Object lockFor(Path file) {
    return FILE_LOCKS.computeIfAbsent(file.toAbsolutePath().normalize(), key -> new Object());
  }

  @Override
  public String load() {
    String raw = read(); // 每次重新读——契约一
    String core = extractSection(raw, CORE_HEADER); // 核心区：完整返回
    String archive = truncateIfNeeded(extractSection(raw, ARCHIVE_HEADER));
    return CORE_HEADER + "\n" + core + "\n" + ARCHIVE_HEADER + "\n" + archive;
  }

  @Override
  public List<String> recallByKeyword(String keyword) {
    String needle = keyword.toLowerCase(Locale.ROOT);
    return extractSection(read(), ARCHIVE_HEADER)
        .lines()
        .filter(line -> !line.isBlank() && line.toLowerCase(Locale.ROOT).contains(needle))
        .toList();
  }

  @Override
  public MemoryRecallCapability capabilities() {
    return MemoryRecallCapability.HYBRID_BUILTIN;
  }

  /** 归档区全量条目（未截断——索引与时间路必须覆盖全部本体，防召回黑洞）；时间解析不出为 null。 */
  @Override
  public List<MemoryEntryView> archivalEntries() {
    return extractSection(read(), ARCHIVE_HEADER)
        .lines()
        .filter(line -> !line.isBlank())
        .map(line -> new MemoryEntryView(line, parseEntryTime(line)))
        .toList();
  }

  private static Instant parseEntryTime(String line) {
    Matcher matcher = ENTRY_TIMESTAMP.matcher(line);
    if (!matcher.find()) {
      return null;
    }
    try {
      return LocalDateTime.parse(matcher.group(1), ENTRY_TIME_PARSER)
          .atZone(ZoneId.systemDefault())
          .toInstant();
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  /** 只裁归档段字符串，核心区不在入参里——契约二靠物理隔离保证。 */
  private static String truncateIfNeeded(String archive) {
    if (archive.length() <= MAX_ARCHIVE_CHARS) {
      return archive;
    }
    int start = archive.length() - MAX_ARCHIVE_CHARS;
    // 裁尾起点必须对齐 UTF-16 码点边界：若落在低代理项上，说明它的高代理项被切掉了，
    // 结果会以孤立代理项开头。Jackson 会把它序列化成非法 JSON（半个 UTF-16 转义），
    // 模型接口整包拒收（400 lone surrogate），Agent 从此对任何输入都失败。
    // 向前多保留一位即可保证 emoji 等非 BMP 字符完整。
    if (start > 0 && Character.isLowSurrogate(archive.charAt(start))) {
      start--;
    }
    return archive.substring(start);
  }

  private static String extractSection(String raw, String header) {
    Pattern headerLine = CORE_HEADER.equals(header) ? CORE_HEADER_LINE : ARCHIVE_HEADER_LINE;
    Matcher start = headerLine.matcher(raw);
    if (!start.find()) {
      return "";
    }
    int contentStart = start.end();
    int end = raw.length();
    Matcher nextCore = CORE_HEADER_LINE.matcher(raw);
    if (nextCore.find(contentStart)) {
      end = Math.min(end, nextCore.start());
    }
    Matcher nextArchive = ARCHIVE_HEADER_LINE.matcher(raw);
    if (nextArchive.find(contentStart)) {
      end = Math.min(end, nextArchive.start());
    }
    return raw.substring(contentStart, end).strip();
  }

  private String read() {
    return read(memoryFile());
  }

  private static String read(Path file) {
    if (!Files.isRegularFile(file)) {
      return "";
    }
    try {
      long size = Files.size(file);
      if (size > MAX_MEMORY_FILE_BYTES) {
        throw new IllegalStateException(
            "MEMORY.md 过大（"
                + size
                + " bytes），上限 "
                + MAX_MEMORY_FILE_BYTES
                + " bytes（10 MiB）: "
                + file);
      }
      return Files.readString(file);
    } catch (IOException e) {
      throw new UncheckedIOException("读取 MEMORY.md 失败", e);
    }
  }

  /** 先写临时文件再原子改名：进程在写一半时被杀也不会留下截断的 MEMORY.md（长期记忆不可再生，不容半个文件）。 */
  private static void write(Path file, String content) {
    try {
      Path parent = file.toAbsolutePath().getParent();
      if (parent == null) { // 只有根路径无父目录；MEMORY.md 不可能是根，这里是防御 + 满足空指针静态分析
        throw new IllegalArgumentException("MEMORY.md 路径没有父目录: " + file);
      }
      Files.createDirectories(parent);
      Path tmp = Files.createTempFile(parent, "MEMORY", ".tmp");
      try {
        Files.writeString(tmp, content);
        try {
          Files.move(
              tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
          Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); // 极少数文件系统不支持原子移动，退而求其次
        }
      } finally {
        Files.deleteIfExists(tmp);
      }
    } catch (IOException e) {
      throw new UncheckedIOException("写入 MEMORY.md 失败", e);
    }
  }
}
