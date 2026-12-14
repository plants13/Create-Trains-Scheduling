// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.schedule;

import java.util.ArrayList;
import java.util.List;

import com.plants13.createtrainsscheduling.CreateTrainsScheduling;
import com.plants13.createtrainsscheduling.schedule.condition.DoorCloseDelayCondition;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import com.simibubi.create.content.trains.schedule.condition.ScheduledDelay;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * 开发期自检：验证 JSON &lt;-&gt; Schedule 往返无损。
 *
 * <p>在 {@code runData}（GatherDataEvent）里执行，因为那时能拿到真实的
 * {@link HolderLookup.Provider}，不需要开客户端/服务器。结果输出到日志。
 *
 * <p>样例覆盖：多条目、循环时刻表、多组条件（条件链：调度延迟 → 关门延迟）、以及校验器本身。
 */
public final class ScheduleSelfTest {

    private ScheduleSelfTest() {}

    public static void run(HolderLookup.Provider registries) {
        // data run 里 common setup 不一定被派发；样例用到 door_close_delay，先幂等登记自定义条件。
        CreateTrainsScheduling.ensureScheduleConditionsRegistered();
        try {
            Schedule original = buildSample(registries);
            CompoundTag originalTag = original.write(registries);

            String json = ScheduleJson.toJsonString(original, registries);
            Schedule parsed = ScheduleJson.fromJsonString(json, registries);
            CompoundTag roundTripTag = parsed.write(registries);

            boolean nbtEqual = originalTag.equals(roundTripTag);
            boolean entryCountEqual = parsed.entries.size() == original.entries.size();

            if (nbtEqual && entryCountEqual) {
                CreateTrainsScheduling.LOGGER.info(
                        "[CTS selftest] schedule JSON round-trip PASS ({} entries, {} chars)",
                        original.entries.size(), json.length());
            } else {
                CreateTrainsScheduling.LOGGER.error(
                        "[CTS selftest] schedule JSON round-trip FAIL (nbtEqual={}, entryCountEqual={})\noriginal: {}\nroundtrip: {}",
                        nbtEqual, entryCountEqual, originalTag, roundTripTag);
            }
        } catch (Throwable t) {
            CreateTrainsScheduling.LOGGER.error("[CTS selftest] schedule JSON round-trip CRASHED", t);
        }

        // 校验器：上面构造的合法样例（含自定义 door_close_delay 与多组条件）必须通过
        try {
            Schedule sample = buildSample(registries);
            CompoundTag tag = sample.write(registries);
            ScheduleJsonValidator.validate(tag);
            CreateTrainsScheduling.LOGGER.info(
                    "[CTS selftest] schedule validator accepts sample PASS ({} entries)", sample.entries.size());
        } catch (Throwable t) {
            CreateTrainsScheduling.LOGGER.error("[CTS selftest] schedule validator accepts sample FAIL", t);
        }
    }

    private static Schedule buildSample(HolderLookup.Provider registries) {
        Schedule schedule = new Schedule();
        schedule.cyclic = true;

        // 条目 1：到站 → 等待 10 秒 → 关门延迟 3 秒（同一条条件链，顺序执行）
        List<ScheduleWaitCondition> chain = new ArrayList<>();
        chain.add(delay(registries, 10));
        DoorCloseDelayCondition door = new DoorCloseDelayCondition();
        door.setData(registries, delayData(3));
        chain.add(door);
        List<List<ScheduleWaitCondition>> conditions = new ArrayList<>();
        conditions.add(chain);
        schedule.entries.add(new ScheduleEntry(destination(registries, "Test Station"), conditions));

        // 条目 2：只有一组调度延迟，验证多条目与第二个条件组
        List<ScheduleWaitCondition> chain2 = new ArrayList<>();
        chain2.add(delay(registries, 5));
        List<List<ScheduleWaitCondition>> conditions2 = new ArrayList<>();
        conditions2.add(chain2);
        schedule.entries.add(new ScheduleEntry(destination(registries, "Second Station"), conditions2));
        return schedule;
    }

    private static ScheduleInstruction destination(HolderLookup.Provider registries, String name) {
        DestinationInstruction instruction = new DestinationInstruction();
        CompoundTag data = new CompoundTag();
        data.putString("Text", name);
        instruction.setData(registries, data);
        return instruction;
    }

    private static ScheduledDelay delay(HolderLookup.Provider registries, int seconds) {
        ScheduledDelay delay = new ScheduledDelay();
        delay.setData(registries, delayData(seconds));
        return delay;
    }

    private static CompoundTag delayData(int seconds) {
        CompoundTag data = new CompoundTag();
        data.putInt("Value", seconds);
        data.putString("TimeUnit", "SECONDS");
        return data;
    }
}
