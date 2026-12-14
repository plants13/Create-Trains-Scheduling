// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.compat.crn;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;

/**
 * CRN 版本号解析与 {@code 0.10.1} 分界判定。
 *
 * <p>这里锁住的是审查后要长期保持的语义：两种版本号写法都要认对；解析失败时**保留**旧补偿
 * （返回 false），不能因为版本号看不懂就静默停用排队逻辑。
 */
class CrnVersionTest {

    @Test
    void parsesBothVersionSchemes() {
        assertArrayEquals(new int[] { 0, 10, 0 }, CrnVersion.parse("1.21.1-beta-0.10.0-C6").orElseThrow());
        assertArrayEquals(new int[] { 0, 10, 1 }, CrnVersion.parse("0.10.1-beta+mc1.21.1").orElseThrow());
        assertArrayEquals(new int[] { 0, 10, 1 }, CrnVersion.parse("1.21.1-beta-0.10.1-C6").orElseThrow());
        assertArrayEquals(new int[] { 0, 11, 0 }, CrnVersion.parse("0.11.0-beta+mc1.21.1").orElseThrow());
        assertArrayEquals(new int[] { 0, 10, 0 }, CrnVersion.parse("0.10.0-beta+mc1.21.1").orElseThrow());
        assertArrayEquals(new int[] { 0, 12, 3 }, CrnVersion.parse("0.12.3").orElseThrow());
        assertArrayEquals(new int[] { 0, 10, 1 }, CrnVersion.parse("  0.10.1-beta+mc1.21.1  ").orElseThrow());
    }

    @Test
    void rejectsUnparseableInput() {
        assertEquals(Optional.empty(), CrnVersion.parse(null));
        assertEquals(Optional.empty(), CrnVersion.parse(""));
        assertEquals(Optional.empty(), CrnVersion.parse("   "));
        assertEquals(Optional.empty(), CrnVersion.parse("unknown"));
        assertEquals(Optional.empty(), CrnVersion.parse("beta"));
        assertEquals(Optional.empty(), CrnVersion.parse("x-beta+mc1.21.1"));
        assertEquals(Optional.empty(), CrnVersion.parse("v0.10.1"));
        // 旧写法但缺少 CRN 段：不能把开头的 MC 版本误当成 CRN 版本
        assertEquals(Optional.empty(), CrnVersion.parse("1.21.1-beta-C6"));
        assertEquals(Optional.empty(), CrnVersion.parse("0.10"));
    }

    @Test
    void bareTripleIsTreatedAsTheModVersion() {
        // 文档语义："新写法（或纯版本号）：第一个三段号就是 CRN 版本"。
        // CRN 的发布版本号总是带 -beta/+mc 之类的修饰，纯三段号只用于自检/手工传参。
        assertArrayEquals(new int[] { 1, 21, 1 }, CrnVersion.parse("1.21.1").orElseThrow());
        assertTrue(CrnVersion.hasSeparationFifo("1.21.1"));
    }

    @Test
    void fifoBoundaryIsExactlyZeroTenOne() {
        assertFalse(CrnVersion.hasSeparationFifo("1.21.1-beta-0.10.0-C6"));
        assertFalse(CrnVersion.hasSeparationFifo("0.10.0-beta+mc1.21.1"));
        assertFalse(CrnVersion.hasSeparationFifo("0.9.9"));
        assertTrue(CrnVersion.hasSeparationFifo("0.10.1-beta+mc1.21.1"));
        assertTrue(CrnVersion.hasSeparationFifo("1.21.1-beta-0.10.1-C6"));
        assertTrue(CrnVersion.hasSeparationFifo("0.10.2-beta+mc1.21.1"));
        assertTrue(CrnVersion.hasSeparationFifo("0.11.0-beta+mc1.21.1"));
        assertTrue(CrnVersion.hasSeparationFifo("1.0.0"));
    }

    @Test
    void unparseableVersionKeepsWorkaround() {
        // 安全默认：看不懂版本号时保留本模组的车站 FIFO 补偿
        assertFalse(CrnVersion.hasSeparationFifo(null));
        assertFalse(CrnVersion.hasSeparationFifo(""));
        assertFalse(CrnVersion.hasSeparationFifo("not-a-version"));
        assertFalse(CrnVersion.hasSeparationFifo("1.21"));
        assertFalse(CrnVersion.hasSeparationFifo("1.21.1-beta-C6"));
    }

    @Test
    void isAtLeastComparesMajorMinorPatchInOrder() {
        int[] reference = { 0, 10, 1 };
        assertTrue(CrnVersion.isAtLeast(new int[] { 0, 10, 1 }, reference));
        assertTrue(CrnVersion.isAtLeast(new int[] { 0, 10, 2 }, reference));
        assertTrue(CrnVersion.isAtLeast(new int[] { 0, 11, 0 }, reference));
        assertTrue(CrnVersion.isAtLeast(new int[] { 1, 0, 0 }, reference));
        assertFalse(CrnVersion.isAtLeast(new int[] { 0, 10, 0 }, reference));
        assertFalse(CrnVersion.isAtLeast(new int[] { 0, 9, 9 }, reference));
        assertFalse(CrnVersion.isAtLeast(new int[] { 0, 10, 1 }, new int[] { 0, 11, 0 }));
    }

    @Test
    void isAtLeastRejectsMalformedArrays() {
        assertFalse(CrnVersion.isAtLeast(null, new int[] { 0, 10, 1 }));
        assertFalse(CrnVersion.isAtLeast(new int[] { 0, 10 }, new int[] { 0, 10, 1 }));
        assertFalse(CrnVersion.isAtLeast(new int[] { 0, 10, 1 }, null));
    }
}
