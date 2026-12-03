// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.display;

import java.util.List;

import com.plants13.createtrainsscheduling.compat.crn.CrnBridge;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import com.simibubi.create.content.trains.schedule.condition.ScheduledDelay;
import com.simibubi.create.content.trains.schedule.condition.TimeOfDayCondition;
import com.simibubi.create.content.trains.schedule.condition.TimedWaitCondition;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

/**
 * 计算列车当前条目的发车倒计时（tick）。
 *
 * <p>仅对可确定的条件给出精确值：调度延迟、一天中的时间、CRN 动态延迟，以及 CRN 列车分离
 * （CRN 用服务端 gameTime 直接计算）。物品/流体/玩家/红石等世界状态条件无法预测，返回未知。
 */
public final class DepartureCountdown {

    /**
     * @param ticks          剩余 tick；未知时为 -1
     * @param exact          是否可精确计算
     * @param blocker        第一个无法计算的条件 id（精确时为空串）
     * @param conditionsDone 条件是否已全部完成（只剩 CRN 的墙钟扣车）；false 时列车还没真正走到发车点
     */
    public record Result(long ticks, boolean exact, String blocker, boolean conditionsDone) {}

    private DepartureCountdown() {}

    /** @return 倒计时；列车不在站台等待时返回 null */
    public static Result compute(Level level, Train train) {
        if (level == null || train == null || train.derailed || train.runtime == null) {
            return null;
        }
        ScheduleRuntime runtime = train.runtime;
        Schedule schedule = runtime.schedule;
        if (schedule == null || runtime.paused || runtime.completed) {
            return null;
        }
        if (runtime.state != ScheduleRuntime.State.POST_TRANSIT) {
            return null;
        }
        if (runtime.currentEntry < 0 || runtime.currentEntry >= schedule.entries.size()) {
            return null;
        }
        ScheduleEntry entry = schedule.entries.get(runtime.currentEntry);
        if (entry.instruction == null || !entry.instruction.supportsConditions()) {
            return new Result(0, true, "", true);
        }
        if (entry.conditions == null || entry.conditions.isEmpty()) {
            return new Result(0, true, "", true);
        }

        // Create 的 conditions 是"行"的列表，行内是一串**顺序**条件（conditionProgress 就是链上的下标），
        // 任一行走完，这个条目就结束。所以到发车的时间 = 各行"当前条件剩余 + 本行剩余条件"里的最小值。
        long holdTicks = Math.max(0L, CrnBridge.trainSeparationHoldTicks(train, entry));
        long bestTicks = -1L;
        for (int column = 0; column < entry.conditions.size(); column++) {
            List<ScheduleWaitCondition> chain = entry.conditions.get(column);
            int progress = progressOf(runtime, column);
            if (progress >= chain.size()) {
                // 这一行已经走完 → 条目马上结束，只剩 CRN 的墙钟扣车
                return new Result(holdTicks, true, "", true);
            }
            ScheduleWaitCondition condition = chain.get(progress);
            Long remaining = remainingTicks(level, train, entry, condition, conditionContext(runtime, column));
            if (remaining == null) {
                return new Result(-1, false, String.valueOf(condition.getId()), false);
            }
            long total = remaining + chainAfter(chain, progress);
            bestTicks = bestTicks < 0 ? total : Math.min(bestTicks, total);
        }
        if (bestTicks < 0) {
            return new Result(0, true, "", true);
        }
        return new Result(Math.max(bestTicks, holdTicks), true, "", false);
    }

    /**
     * 同一条条件链上，当前条件之后还要等多久。
     *
     * <p>例如一条链是"等待 10s → 关门 3s"，在等待阶段就要把后面的 3s 也加进来，
     * 显示成 13s 一路降到 3s，而不是前一段归零时闪一下绿色再跳成 3s。
     *
     * <p>只累加可预测的定时条件；遇到不可预测的（货物 / 红石…）就停止累加，不硬编一个数。
     */
    private static long chainAfter(List<ScheduleWaitCondition> chain, int progress) {
        long sum = 0L;
        for (int i = progress + 1; i < chain.size(); i++) {
            ScheduleWaitCondition next = chain.get(i);
            if (next == null || CrnBridge.isTrainSeparationCondition(next)) {
                // 分隔条件是墙钟约束，不当作"停留时长"累加
                continue;
            }
            if (!(next instanceof TimedWaitCondition timed)) {
                break;
            }
            sum += timed.totalWaitTicks();
        }
        return sum;
    }

    /** 该行当前走到链上的第几个条件。 */
    private static int progressOf(ScheduleRuntime runtime, int column) {
        if (runtime.conditionProgress == null || column >= runtime.conditionProgress.size()) {
            return 0;
        }
        Integer progress = runtime.conditionProgress.get(column);
        return progress == null ? 0 : progress;
    }

    private static CompoundTag conditionContext(ScheduleRuntime runtime, int column) {
        if (runtime.conditionContext != null && column < runtime.conditionContext.size()) {
            return runtime.conditionContext.get(column);
        }
        return new CompoundTag();
    }

    private static Long remainingTicks(Level level, Train train, ScheduleEntry entry, ScheduleWaitCondition condition,
            CompoundTag context) {
        // CRN 列车分离：必须放在 ScheduledDelay 之前判断（它是 ScheduledDelay 的子类）
        if (CrnBridge.isTrainSeparationCondition(condition)) {
            return CrnBridge.trainSeparationHoldTicks(train, entry);
        }
        if (condition instanceof ScheduledDelay delay) {
            int total = context.getInt("TotalTicks");
            int time = context.getInt("Time");
            long totalTicks = total > 0 ? total : delay.totalWaitTicks();
            return Math.max(0, totalTicks - time);
        }
        if (condition instanceof TimeOfDayCondition timeOfDay) {
            return timeOfDayRemaining(level, timeOfDay);
        }
        if (condition instanceof TimedWaitCondition timed) {
            return (long) Math.max(0, timed.totalWaitTicks() - context.getInt("Time"));
        }
        return null;
    }

    private static long timeOfDayRemaining(Level level, TimeOfDayCondition condition) {
        int rotation = condition.getRotation();
        if (rotation <= 0) {
            return 0;
        }
        int dayTime = (int) (level.getDayTime() % rotation);
        CompoundTag data = condition.getData();
        int hour = data.getInt("Hour");
        int minute = data.getInt("Minute");
        int target = (int) ((((hour + 18) % 24) * 1000 + Math.ceil(minute / 60f * 1000)) % rotation);
        int diff = target - dayTime;
        if (diff < 0) {
            diff += rotation;
        }
        return diff;
    }
}
