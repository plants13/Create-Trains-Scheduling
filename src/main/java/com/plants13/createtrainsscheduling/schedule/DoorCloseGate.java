// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.schedule;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.simibubi.create.content.trains.entity.Train;

/**
 * "发车前保持车门关闭"的时间窗。
 *
 * <p>由 {@code door_close_delay} 等待条件在求值期间持续续期，{@code SlidingDoorDepartureMixin}
 * 在 {@code shouldOpenAt} 里读取：窗口内的车门不再自动打开，于是停在站台的车会先把门关上。
 *
 * <p>窗口用 {@code gameTime} 而不是 tick 计数：条件被暂停、时刻表被清掉、列车被移除时窗口会自然过期，
 * 不需要额外的清理路径。
 */
public final class DoorCloseGate {

    /** 条件求值期间每次续期的长度（tick）。 */
    private static final int HOLD_TICKS = 10;

    /** 条件完成后继续压住的时长：避免列车刚起步、还没离开站台时车门又弹开。 */
    private static final int RELEASE_GRACE_TICKS = 40;

    /** 防御性上限：列车被移除时条目可能残留，超过这个量直接整体清空。 */
    private static final int MAX_ENTRIES = 512;

    // 条件求值在服务端主线程，但 shouldOpenAt 也可能被渲染/客户端侧调用，用并发容器避免竞态（审查 P2-2）。
    private static final Map<UUID, Long> HOLD_UNTIL = new ConcurrentHashMap<>();

    private DoorCloseGate() {}

    /** 条件仍在等待：续期一个短窗口。 */
    public static void hold(Train train, long gameTime) {
        extend(train, gameTime, HOLD_TICKS);
    }

    /** 条件刚刚完成、列车即将发车：再压一小段，等列车离开站台。 */
    public static void holdAfterDeparture(Train train, long gameTime) {
        extend(train, gameTime, RELEASE_GRACE_TICKS);
    }

    /** 该列车当前是否应当保持车门关闭。 */
    public static boolean isHeld(Train train, long gameTime) {
        if (train == null) {
            return false;
        }
        Long until = HOLD_UNTIL.get(train.id);
        if (until == null) {
            return false;
        }
        if (until <= gameTime) {
            HOLD_UNTIL.remove(train.id);
            return false;
        }
        return true;
    }

    /** 服务器停止时清空。 */
    public static void clear() {
        HOLD_UNTIL.clear();
    }

    private static void extend(Train train, long gameTime, int ticks) {
        if (train == null) {
            return;
        }
        if (HOLD_UNTIL.size() > MAX_ENTRIES) {
            HOLD_UNTIL.clear();
        }
        long until = gameTime + Math.max(1, ticks);
        Long previous = HOLD_UNTIL.get(train.id);
        HOLD_UNTIL.put(train.id, previous == null ? until : Math.max(previous, until));
    }
}
