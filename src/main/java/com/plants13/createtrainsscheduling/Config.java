// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common config of Create: Trains Scheduling.
 */
public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue DEBUG_LOGGING = BUILDER
            .comment("Log extra information about train schedule handling")
            .define("debugLogging", false);

    /**
     * "强制放行"授权组。
     *
     * <p>OP 始终允许；这里列出的玩家（名称或 UUID）即使不是 OP 也允许强制放行。
     */
    public static final ModConfigSpec.ConfigValue<List<? extends String>> FORCE_RELEASE_PLAYERS = BUILDER
            .comment("Players (name or UUID) allowed to force-release a train through a red signal. OPs always can.")
            .defineListAllowEmpty("forceReleasePlayers", List.of(), () -> "", o -> o instanceof String);

    public static final ModConfigSpec.IntValue MAX_ROUTE_STATIONS = BUILDER
            .comment("Maximum number of stations in a single route (command or map dispatch)")
            .defineInRange("maxRouteStations", 64, 1, 512);

    static final ModConfigSpec SPEC = BUILDER.build();

    /** 调试日志开关，配置不可用时退回 false。 */
    public static boolean debugLogging() {
        return ConfigAccess.get(DEBUG_LOGGING, false);
    }

    /** 单次进路最大车站数，配置不可用时退回 64。 */
    public static int maxRouteStations() {
        return ConfigAccess.get(MAX_ROUTE_STATIONS, 64);
    }
}
