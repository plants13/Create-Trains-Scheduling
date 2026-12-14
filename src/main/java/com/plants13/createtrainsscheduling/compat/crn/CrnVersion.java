// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.compat.crn;

import java.util.Optional;

import com.plants13.createtrainsscheduling.CreateTrainsScheduling;

/**
 * CRN 版本号解析与能力判定。
 *
 * <p>CRN 在 0.10.1 换过版本号方案，同一个 mod 的两种写法都要认：
 * <ul>
 *   <li>旧：{@code 1.21.1-beta-0.10.0-C6} —— {@code <MC>-beta-<CRN>-<Create 标签>}</li>
 *   <li>新：{@code 0.10.1-beta+mc1.21.1} —— {@code <CRN>-<阶段>+mc<MC>}</li>
 * </ul>
 *
 * <p>⚠️ 不能直接交给 Maven 版本比较：旧写法开头是 Minecraft 版本 {@code 1.21.1}，
 * 会被判定成比 {@code 0.10.1} 更大，导致 0.10.0 被误认为"已经修好"。这里只取 CRN 自己的段号。
 *
 * <p>本类不引用任何 CRN 类型，也不读 FML 的 mod 列表：mixin 插件阶段（配置未加载、
 * {@code ModList} 尚不可用）与运行期都能用，同时也便于自检。
 */
public final class CrnVersion {

    /** 从 0.10.1 起 CRN 自己按 FIFO 处理分隔扣车，本模组的补偿注入应当停用。 */
    private static final int[] SEPARATION_FIFO = {0, 10, 1};

    private CrnVersion() {}

    /**
     * 解析出 CRN 自身的 {@code major.minor.patch}。
     *
     * @return 无法识别时返回 {@link Optional#empty()}
     */
    public static Optional<int[]> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return Optional.empty();
        }

        int build = text.indexOf('+');
        boolean newScheme = build >= 0;
        if (newScheme) {
            text = text.substring(0, build);
        }

        String[] parts = text.split("-");
        // 旧写法：<MC>-beta-<CRN>-<tag>，跳过开头的 Minecraft 版本
        if (!newScheme && parts.length >= 3 && isTriple(parts[0]) && "beta".equals(parts[1])) {
            for (int i = parts.length - 1; i >= 2; i--) {
                if (isTriple(parts[i])) {
                    return toVersion(parts[i]);
                }
            }
            // 旧写法但缺 CRN 段：不能退回把第一段（MC 版本）当成 CRN 版本，否则 1.21.1 会被误判为"已修复"
            return Optional.empty();
        }
        // 新写法（或纯版本号）：第一个三段号就是 CRN 版本
        for (String part : parts) {
            if (isTriple(part)) {
                return toVersion(part);
            }
        }
        return Optional.empty();
    }

    /** {@code version} 是否大于等于 {@code reference}（三段逐级比较）。 */
    public static boolean isAtLeast(int[] version, int[] reference) {
        if (version == null || reference == null || version.length < 3 || reference.length < 3) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            if (version[i] != reference[i]) {
                return version[i] > reference[i];
            }
        }
        return true;
    }

    /**
     * 该版本是否已经自带"同站等待分隔的列车按 FIFO 依次发车"的行为（0.10.1+）。
     *
     * <p>解析失败返回 {@code false}：宁可保留本模组的补偿（旧行为），也不要因为版本号无法识别
     * 而静默失去排队功能。
     */
    public static boolean hasSeparationFifo(String raw) {
        return parse(raw).map(version -> isAtLeast(version, SEPARATION_FIFO))
                .orElse(false);
    }

    /**
     * 自检：两种版本号写法都必须解析正确。
     *
     * <p>由 {@code -Dcts.selftest=true} 与 {@code runData} 触发；输出与其它自检同前缀，
     * CI 依赖 {@code [CTS selftest] ... PASS} 判断成功。
     */
    public static void selfTest() {
        try {
            String[] failures = new String[] {
                    // 旧写法：0.10.0 还没有 FIFO
                    check("1.21.1-beta-0.10.0-C6", "0.10.0", false),
                    // 新写法：0.10.1 起由 CRN 自己排队
                    check("0.10.1-beta+mc1.21.1", "0.10.1", true),
                    // 旧写法但已经是修复版
                    check("1.21.1-beta-0.10.1-C6", "0.10.1", true),
                    // 更高的新版本
                    check("0.11.0-beta+mc1.21.1", "0.11.0", true),
                    // 新写法但低于修复版
                    check("0.10.0-beta+mc1.21.1", "0.10.0", false),
                    // 纯版本号
                    check("0.12.3", "0.12.3", true)
            };
            StringBuilder problems = new StringBuilder();
            for (String failure : failures) {
                if (failure != null) {
                    problems.append(problems.isEmpty() ? "" : "; ")
                            .append(failure);
                }
            }
            if (problems.isEmpty()) {
                CreateTrainsScheduling.LOGGER.info("[CTS selftest] CRN version parsing PASS ({} cases)",
                        failures.length);
            } else {
                CreateTrainsScheduling.LOGGER.error("[CTS selftest] CRN version parsing FAIL ({})", problems);
            }
        } catch (Throwable t) {
            CreateTrainsScheduling.LOGGER.error("[CTS selftest] CRN version parsing CRASHED", t);
        }
    }

    /** 返回 null 表示通过，否则返回可读的失败描述。 */
    private static String check(String raw, String expectedVersion, boolean expectedFifo) {
        Optional<int[]> parsed = parse(raw);
        String actualVersion = parsed.map(CrnVersion::format)
                .orElse("?");
        if (!expectedVersion.equals(actualVersion)) {
            return raw + " -> " + actualVersion + " (expected " + expectedVersion + ")";
        }
        boolean fifo = parsed.map(version -> isAtLeast(version, SEPARATION_FIFO))
                .orElse(false);
        if (fifo != expectedFifo) {
            return raw + " -> fifo=" + fifo + " (expected " + expectedFifo + ")";
        }
        return null;
    }

    private static String format(int[] version) {
        return version[0] + "." + version[1] + "." + version[2];
    }

    private static Optional<int[]> toVersion(String triple) {
        String[] pieces = triple.split("\\.");
        if (pieces.length < 3) {
            return Optional.empty();
        }
        try {
            return Optional.of(new int[] {
                    Integer.parseInt(pieces[0]),
                    Integer.parseInt(pieces[1]),
                    Integer.parseInt(pieces[2])
            });
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static boolean isTriple(String value) {
        // 只认纯数字三段，避免把 "C6"、日期前缀之类当成版本
        return value != null && value.matches("\\d+\\.\\d+\\.\\d+");
    }
}
