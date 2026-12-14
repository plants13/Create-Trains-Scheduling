// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.server;

import com.plants13.createtrainsscheduling.CreateTrainsScheduling;
import com.plants13.createtrainsscheduling.audit.AuditLog;
import com.plants13.createtrainsscheduling.compat.crn.CrnBridge;
import com.plants13.createtrainsscheduling.compat.crn.StationDepartureQueue;
import com.plants13.createtrainsscheduling.compat.snr.SnrCompat;
import com.plants13.createtrainsscheduling.dispatch.DirectDispatchTracker;
import com.plants13.createtrainsscheduling.dispatch.SignalOverrideManager;
import com.plants13.createtrainsscheduling.dispatch.OneOffScheduleTracker;
import com.plants13.createtrainsscheduling.network.DispatchNetwork;
import com.plants13.createtrainsscheduling.schedule.DoorCloseGate;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.server.level.ServerPlayer;

/**
 * 服务端事件：注册命令、打印启动自检信息、驱动一次性路线的完成清理。
 */
@EventBusSubscriber(modid = CreateTrainsScheduling.MODID)
public final class ServerEvents {

    private ServerEvents() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        DispatchCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DispatchNetwork.syncPermissions(player);
            DispatchNetwork.sendServerCapabilities(player);
        }
    }

    /** 玩家退出：清掉按玩家保存的 pending token、冷却/节流记录（审查 P2-2）。 */
    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TrainScheduleService.clearExchangeFor(player);
            ScheduleEditorService.clearExchangeFor(player);
            StationDoorRadiusService.clearFor(player.getUUID());
            ServerRateLimits.forget(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        AuditLog.bind(event.getServer());
        // 从世界存档恢复一次性路线的追踪记录（重启后仍能清理已完成的一次性时刻表）
        OneOffScheduleTracker.bind(event.getServer());
        CreateTrainsScheduling.LOGGER.info("[CTS] server started; {}; {}", CrnBridge.describe(), SnrCompat.describe());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        // 所有 per-server 静态状态在这里集中清理；新增缓存时记得登记到这里。
        AuditLog.unbind();
        SignalOverrideManager.clearAll();
        SignalOverrideManager.TICKING.remove();
        StationDepartureQueue.clear();
        DoorCloseGate.clear();
        OneOffScheduleTracker.clear();
        DirectDispatchTracker.clear();
        StationDoorRadiusService.clear();
        TrainScheduleService.clearExchange();
        ScheduleEditorService.clearExchange();
        ServerRateLimits.clear();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        OneOffScheduleTracker.tick(event.getServer());
        DirectDispatchTracker.tick(event.getServer());
    }
}
