// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.dispatch;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 一次性路线的持久化追踪记录（审查 P2-2）。
 *
 * <p>以前 {@link OneOffScheduleTracker} 只在内存里记列车 UUID；服务器重启后记录丢失，
 * 已跑完的一次性时刻表会像 Create 原版一样留在车上（{@code paused=true, completed=true}）。
 * 现在把被追踪的列车 UUID 存进世界存档，重启后继续清理。
 */
public class OneOffScheduleData extends SavedData {

    public static final String DATA_NAME = "create_trains_scheduling_oneoff";

    private final Set<UUID> active = new HashSet<>();

    public static OneOffScheduleData create() {
        return new OneOffScheduleData();
    }

    public static OneOffScheduleData load(CompoundTag tag, HolderLookup.Provider registries) {
        OneOffScheduleData data = new OneOffScheduleData();
        ListTag list = tag.getList("Active", Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            try {
                data.active.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {
                // 损坏的条目跳过
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (UUID id : active) {
            list.add(StringTag.valueOf(id.toString()));
        }
        tag.put("Active", list);
        return tag;
    }

    public Set<UUID> active() {
        return active;
    }

    public void add(UUID id) {
        if (id != null && active.add(id)) {
            setDirty();
        }
    }

    public void remove(UUID id) {
        if (id != null && active.remove(id)) {
            setDirty();
        }
    }
}
