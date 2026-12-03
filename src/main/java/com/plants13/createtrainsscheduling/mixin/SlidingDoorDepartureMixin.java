// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.plants13.createtrainsscheduling.schedule.DoorCloseGate;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.decoration.slidingDoor.DoorControlBehaviour;
import com.simibubi.create.content.decoration.slidingDoor.SlidingDoorMovementBehaviour;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;

/**
 * "关门后发车"：条件要求的关门窗口内，车站不让车门自动打开。
 *
 * <p>只收窄 {@code shouldOpenAt} 的结果（与 F7 门半径同样的注入点），因此只影响车站的自动开/关门；
 * 电梯没有 {@link CarriageContraptionEntity}，不受影响；玩家手动开关门也不经过这里。
 */
@Mixin(value = SlidingDoorMovementBehaviour.class, remap = false)
public class SlidingDoorDepartureMixin {

    @Inject(method = "shouldOpenAt", at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void cts$keepDoorsClosedForDeparture(DoorControlBehaviour controller, MovementContext context,
            CallbackInfoReturnable<Boolean> callback) {
        if (!Boolean.TRUE.equals(callback.getReturnValue())) {
            return;
        }
        if (context == null || context.world == null || context.contraption == null) {
            return;
        }
        if (!(context.contraption.entity instanceof CarriageContraptionEntity carriageEntity)) {
            return;
        }
        Carriage carriage = carriageEntity.getCarriage();
        if (carriage == null) {
            return;
        }
        Train train = carriage.train;
        if (train == null) {
            return;
        }
        if (DoorCloseGate.isHeld(train, context.world.getGameTime())) {
            callback.setReturnValue(false);
        }
    }
}
