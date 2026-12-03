// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.schedule.condition;

import com.plants13.createtrainsscheduling.CreateTrainsScheduling;
import com.plants13.createtrainsscheduling.schedule.DoorCloseGate;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.condition.ScheduledDelay;

import net.createmod.catnip.data.Pair;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * "关门后等待一段时间再发车"的等待条件。
 *
 * <p>语义与 Create 自带的调度延迟完全一致（继承 {@link ScheduledDelay}，配置界面也一样），
 * 区别只有一点：条件求值期间会要求车门保持关闭，所以列车会在关闭车门后再等这段时间才发车。
 *
 * <p>典型用法：把它放在时刻表条目的**最后一组**条件里。Create 是"前一组满足后才评估后一组"，
 * 因此前面的上下客/等待条件都满足后，才会关门、再等这几秒，然后离站。
 *
 * <p>默认值沿用父类：5 秒。
 */
public class DoorCloseDelayCondition extends ScheduledDelay {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            CreateTrainsScheduling.MODID, "door_close_delay");

    private static final String LANG = CreateTrainsScheduling.MODID + ".condition.door_close_delay.";

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    /**
     * 先让车门保持关闭，再走父类的延迟计时。
     *
     * <p>父类把进度写在条件的 {@code context} 里（{@code Time}），所以这里只需要在"还没完成"时续期、
     * 完成时多压一小段，逻辑与父类的计时互不干扰。
     */
    @Override
    public boolean tickCompletion(Level level, Train train, CompoundTag context) {
        boolean done = super.tickCompletion(level, train, context);
        if (level == null || level.isClientSide || train == null) {
            return done;
        }
        long gameTime = level.getGameTime();
        if (done) {
            // 条件已完成，列车即将离站：继续压一小段，避免起步瞬间车门重新打开
            DoorCloseGate.holdAfterDeparture(train, gameTime);
        } else {
            DoorCloseGate.hold(train, gameTime);
        }
        return done;
    }

    @Override
    public Pair<ItemStack, Component> getSummary() {
        // 用列车门的物品图标，和 Create 自带的"调度延迟"区分开
        return Pair.of(new ItemStack(AllBlocks.TRAIN_DOOR.get()),
                Component.translatable(LANG + "summary", formatTime(true)));
    }

    @Override
    public MutableComponent getWaitingStatus(Level level, Train train, CompoundTag context) {
        return Component.translatable(LANG + "status", formatTime(false));
    }
}
