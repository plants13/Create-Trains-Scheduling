// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.schedule;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.simibubi.create.content.trains.schedule.Schedule;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

/**
 * 时刻表 JSON/NBT 结构校验：合法样例通过；畸形/越界/注入类输入被拒绝。
 *
 * <p>运行在 ModDevGradle 的 JUnit 环境里（本 mod 与 Create 已加载，登记表可用）。
 */
class ScheduleJsonValidatorTest {

    private static final String INSTRUCTION_ID = "create:destination";
    private static final String DELAY_ID = "create:delay";

    private static CompoundTag validSchedule() {
        CompoundTag schedule = new CompoundTag();
        ListTag entries = new ListTag();

        CompoundTag entry = new CompoundTag();
        entry.put("Instruction", validInstruction());
        entry.put("Conditions", columnsOf(columnOf(delayCondition())));
        entries.add(entry);
        schedule.put("Entries", entries);
        return schedule;
    }

    private static CompoundTag validInstruction() {
        CompoundTag instruction = new CompoundTag();
        instruction.putString("Id", INSTRUCTION_ID);
        CompoundTag data = new CompoundTag();
        data.putString("Text", "Test Station");
        instruction.put("Data", data);
        return instruction;
    }

    private static CompoundTag delayCondition() {
        CompoundTag delay = new CompoundTag();
        delay.putString("Id", DELAY_ID);
        delay.putInt("Value", 5);
        delay.putString("TimeUnit", "SECONDS");
        return delay;
    }

    private static ListTag columnOf(CompoundTag... conditions) {
        ListTag column = new ListTag();
        for (CompoundTag condition : conditions) {
            column.add(condition);
        }
        return column;
    }

    private static ListTag columnsOf(ListTag... columns) {
        ListTag list = new ListTag();
        for (ListTag column : columns) {
            list.add(column);
        }
        return list;
    }

    @Test
    void acceptsWellFormedSchedule() {
        assertDoesNotThrow(() -> ScheduleJsonValidator.validate(validSchedule()));
    }

    @Test
    void acceptsDoorCloseDelayConditionBecauseItIsRegistered() {
        // 本 mod 在 common setup 里注册了 door_close_delay；它必须被校验器视为已知条件
        CompoundTag schedule = validSchedule();
        CompoundTag entry = schedule.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0);
        CompoundTag door = new CompoundTag();
        door.putString("Id", "create_trains_scheduling:door_close_delay");
        door.putInt("Value", 3);
        door.putString("TimeUnit", "SECONDS");
        ListTag column = (ListTag) entry.getList("Conditions", Tag.TAG_LIST)
                .get(0);
        column.add(door);
        assertDoesNotThrow(() -> ScheduleJsonValidator.validate(schedule));
    }

    @Test
    void rejectsNullTag() {
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(null));
    }

    @Test
    void rejectsEmptySchedule() {
        assertThrows(ScheduleJsonValidator.ValidationException.class,
                () -> ScheduleJsonValidator.validate(new CompoundTag()));
        CompoundTag empty = new CompoundTag();
        empty.put("Entries", new ListTag());
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(empty));
    }

    @Test
    void rejectsMissingInstructionAndUnknownInstruction() {
        CompoundTag schedule = validSchedule();
        schedule.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .remove("Instruction");
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(schedule));

        CompoundTag unknown = validSchedule();
        unknown.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getCompound("Instruction")
                .putString("Id", "create:no_such_instruction");
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(unknown));
    }

    @Test
    void rejectsMalformedInstructionId() {
        CompoundTag schedule = validSchedule();
        schedule.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getCompound("Instruction")
                .putString("Id", "not a valid id !!");
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(schedule));
    }

    @Test
    void rejectsUnknownCondition() {
        CompoundTag schedule = validSchedule();
        schedule.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getList("Conditions", Tag.TAG_LIST)
                .getList(0)
                .getCompound(0)
                .putString("Id", "create:no_such_condition");
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(schedule));
    }

    @Test
    void rejectsTooManyEntries() {
        CompoundTag schedule = new CompoundTag();
        ListTag entries = new ListTag();
        for (int i = 0; i < ScheduleJsonValidator.MAX_ENTRIES + 1; i++) {
            CompoundTag entry = new CompoundTag();
            entry.put("Instruction", validInstruction());
            entries.add(entry);
        }
        schedule.put("Entries", entries);
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(schedule));
    }

    @Test
    void acceptsMaximumEntries() {
        CompoundTag schedule = new CompoundTag();
        ListTag entries = new ListTag();
        for (int i = 0; i < ScheduleJsonValidator.MAX_ENTRIES; i++) {
            CompoundTag entry = new CompoundTag();
            entry.put("Instruction", validInstruction());
            entries.add(entry);
        }
        schedule.put("Entries", entries);
        assertDoesNotThrow(() -> ScheduleJsonValidator.validate(schedule));
    }

    @Test
    void rejectsTooManyColumnsAndTooManyConditionsPerColumn() {
        CompoundTag manyColumns = validSchedule();
        ListTag columns = manyColumns.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getList("Conditions", Tag.TAG_LIST);
        while (columns.size() <= ScheduleJsonValidator.MAX_CONDITION_COLUMNS) {
            columns.add(columnOf(delayCondition()));
        }
        assertThrows(ScheduleJsonValidator.ValidationException.class,
                () -> ScheduleJsonValidator.validate(manyColumns));

        CompoundTag longColumn = validSchedule();
        ListTag column = longColumn.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getList("Conditions", Tag.TAG_LIST)
                .getList(0);
        while (column.size() <= ScheduleJsonValidator.MAX_CONDITIONS_PER_COLUMN) {
            column.add(delayCondition());
        }
        assertThrows(ScheduleJsonValidator.ValidationException.class,
                () -> ScheduleJsonValidator.validate(longColumn));
    }

    @Test
    void rejectsFormattingCodesControlCharactersAndOverlongStrings() {
        for (String bad : new String[] { "bad\u00a7text", "bad\u0007text", "line\nbreak" }) {
            CompoundTag schedule = validSchedule();
            schedule.getList("Entries", Tag.TAG_COMPOUND)
                    .getCompound(0)
                    .getCompound("Instruction")
                    .getCompound("Data")
                    .putString("Text", bad);
            assertThrows(ScheduleJsonValidator.ValidationException.class,
                    () -> ScheduleJsonValidator.validate(schedule), "should reject: " + bad);
        }

        CompoundTag longText = validSchedule();
        longText.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getCompound("Instruction")
                .getCompound("Data")
                .putString("Text", "x".repeat(ScheduleJsonValidator.MAX_STRING_LENGTH + 1));
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(longText));

        // 边界：256 个字符可以通过
        CompoundTag atLimit = validSchedule();
        atLimit.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getCompound("Instruction")
                .getCompound("Data")
                .putString("Text", "x".repeat(ScheduleJsonValidator.MAX_STRING_LENGTH));
        assertDoesNotThrow(() -> ScheduleJsonValidator.validate(atLimit));
    }

    @Test
    void rejectsOverlyDeepNesting() {
        CompoundTag schedule = validSchedule();
        CompoundTag data = schedule.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getCompound("Instruction")
                .getCompound("Data");
        CompoundTag cursor = data;
        for (int i = 0; i < ScheduleJsonValidator.MAX_DEPTH + 2; i++) {
            CompoundTag child = new CompoundTag();
            cursor.put("n", child);
            cursor = child;
        }
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(schedule));
    }

    @Test
    void rejectsTooManyNodes() {
        CompoundTag schedule = validSchedule();
        CompoundTag data = schedule.getList("Entries", Tag.TAG_COMPOUND)
                .getCompound(0)
                .getCompound("Instruction")
                .getCompound("Data");
        ListTag huge = new ListTag();
        for (int i = 0; i < ScheduleJsonValidator.MAX_NODES; i++) {
            huge.add(IntTag.valueOf(i));
        }
        data.put("Huge", huge);
        assertThrows(ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(schedule));
    }

    @Test
    void validationExceptionCarriesMessage() {
        ScheduleJsonValidator.ValidationException e = assertThrows(
                ScheduleJsonValidator.ValidationException.class, () -> ScheduleJsonValidator.validate(null));
        assertNotNull(e.message());
    }

    @Test
    void createInstructionListIsUsableInTestEnvironment() {
        // 防回归：如果 Create 的指令表在测试环境里是空的，上面的"未知指令"测试会误判通过
        org.junit.jupiter.api.Assertions.assertTrue(
                Schedule.INSTRUCTION_TYPES.stream()
                        .anyMatch(pair -> pair.getFirst()
                                .toString()
                                .equals(INSTRUCTION_ID)));
    }
}
