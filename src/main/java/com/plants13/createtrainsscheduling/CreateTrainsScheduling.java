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
     *   <li>{@code -Dcts.selftest=true}：启动早期跑 CRN 版本解析自检；JSON 往返 + 校验器自检在
     *       {@code runData}（GatherDataEvent，条件类型已注册）里跑</li>
     *   <li>{@code -Dcts.verifyMixin=true}：强制加载全部<b>服务端可加载</b>的 mixin 目标类，
     *       让注入点不匹配在启动阶段就暴露（{@code defaultRequire=1}）。客户端专用的
     *       {@code StationScreen} / Xaero {@code GuiMap} 目标无法在 data run 里验证。</li>
     * </ul>
     */
    private void runStartupSelfChecks() {
        if (Boolean.getBoolean("cts.verifyMixin")) {
            for (String className : new String[] {
                    "com.simibubi.create.content.trains.entity.Train",
                    "com.simibubi.create.content.trains.entity.Navigation",
                    "com.simibubi.create.content.trains.signal.SignalBoundary",
                    "com.simibubi.create.content.trains.signal.SignalEdgeGroup",
                    "com.simibubi.create.content.trains.schedule.ScheduleRuntime",
                    "com.simibubi.create.content.decoration.slidingDoor.SlidingDoorMovementBehaviour"}) {
                try {
                    Class<?> loaded = Class.forName(className);
                    LOGGER.info("[CTS] forced load of {} succeeded (mixin pipeline ran)", loaded.getName());
                } catch (Throwable t) {
                    LOGGER.error("[CTS] forced load of {} failed", className, t);
                }
            }
        }
        if (Boolean.getBoolean("cts.selftest")) {
            // 注意：这里还在 mod 构造阶段，Create 的条件类型表与 door_close_delay 都还没登记
            // （commonSetup / GatherDataEvent 之后才齐全），所以只跑不依赖登记表的 CRN 版本解析自检。
            // JSON 往返与校验器自检在 gatherData 里跑（那时条件类型已注册）——见 {@link #gatherData}。
            com.plants13.createtrainsscheduling.compat.crn.CrnVersion.selfTest();
        }
    }

    private void gatherData(final GatherDataEvent event) {
        // 开发期自检：只在 runData 里执行，验证 JSON <-> Schedule 往返无损 + 校验器。
        // 必须在这里跑而不是 mod 构造阶段：此时 commonSetup 已登记 door_close_delay 条件类型。
        // lookupProvider 在事件触发时可能尚未完成，用 getNow 尽力取；本自检样例不依赖动态注册表，
        // 取不到（null）也能完成往返比较。
        ScheduleSelfTest.run(event.getLookupProvider()
                .getNow(null));
        // 版本号解析自检不需要 registry（CI 依赖它的 PASS 行）
        com.plants13.createtrainsscheduling.compat.crn.CrnVersion.selfTest();
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        LOGGER.info("{} loaded alongside Create {}", MODID, Create.ID);
        if (DEPARTURE_COUNTDOWN != null) {
            DisplaySource.BY_BLOCK.add(AllBlocks.TRACK_STATION.get(), DEPARTURE_COUNTDOWN.get());
        }
        ensureScheduleConditionsRegistered();
        LOGGER.info("Railway manager: {}", Create.RAILWAYS);
    }

    /**
     * 把自定义等待条件挂进 Create 的类型表（幂等）。
     *
     * <p>{@code Schedule.CONDITION_TYPES} 是公开的可变列表（Create 自己的 registerCondition 是私有的），
     * CRN 等模组也是直接往里加。必须等到 common setup：更早时 Create 的类还没初始化完。
     *
     * <p>自检（{@code runData}）里 common setup 不一定会被派发，所以 {@link ScheduleSelfTest} 也会调用本方法；
     * 重复调用不会重复登记。
     */
    public static void ensureScheduleConditionsRegistered() {
        if (!StartupConfig.registerDoorCloseCondition()) {
            LOGGER.info("[CTS] schedule condition {} not registered (startup config)", DoorCloseDelayCondition.ID);
            return;
        }
        for (Pair<ResourceLocation, Supplier<? extends ScheduleWaitCondition>> existing : Schedule.CONDITION_TYPES) {
            if (DoorCloseDelayCondition.ID.equals(existing.getFirst())) {
                return;
            }
        }
        Pair<ResourceLocation, Supplier<? extends ScheduleWaitCondition>> condition =
                Pair.of(DoorCloseDelayCondition.ID, DoorCloseDelayCondition::new);
        Schedule.CONDITION_TYPES.add(condition);
        LOGGER.info("[CTS] registered schedule condition {}", DoorCloseDelayCondition.ID);
    }
}
