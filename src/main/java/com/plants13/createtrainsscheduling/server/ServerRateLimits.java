// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.server;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/**
 * 轻量服务端节流（审查 P2-2）。
 *
 * <p>只读命令本身不需要权限（既定设计），但不能被无限刷：同一来源对同一命令每秒只放行一次。
 * 地图菜单的列车状态查询同样按玩家限频（200 ms），避免高频包放大服务端 CRN 查询开销。
 */
public final class ServerRateLimits {

    /** 同一来源、同一命令的最小间隔。 */
    private static final long COMMAND_INTERVAL_MS = 1000L;

    /** 同一玩家状态查询的最小间隔（菜单本身 1 秒刷新一次，留足余量）。 */
    private static final long STATUS_INTERVAL_MS = 200L;

    private static final Map<String, Long> COMMAND_LAST = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> STATUS_LAST = new ConcurrentHashMap<>();

    private ServerRateLimits() {}

    /**
     * 只读/诊断命令限频。
     *
     * @param source 命令来源（玩家名 / 控制台名）
     * @param key   命令键（如 {@code trains}、{@code getcrn}）
     * @return false 表示还在冷却中，调用方应提示玩家稍后再试
     */
    public static boolean tryCommand(CommandSourceStack source, String key) {
        if (source == null || key == null) {
            return true;
        }
        long now = System.currentTimeMillis();
        String mapKey = source.getTextName() + "\u0000" + key;
        Long last = COMMAND_LAST.get(mapKey);
        if (last != null && now - last < COMMAND_INTERVAL_MS) {
            return false;
        }
        COMMAND_LAST.put(mapKey, now);
        return true;
    }

    /** 列车状态查询限频。 */
    public static boolean tryStatusRequest(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        Long last = STATUS_LAST.get(player.getUUID());
        if (last != null && now - last < STATUS_INTERVAL_MS) {
            return false;
        }
        STATUS_LAST.put(player.getUUID(), now);
        return true;
    }

    /** 玩家退出时清掉他的按玩家节流记录。 */
    public static void forget(UUID player) {
        if (player != null) {
            STATUS_LAST.remove(player);
        }
    }

    /** 服务器停止时清空。 */
    public static void clear() {
        COMMAND_LAST.clear();
        STATUS_LAST.clear();
    }
}
