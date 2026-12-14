// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.plants13.createtrainsscheduling.Config;
import com.plants13.createtrainsscheduling.CreateTrainsScheduling;
import com.plants13.createtrainsscheduling.audit.AuditLog;
import com.plants13.createtrainsscheduling.dispatch.DispatchService;
import com.plants13.createtrainsscheduling.dispatch.OneOffScheduleTracker;
import com.plants13.createtrainsscheduling.dispatch.SignalOverrideManager;
import com.plants13.createtrainsscheduling.network.DispatchNetwork;
import com.plants13.createtrainsscheduling.permissions.ModPermission;
import com.plants13.createtrainsscheduling.permissions.PermissionManager;
import com.plants13.createtrainsscheduling.schedule.RouteBuilder;
import com.plants13.createtrainsscheduling.schedule.ScheduleSelfTest;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.station.GlobalStation;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * 开发/调度用命令：{@code /cts ...}
 *
 * <p>所有面向玩家的文本都走语言文件（{@code lang/en_us.json}、{@code lang/zh_cn.json}）。
 */
public final class DispatchCommands {

    private static final String PREFIX = "create_trains_scheduling.command.";

    private static final SimpleCommandExceptionType TRAIN_NOT_FOUND =
            new SimpleCommandExceptionType(Component.translatable(PREFIX + "train_not_found"));
    private static final SimpleCommandExceptionType NO_CONDUCTOR =
            new SimpleCommandExceptionType(Component.translatable(PREFIX + "route.no_conductor"));
    private static final SimpleCommandExceptionType NO_STATIONS =
            new SimpleCommandExceptionType(Component.translatable(PREFIX + "route.no_stations"));

    private DispatchCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("cts")
                // 诊断命令会写日志/跑自检：仅 OP 可用，并限频
                .then(Commands.literal("selftest")
                        .requires(source -> source.hasPermission(2))
                        .executes(DispatchCommands::selftest))
                // 只读命令：任何玩家可用（既定设计），但有限频（审查 P2-2）
                .then(Commands.literal("trains")
                        .executes(DispatchCommands::listTrains))
                .then(Commands.literal("stations")
                        .executes(DispatchCommands::listStations))
                .then(Commands.literal("getcrn")
                        .executes(ScheduleEditorService::getCatalog))
                .then(Commands.literal("getsch")
                        .executes(ScheduleEditorService::getHeldSchedule))
                .then(Commands.literal("writesch")
                        .executes(ScheduleEditorService::requestWrite))
                .then(Commands.literal("override")
                        .then(Commands.argument("train", StringArgumentType.string())
                                // 默认：事件制（通过下一个信号后立即失效）
                                .executes(ctx -> override(ctx, 0))
                                // 也可指定 ticks，改为时间制
                                .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 72000))
                                        .executes(ctx -> override(ctx,
                                                IntegerArgumentType.getInteger(ctx, "ticks"))))))
                .then(Commands.literal("route")
                        .then(Commands.argument("train", StringArgumentType.string())
                                .then(Commands.argument("stations", StringArgumentType.greedyString())
                                        .executes(DispatchCommands::route))))
                .then(Commands.literal("clear")
                        .then(Commands.argument("train", StringArgumentType.string())
                                .executes(DispatchCommands::clear)))
                .then(Commands.literal("perm")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("grant")
                                .then(Commands.argument("player", StringArgumentType.string())
                                        .then(Commands.argument("permission", StringArgumentType.word())
                                                .executes(ctx -> changePermission(ctx, true)))))
                        .then(Commands.literal("revoke")
                                .then(Commands.argument("player", StringArgumentType.string())
                                        .then(Commands.argument("permission", StringArgumentType.word())
                                                .executes(ctx -> changePermission(ctx, false)))))
                        .then(Commands.literal("list")
                                .executes(ctx -> listPermissions(ctx, null))
                                .then(Commands.argument("player", StringArgumentType.string())
                                        .executes(ctx -> listPermissions(ctx,
                                                StringArgumentType.getString(ctx, "player")))))));
    }

    private static int selftest(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (!allowCommand(source, "selftest")) {
            return 0;
        }
        ScheduleSelfTest.run(source.getServer().registryAccess());
        source.sendSuccess(() -> Component.translatable(PREFIX + "selftest.done"), true);
        return 1;
    }

    private static int listTrains(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (!allowCommand(source, "trains")) {
            return 0;
        }
        if (Create.RAILWAYS.trains.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(PREFIX + "trains.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(PREFIX + "trains.header",
                Create.RAILWAYS.trains.size()), false);
        for (Train train : Create.RAILWAYS.trains.values()) {
            String name = train.name == null ? train.id.toString() : train.name.getString();
            boolean conductor = train.hasForwardConductor() || train.hasBackwardConductor();
            boolean hasSchedule = train.runtime.getSchedule() != null;
            Component overrideDesc = overrideDescription(train);
            source.sendSuccess(() -> Component.translatable(PREFIX + "trains.entry",
                    name,
                    yesNo(conductor),
                    yesNo(hasSchedule),
                    overrideDesc), false);
        }
        return 1;
    }

    private static int listStations(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (!allowCommand(source, "stations")) {
            return 0;
        }
        Set<String> names = new TreeSet<>();
        for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values()) {
            for (GlobalStation station : graph.getPoints(EdgePointType.STATION)) {
                if (station.name != null && !station.name.isBlank()) {
                    names.add(station.name);
                }
            }
        }
        String joined = names.toString();
        source.sendSuccess(() -> Component.translatable(PREFIX + "stations", names.size(), joined), false);
        return 1;
    }

    private static int override(CommandContext<CommandSourceStack> ctx, int durationTicks)
            throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!requirePermission(source, ModPermission.OVERRIDE)) {
            return 0;
        }
        Train train = findTrain(source, StringArgumentType.getString(ctx, "train"));
        if (durationTicks <= 0) {
            SignalOverrideManager.grantNextSignal(train);
            AuditLog.record(source.getPlayer(), "override", train.id, "next_signal", true);
            source.sendSuccess(() -> Component.translatable(PREFIX + "override.success.next_signal",
                    train.name.getString()), true);
        } else {
            SignalOverrideManager.grantTimed(train, durationTicks);
            AuditLog.record(source.getPlayer(), "override", train.id, "timed_ticks=" + durationTicks, true);
            source.sendSuccess(() -> Component.translatable(PREFIX + "override.success.timed",
                    train.name.getString(), durationTicks, durationTicks / 20.0), true);
        }
        return 1;
    }

    private static int route(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!requirePermission(source, ModPermission.DISPATCH)) {
            return 0;
        }
        Train train = findTrain(source, StringArgumentType.getString(ctx, "train"));
        if (!train.hasForwardConductor() && !train.hasBackwardConductor()) {
            throw NO_CONDUCTOR.create();
        }
        List<String> stations = parseStations(StringArgumentType.getString(ctx, "stations"));
        int maxRouteStations = Config.maxRouteStations();
        if (stations.size() > maxRouteStations) {
            throw new SimpleCommandExceptionType(Component.translatable(PREFIX + "route.too_many", maxRouteStations)).create();
        }
        if (stations.isEmpty()) {
            throw NO_STATIONS.create();
        }

        // 单站：交给调度服务，重名时自动退化到"按站点对象的精确导航"
        if (stations.size() == 1) {
            GlobalStation target = findStation(train, stations.get(0));
            if (target == null) {
                throw new SimpleCommandExceptionType(
                        Component.translatable(PREFIX + "route.station_not_found", stations.get(0))).create();
            }
            DispatchService.Result result = DispatchService.setDestination(
                    source.getServer().registryAccess(), train, target);
            source.sendSuccess(() -> result.message(), true);
            return result.success() ? 1 : 0;
        }

        // 多站：原生时刻表按名字匹配，任何一段有歧义都不允许（避免去错站）
        for (String station : stations) {
            if (DispatchService.isAmbiguous(train, station)) {
                throw new SimpleCommandExceptionType(
                        Component.translatable(PREFIX + "route.ambiguous", station)).create();
            }
        }

        // 与地图"规划进路"（DispatchService.setRoute）保持一致：装了 SnR 时中间站为途经点（通过不停车）
        Schedule schedule = RouteBuilder.oneOff(source.getServer().registryAccess(), stations, true);
        train.runtime.setSchedule(schedule, true);
        OneOffScheduleTracker.markDispatched(train);
        source.sendSuccess(() -> Component.translatable(PREFIX + "route.success",
                train.name.getString(), String.join(" -> ", stations)), true);
        return 1;
    }

    /** 只读命令限频；被限频时回复提示并返回 false。 */
    private static boolean allowCommand(CommandSourceStack source, String key) {
        if (ServerRateLimits.tryCommand(source, key)) {
            return true;
        }
        source.sendFailure(Component.translatable("create_trains_scheduling.command.throttled"));
        return false;
    }

    private static boolean requirePermission(CommandSourceStack source, ModPermission permission) {
        ServerPlayer player = source.getPlayer();
        if (player == null || PermissionManager.has(player, permission)) {
            return true;
        }
        source.sendFailure(Component.translatable("create_trains_scheduling.network.no_permission",
                permission.id()));
        return false;
    }

    private static int changePermission(CommandContext<CommandSourceStack> ctx, boolean grant)
            throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        String name = StringArgumentType.getString(ctx, "player");
        String permissionId = StringArgumentType.getString(ctx, "permission");
        ModPermission permission = ModPermission.byId(permissionId);
        if (permission == null) {
            throw new SimpleCommandExceptionType(
                    Component.translatable(PREFIX + "perm.unknown", permissionId)).create();
        }
        UUID target = resolvePlayer(source, name);
        if (target == null) {
            throw new SimpleCommandExceptionType(
                    Component.translatable(PREFIX + "perm.player_not_found", name)).create();
        }
        if (grant) {
            PermissionManager.grant(source.getServer(), target, permission);
        } else {
            PermissionManager.revoke(source.getServer(), target, permission);
        }
        ServerPlayer online = source.getServer().getPlayerList().getPlayer(target);
        if (online != null) {
            DispatchNetwork.syncPermissions(online);
        }
        source.sendSuccess(() -> Component.translatable(PREFIX + (grant ? "perm.granted" : "perm.revoked"),
                name, permission.id()), true);
        return 1;
    }

    private static int listPermissions(CommandContext<CommandSourceStack> ctx, String name)
            throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (name != null) {
            UUID target = resolvePlayer(source, name);
            if (target == null) {
                throw new SimpleCommandExceptionType(
                        Component.translatable(PREFIX + "perm.player_not_found", name)).create();
            }
            String joined = joinPermissions(PermissionManager.permissionsOf(source.getServer(), target));
            source.sendSuccess(() -> Component.translatable(PREFIX + "perm.list.one", name, joined), false);
            return 1;
        }
        var all = PermissionManager.data(source.getServer()).all();
        source.sendSuccess(() -> Component.translatable(PREFIX + "perm.list.header", all.size()), false);
        all.forEach((uuid, permissions) -> {
            String joined = joinPermissions(permissions);
            source.sendSuccess(() -> Component.literal(uuid + " -> " + joined), false);
        });
        return 1;
    }

    private static String joinPermissions(java.util.Set<ModPermission> permissions) {
        return permissions.isEmpty() ? "-"
                : permissions.stream().map(ModPermission::id).sorted().reduce((a, b) -> a + ", " + b).orElse("-");
    }

    private static UUID resolvePlayer(CommandSourceStack source, String name) {
        ServerPlayer online = source.getServer().getPlayerList().getPlayerByName(name);
        if (online != null) {
            return online.getUUID();
        }
        return source.getServer().getProfileCache().get(name).map(com.mojang.authlib.GameProfile::getId).orElse(null);
    }

    private static GlobalStation findStation(Train train, String name) {
        if (train.graph == null || name == null) {
            return null;
        }
        for (GlobalStation station : train.graph.getPoints(EdgePointType.STATION)) {
            if (name.equals(station.name)) {
                return station;
            }
        }
        return null;
    }

    private static int clear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!requirePermission(source, ModPermission.SCHEDULE)) {
            return 0;
        }
        Train train = findTrain(source, StringArgumentType.getString(ctx, "train"));
        DispatchService.Result result = DispatchService.setScheduleEnabled(train, false);
        AuditLog.record(source.getPlayer(), "disable_schedule", train.id, "ok=" + result.success(), result.success());
        source.sendSuccess(result::message, true);
        return result.success() ? 1 : 0;
    }

    private static Component overrideDescription(Train train) {
        if (SignalOverrideManager.hasNextSignalGrant(train)) {
            return Component.translatable(PREFIX + "override.mode.next_signal");
        }
        long remaining = SignalOverrideManager.remaining(train);
        if (remaining > 0L) {
            return Component.translatable(PREFIX + "override.mode.timed", remaining / 20.0);
        }
        return Component.translatable(PREFIX + "override.mode.none");
    }

    private static Component yesNo(boolean value) {
        return Component.translatable(PREFIX + (value ? "yes" : "no"));
    }

    private static List<String> parseStations(String spec) {
        List<String> result = new ArrayList<>();
        for (String part : spec.split(",")) {
            String name = part.trim();
            if (!name.isEmpty()) {
                result.add(name);
            }
        }
        return result;
    }

    /**
     * 按 UUID 或车名精确查找列车。
     *
     * <p>UUID 优先；车名必须唯一，存在重名列车时拒绝执行（不做模糊匹配，避免误操作到其他列车）。
     */
    private static Train findTrain(CommandSourceStack source, String name) throws CommandSyntaxException {
        String needle = name.trim();
        List<Train> byName = new ArrayList<>();
        for (Train train : Create.RAILWAYS.trains.values()) {
            if (needle.equalsIgnoreCase(train.id.toString())) {
                return train;
            }
            if (train.name != null && needle.equalsIgnoreCase(train.name.getString())) {
                byName.add(train);
            }
        }
        if (byName.size() == 1) {
            return byName.get(0);
        }
        if (byName.size() > 1) {
            CreateTrainsScheduling.LOGGER.warn("[CTS] ambiguous train name '{}' ({} matches), refusing", needle, byName.size());
            throw new SimpleCommandExceptionType(
                    Component.translatable(PREFIX + "train_ambiguous", needle, byName.size())).create();
        }
        CreateTrainsScheduling.LOGGER.warn("[CTS] train not found: {}", needle);
        throw TRAIN_NOT_FOUND.create();
    }
}
