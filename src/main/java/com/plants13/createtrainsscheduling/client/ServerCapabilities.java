// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.client;

import com.plants13.createtrainsscheduling.StartupConfig;
import com.plants13.createtrainsscheduling.network.ServerCapabilitiesPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 客户端记录的服务端能力（审查 P1-3）。
 *
 * <p>进服时服务端发来 {@link ServerCapabilitiesPayload}：
 * <ul>
 *   <li>对比双方的 {@code registerDoorCloseCondition} / {@code registerDepartureCountdown}，不一致时明确提示；</li>
 *   <li>若登录后一段时间内没有收到（服务端是 0.0.12 或更旧、或没装本模组），提示服务端可能较旧。</li>
 * </ul>
 */
public final class ServerCapabilities {

    /** 登录后等待握手的 tick 数；超过则提示服务端可能较旧。 */
    private static final int HANDSHAKE_TIMEOUT_TICKS = 100;

    private static volatile ServerCapabilitiesPayload latest;
    private static int ticksWaiting = -1;
    private static boolean timeoutWarned;

    private ServerCapabilities() {}

    /** 登录（进入服务器/世界）时调用。 */
    public static void onLogin() {
        latest = null;
        timeoutWarned = false;
        ticksWaiting = 0;
    }

    /** 断线/退出世界时调用。 */
    public static void reset() {
        latest = null;
        timeoutWarned = false;
        ticksWaiting = -1;
    }

    public static ServerCapabilitiesPayload latest() {
        return latest;
    }

    /** 收到服务端能力声明。 */
    public static void accept(ServerCapabilitiesPayload payload) {
        latest = payload;
        ticksWaiting = -1;
        boolean clientDoorClose = StartupConfig.registerDoorCloseCondition();
        if (clientDoorClose != payload.doorCloseCondition()) {
            warn(Component.translatable("create_trains_scheduling.compat.door_close_mismatch",
                    yesNo(clientDoorClose), yesNo(payload.doorCloseCondition())));
        }
        boolean clientCountdown = StartupConfig.registerDepartureCountdown();
        if (clientCountdown != payload.countdownDisplay()) {
            warn(Component.translatable("create_trains_scheduling.compat.countdown_mismatch",
                    yesNo(clientCountdown), yesNo(payload.countdownDisplay())));
        }
    }

    /** 每个客户端 tick 调用；登录后迟迟收不到握手时提示一次。 */
    public static void tick() {
        if (ticksWaiting < 0) {
            return;
        }
        if (++ticksWaiting < HANDSHAKE_TIMEOUT_TICKS) {
            return;
        }
        ticksWaiting = -1;
        if (!timeoutWarned) {
            timeoutWarned = true;
            warn(Component.translatable("create_trains_scheduling.compat.old_server"));
        }
    }

    private static void warn(Component message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(message, false);
        }
    }

    private static Component yesNo(boolean value) {
        return Component.translatable("create_trains_scheduling.command." + (value ? "yes" : "no"));
    }
}
