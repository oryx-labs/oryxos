package io.oryxos.tool.builtin;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.oryxos.core.agent.ProfileContext;
import io.oryxos.core.fs.RealPathBoundary;
import io.oryxos.core.profile.Profile;
import io.oryxos.core.workspace.WorkspaceStorage;
import io.oryxos.tool.sandbox.SandboxViolationException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * L3 脚本信任边界：解释器只允许执行「当前 Agent 自己 scripts/ 目录」下的脚本文件。
 *
 * <p>沙箱的可执行文件白名单回答「这个解释器能不能跑」，本类回答「解释器跑的脚本是不是这个 Agent 自己的」。两者正交：白名单放行解释器后，模型仍不能借 {@code python
 * /tmp/x.py} 或 {@code sh -c ...} 执行 Agent 目录之外的任意代码。
 *
 * <p>脚本路径先按 Agent 的 {@code scripts/} 目录解析（相对路径即相对该目录），再做 {@link RealPathBoundary} 真实路径校验——防 {@code
 * ../} 与指向目录外的软链接。没有当前 Agent 上下文或没有 托管工作区（单测/裸工具场景）时保持既有行为，不做解释器脚本约束。
 */
final class AgentScriptBoundary {

  /** 需要读取下一个参数值的解释器选项（遇到时不把该值误判成脚本路径）。 */
  private static final Set<String> VALUE_OPTIONS =
      Set.of("-X", "-W", "-Q", "--check-hash-based-pycs", "-cp", "-classpath", "--class-path");

  private static final Set<String> SHELLS = Set.of("sh", "bash", "zsh", "dash", "ksh", "fish");

  private AgentScriptBoundary() {}

  /**
   * 解释器调用：绑定脚本到当前 Agent 的 {@code scripts/}；非解释器或缺少上下文时原样返回。
   *
   * @throws SandboxViolationException 脚本越界、脚本不存在或解释器执行内联代码
   */
  static List<String> bind(WorkspaceStorage storage, String executable, List<String> arguments) {
    if (storage == null || arguments == null || arguments.isEmpty()) {
      return arguments;
    }
    Profile profile = ProfileContext.current();
    if (profile == null) {
      return arguments;
    }
    Interpreter interpreter = Interpreter.of(executable);
    if (interpreter == Interpreter.NONE) {
      return arguments;
    }
    for (String argument : arguments) {
      if (interpreter.isInlineExecution(argument)) {
        throw new SandboxViolationException(
            "解释器内联代码被拒绝：脚本必须放在当前 Agent 自己的 scripts/ 目录。可执行文件: " + executable + "，参数: " + argument);
      }
    }
    int scriptIndex = firstScriptArgument(arguments);
    if (scriptIndex < 0) {
      throw new SandboxViolationException("解释器必须执行当前 Agent 自己 scripts/ 目录下的脚本文件: " + executable);
    }
    Path agentDir = storage.resolve("agents/" + profile.name());
    Path script = resolveScript(agentDir, arguments.get(scriptIndex), profile);
    List<String> bound = new ArrayList<>(arguments);
    bound.set(scriptIndex, script.toString());
    return List.copyOf(bound);
  }

  private static Path resolveScript(Path agentDir, String rawScript, Profile profile) {
    Path scriptsDir = agentDir.resolve("scripts");
    Path candidate = Path.of(rawScript);
    Path normalized;
    if (candidate.isAbsolute()) {
      normalized = candidate.toAbsolutePath().normalize();
    } else {
      // 兼容模型两种自然写法：scripts/foo.py 与 foo.py，都必须落到同一个 scripts/ 目录
      Path fromScripts = scriptsDir.resolve(candidate).toAbsolutePath().normalize();
      Path fromAgent = agentDir.resolve(candidate).toAbsolutePath().normalize();
      normalized = Files.isRegularFile(fromScripts) ? fromScripts : fromAgent;
    }
    if (!Files.isRegularFile(normalized)) {
      throw new SandboxViolationException(
          "脚本不存在或不是普通文件: " + rawScript + "（当前 Agent: " + profile.name() + "，只允许 scripts/ 目录下的脚本）");
    }
    try {
      RealPathBoundary.requireWithin(scriptsDir, normalized);
      return normalized;
    } catch (RuntimeException e) {
      throw new SandboxViolationException(
          "脚本不在当前 Agent 的 scripts/ 目录内: " + rawScript + "（当前 Agent: " + profile.name() + "）");
    }
  }

  /** 跳过选项后的第一个非选项参数；没有脚本参数返回 -1。 */
  private static int firstScriptArgument(List<String> arguments) {
    boolean consumeNext = false;
    for (int i = 0; i < arguments.size(); i++) {
      String argument = arguments.get(i);
      if (consumeNext) {
        consumeNext = false;
        continue;
      }
      if (VALUE_OPTIONS.contains(argument)) {
        consumeNext = true;
        continue;
      }
      if (!argument.startsWith("-") || "-".equals(argument)) {
        return i;
      }
    }
    return -1;
  }

  /** 解释器家族：不同解释器的"内联代码"开关不一样。 */
  enum Interpreter {
    NONE,
    PYTHON,
    SHELL,
    NODE,
    RUBY,
    PERL,
    PHP,
    POWERSHELL,
    CMD;

    @SuppressFBWarnings(
        value = "IMPROPER_UNICODE",
        justification =
            "Executable names are ASCII command tokens; Locale.ROOT lowercasing is the correct"
                + " case-fold for interpreter family matching.")
    static Interpreter of(String executable) {
      Path fileName = Path.of(executable).getFileName();
      if (fileName == null) {
        return NONE;
      }
      String base = fileName.toString().toLowerCase(Locale.ROOT);
      if (base.endsWith(".exe")) {
        base = base.substring(0, base.length() - 4);
      }
      if (base.startsWith("python")) {
        return PYTHON;
      }
      if (SHELLS.contains(base)) {
        return SHELL;
      }
      if ("node".equals(base)
          || "nodejs".equals(base)
          || "deno".equals(base)
          || "bun".equals(base)) {
        return NODE;
      }
      if ("ruby".equals(base)) {
        return RUBY;
      }
      if ("perl".equals(base)) {
        return PERL;
      }
      if ("php".equals(base)) {
        return PHP;
      }
      if ("pwsh".equals(base)
          || "pwsh-preview".equals(base)
          || "powershell".equals(base)
          || "powershell_ise".equals(base)) {
        return POWERSHELL;
      }
      if ("cmd".equals(base)) {
        return CMD;
      }
      return NONE;
    }

    @SuppressFBWarnings(
        value = "IMPROPER_UNICODE",
        justification =
            "Interpreter options are ASCII tokens; Locale.ROOT lowercasing is the correct case-fold"
                + " for option matching.")
    boolean isInlineExecution(String argument) {
      String option = argument.toLowerCase(Locale.ROOT);
      switch (this) {
        case PYTHON:
          return "-c".equals(option) || "-m".equals(option);
        case SHELL:
          return "-c".equals(option)
              || "--command".equals(option)
              || shortClusterContains(option, 'c');
        case NODE:
          return "-e".equals(option)
              || "--eval".equals(option)
              || "-p".equals(option)
              || "--print".equals(option)
              || shortClusterContains(option, 'e');
        case RUBY:
        case PERL:
          return "-e".equals(option)
              || "--eval".equals(option)
              || shortClusterContains(option, 'e');
        case PHP:
          return "-r".equals(option) || "--run".equals(option);
        case POWERSHELL:
          return "-c".equals(option)
              || "-command".equals(option)
              || "-e".equals(option)
              || "-ec".equals(option)
              || "-encodedcommand".equals(option);
        case CMD:
          return "/c".equals(option) || "/k".equals(option);
        default:
          return false;
      }
    }

    private static boolean shortClusterContains(String argument, char option) {
      return argument.length() > 2
          && argument.charAt(0) == '-'
          && argument.charAt(1) != '-'
          && argument.indexOf(option, 1) >= 0;
    }
  }
}
