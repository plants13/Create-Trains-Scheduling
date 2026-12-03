// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling;

import java.util.function.Supplier;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;
import com.plants13.createtrainsscheduling.display.DepartureCountdownDisplaySource;
import com.plants13.createtrainsscheduling.schedule.ScheduleSelfTest;
import com.plants13.createtrainsscheduling.schedule.condition.DoorCloseDelayCondition;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import com.simibubi.create.Create;

import net.createmod.catnip.data.Pair;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Main entry point of Create: Trains Scheduling.
 *
 * <p>This mod builds on top of Create's train system. The hooks we will mostly work with are
 * {@link Create#RAILWAYS} (the global railway manager) and the schedule/station APIs under
 * {@code com.simibubi.create.content.trains}.
 */
@Mod(CreateTrainsScheduling.MODID)
public class CreateTrainsScheduling {
    public static final String MODID = "create_trains_scheduling";

    public static final Logger LOGGER = LogUtils.getLogger();

    // 不能写成 static final：Mixin 插件可能在本模组构造前就加载这个类，
    // 那时 Create 的 display_source 注册表还没初始化，DeferredHolder 会抛 "Not bootstrapped"。
    public static DeferredRegister<DisplaySource> DISPLAY_SOURCES;
    public static DeferredHolder<DisplaySource, DepartureCountdownDisplaySource> DEPARTURE_COUNTDOWN;

    public CreateTrainsScheduling(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.STARTUP, StartupConfig.SPEC);
        if (StartupConfig.registerDepartureCountdown()) {
            DISPLAY_SOURCES = DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, MODID);
            DEPARTURE_COUNTDOWN = DISPLAY_SOURCES.register("departure_countdown", DepartureCountdownDisplaySource::new);
            DISPLAY_SOURCES.register(modEventBus);
        } else {
            LOGGER.info("[CTS] departure countdown display source is not registered (startup config)");
        }
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::gatherData);

        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
            modContainer.registerConfig(ModConfig.Type.CLIENT, com.plants13.createtrainsscheduling.client.ClientConfig.SPEC);
        }

        // 软依赖：装了 CC:Tweaked 才加载桥接类（不打包、不硬依赖）
        if (net.neoforged.fml.ModList.get()
                .isLoaded("computercraft")) {
            com.plants13.createtrainsscheduling.compat.cc.CcCompat.register(modEventBus);
        }

        runStartupSelfChecks();
    }

    /**
     * 开发期自检钩子（通过 JVM 系统属性开启，正常游戏不会执行）：
     *
     * <ul>
     *   <li>{@code -Dcts.selftest=true}：跑一次 JSON &lt;-&gt; Schedule 往返校验</li>
     *   <li>{@code -Dcts.verifyMixin=true}：强制加载 Navigation 类，验证信号 mixin 注入点是否匹配</li>
     * </ul>
     */
    private void runStartupSelfChecks() {
        if (Boolean.getBoolean("cts.verifyMixin")) {
            for (String className : new String[] {
                    "com.simibubi.create.content.trains.entity.Train",
                    "com.simibubi.create.content.trains.entity.Navigation",
                    "com.simibubi.create.content.trains.signal.SignalBoundary",
                    "com.simibubi.create.content.trains.signal.SignalEdgeGroup"}) {
                try {
                    Class<?> loaded = Class.forName(className);
                    LOGGER.info("[CTS] forced load of {} succeeded (mixin pipeline ran)", loaded.getName());
                } catch (Throwable t) {
                    LOGGER.error("[CTS] forced load of {} failed", className, t);
                }
            }
        }
        if (Boolean.getBoolean("cts.selftest")) {
            ScheduleSelfTest.run(null);
            com.plants13.createtrainsscheduling.compat.crn.CrnVersion.selfTest();
        }
    }

    private void gatherData(final GatherDataEvent event) {
        // 开发期自检：只在 runData 里执行，验证 JSON <-> Schedule 往返无损
        event.getLookupProvider().thenAccept(ScheduleSelfTest::run);
        // 版本号解析自检不需要 registry，直接在这里跑（CI 依赖它的 PASS 行）
        com.plants13.createtrainsscheduling.compat.crn.CrnVersion.selfTest();
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("{} loaded alongside Create {}", MODID, Create.ID);
        if (DEPARTURE_COUNTDOWN != null) {
            DisplaySource.BY_BLOCK.add(AllBlocks.TRACK_STATION.get(), DEPARTURE_COUNTDOWN.get());
        }
        registerScheduleConditions();
        LOGGER.info("Railway manager: {}", Create.RAILWAYS);
    }

    /**
     * 把自定义等待条件挂进 Create 的类型表。
     *
     * <p>{@code Schedule.CONDITION_TYPES} 是公开的可变列表（Create 自己的 registerCondition 是私有的），
     * CRN 等模组也是直接往里加。必须等到 common setup：更早时 Create 的类还没初始化完。
     */
    private static void registerScheduleConditions() {
        if (!StartupConfig.registerDoorCloseCondition()) {
            LOGGER.info("[CTS] schedule condition {} not registered (startup config)", DoorCloseDelayCondition.ID);
            return;
        }
        Pair<ResourceLocation, Supplier<? extends ScheduleWaitCondition>> condition =
                Pair.of(DoorCloseDelayCondition.ID, DoorCloseDelayCondition::new);
        Schedule.CONDITION_TYPES.add(condition);
        LOGGER.info("[CTS] registered schedule condition {}", DoorCloseDelayCondition.ID);
    }
}
