// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.compat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.VersionRange;
import org.junit.jupiter.api.Test;

/**
 * 锁住 JourneyMap 依赖声明的版本号写法。
 *
 * <p>JourneyMap 的模组版本带 Minecraft 前缀（{@code 1.21.1-6.0.9}）。写成 {@code [6.0.9,6.1)}
 * 会在 NeoForge 加载阶段拒绝实际安装的 JourneyMap，0.1.0-beta 就因此启动失败。
 */
class ModDependencyRangeTest {

    @Test
    void journeyMapRangeAcceptsItsMcPrefixedModVersions() throws Exception {
        String spec = journeyMapRange();
        VersionRange range = VersionRange.createFromVersionSpec(spec);

        assertTrue(range.containsVersion(new DefaultArtifactVersion("1.21.1-6.0.9")), spec);
        assertTrue(range.containsVersion(new DefaultArtifactVersion("1.21.1-6.0.10")), spec);
        assertTrue(range.containsVersion(new DefaultArtifactVersion("1.21.1-6.0.11")), spec);
        assertFalse(range.containsVersion(new DefaultArtifactVersion("1.21.1-6.1")), spec);
        assertFalse(range.containsVersion(new DefaultArtifactVersion("1.21.1-6.1.0")), spec);
    }

    private static String journeyMapRange() throws Exception {
        Path dir = Path.of("").toAbsolutePath();
        Path toml = null;
        while (dir != null) {
            Path candidate = dir.resolve("src/main/resources/META-INF/neoforge.mods.toml");
            if (Files.isRegularFile(candidate)) {
                toml = candidate;
                break;
            }
            dir = dir.getParent();
        }
        if (toml == null) {
            throw new IllegalStateException("neoforge.mods.toml not found from " + Path.of("").toAbsolutePath());
        }

        String text = Files.readString(toml);
        int modId = text.indexOf("modId=\"journeymap\"");
        if (modId < 0) {
            throw new IllegalStateException("journeymap dependency missing from neoforge.mods.toml");
        }
        int key = text.indexOf("versionRange=\"", modId);
        if (key < 0) {
            throw new IllegalStateException("journeymap versionRange missing from neoforge.mods.toml");
        }
        int start = key + "versionRange=\"".length();
        int end = text.indexOf('\"', start);
        if (end < 0) {
            throw new IllegalStateException("journeymap versionRange is not quoted");
        }
        return text.substring(start, end);
    }
}
