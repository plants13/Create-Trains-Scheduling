// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

/**
 * NbtJson 的纯逻辑测试（不开游戏）：核心契约是"带类型标记、往返无损、拒绝危险/畸形输入"。
 */
class NbtJsonTest {

    /** 先过一遍 JSON 文本，确保给外部编辑器的字符串也表示无损。 */
    private static Tag viaText(Tag tag) {
        String text = NbtJson.toJson(tag)
                .toString();
        return NbtJson.fromJson(JsonParser.parseString(text));
    }

    @Test
    void allPrimitiveTypesRoundTripThroughJsonText() {
        CompoundTag tag = new CompoundTag();
        tag.putByte("b", (byte) -7);
        tag.putShort("s", (short) 1234);
        tag.putInt("i", 42);
        tag.putLong("l", 9007199254740993L); // > 2^53：不能被当成 double 丢精度
        tag.putFloat("f", 1.5f);
        tag.putDouble("d", 3.141592653589793d);
        tag.putString("str", "车站 A -> 车站 B");

        CompoundTag roundTrip = (CompoundTag) viaText(tag);
        assertEquals(tag, roundTrip);
        assertEquals(Tag.TAG_LONG, roundTrip.get("l")
                .getId());
        assertEquals(9007199254740993L, roundTrip.getLong("l"));
        assertEquals(Tag.TAG_FLOAT, roundTrip.get("f")
                .getId());
        assertEquals(Tag.TAG_BYTE, roundTrip.get("b")
                .getId());
    }

    @Test
    void arraysAndNestedListsRoundTrip() {
        CompoundTag tag = new CompoundTag();
        tag.put("bytes", new ByteArrayTag(new byte[] { 1, -2, 127 }));
        tag.put("ints", new IntArrayTag(new int[] { 0, 1, -1, Integer.MAX_VALUE }));
        tag.put("longs", new LongArrayTag(new long[] { Long.MIN_VALUE, 0L, Long.MAX_VALUE }));

        ListTag list = new ListTag();
        list.add(StringTag.valueOf("a"));
        list.add(StringTag.valueOf("b"));
        CompoundTag nested = new CompoundTag();
        nested.put("child", list);
        nested.put("empty", new CompoundTag());
        tag.put("nested", nested);
        // 空列表会成为 TAG_End 类型：必须仍能往返
        tag.put("emptyList", new ListTag());

        CompoundTag roundTrip = (CompoundTag) viaText(tag);
        assertEquals(tag, roundTrip);
        assertEquals(3, roundTrip.getByteArray("bytes").length);
        assertEquals(4, roundTrip.getIntArray("ints").length);
        assertEquals(3, roundTrip.getLongArray("longs").length);
    }

    @Test
    void floatSpecialValuesSurvive() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("nan", Double.NaN);
        tag.putDouble("inf", Double.POSITIVE_INFINITY);
        tag.putFloat("nf", Float.NEGATIVE_INFINITY);
        // 非有限浮点数不走 JSON 文本（Gson 文本序列化本身拒绝 NaN/Infinity），只验证内存中的 JsonElement 往返
        CompoundTag roundTrip = (CompoundTag) NbtJson.fromJson(NbtJson.toJson(tag));
        assertTrue(Double.isNaN(roundTrip.getDouble("nan")));
        assertEquals(Double.POSITIVE_INFINITY, roundTrip.getDouble("inf"));
        assertEquals(Float.NEGATIVE_INFINITY, roundTrip.getFloat("nf"));
    }

    @Test
    void nullEncodesAsEndMarkerButEndCannotBeDecoded() {
        JsonObject encoded = NbtJson.toJson(null)
                .getAsJsonObject();
        assertEquals("end", encoded.get("t")
                .getAsString());

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> NbtJson.fromJson(encoded));
        assertTrue(thrown.getMessage()
                .contains("TAG_End"));
    }

    @Test
    void endMarkerIsRejectedInsideCompoundsAndLists() {
        JsonObject compoundWithEndValue = new JsonObject();
        JsonObject child = new JsonObject();
        child.addProperty("a", 1);
        compoundWithEndValue.add("x", endNode());
        JsonObject wrapper = compoundNode(compoundWithEndValue);
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(wrapper));

        JsonObject listNode = new JsonObject();
        listNode.addProperty("t", "list");
        JsonArray array = new JsonArray();
        array.add(new JsonPrimitive(1));
        array.add(endNode());
        listNode.add("v", array);
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(listNode));
    }

    @Test
    void mixedTypeListsAreRejected() {
        JsonObject listNode = new JsonObject();
        listNode.addProperty("t", "list");
        JsonArray array = new JsonArray();
        array.add(new JsonPrimitive(1)); // 默认按 compound 解析? 不：1 不是 object → 应报错
        array.add(new JsonPrimitive("x"));
        listNode.add("v", array);
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(listNode));
    }

    @Test
    void listOfIntsAndListOfIntNodesDoNotMix() {
        JsonArray array = new JsonArray();
        array.add(intNode(1));
        array.add(new JsonPrimitive(2));
        JsonObject listNode = new JsonObject();
        listNode.addProperty("t", "list");
        listNode.add("v", array);
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(listNode));
    }

    @Test
    void unknownTypeMarkerIsRejected() {
        JsonObject node = new JsonObject();
        node.addProperty("t", "uuid");
        node.addProperty("v", "abc");
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(node));
    }

    @Test
    void nonObjectNodesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(new JsonPrimitive(5)));
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(null));
        JsonArray array = new JsonArray();
        array.add(1);
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(array));
    }

    @Test
    void emptyAndOverlongKeysAreRejected() {
        JsonObject emptyKey = new JsonObject();
        emptyKey.add("", intNode(1));
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(compoundNode(emptyKey)));

        String longKey = "k".repeat(129);
        JsonObject overlong = new JsonObject();
        overlong.add(longKey, intNode(1));
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(compoundNode(overlong)));

        // 边界值 128 个字符可以通过
        JsonObject ok = new JsonObject();
        ok.add("k".repeat(128), intNode(1));
        assertEquals(1, ((CompoundTag) NbtJson.fromJson(compoundNode(ok))).getInt("k".repeat(128)));
    }

    @Test
    void nestingBeyondDepthLimitIsRejected() {
        JsonElement node = intNode(1);
        // 每包一层 compound 增加一级深度；NbtJson 的 MAX_DEPTH 是 24
        for (int i = 0; i < 30; i++) {
            JsonObject parent = new JsonObject();
            parent.add("n", node);
            node = compoundNode(parent);
        }
        JsonElement deep = node;
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(deep));
    }

    @Test
    void oversizedArraysAreRejected() {
        JsonArray ints = new JsonArray();
        for (int i = 0; i < 4097; i++) {
            ints.add(i);
        }
        JsonObject arrayNode = new JsonObject();
        arrayNode.addProperty("t", "intArray");
        arrayNode.add("v", ints);
        assertThrows(IllegalArgumentException.class, () -> NbtJson.fromJson(arrayNode));

        // 边界 4096 可以通过
        JsonArray ok = new JsonArray();
        for (int i = 0; i < 4096; i++) {
            ok.add(i);
        }
        JsonObject okNode = new JsonObject();
        okNode.addProperty("t", "intArray");
        okNode.add("v", ok);
        IntArrayTag decoded = (IntArrayTag) NbtJson.fromJson(okNode);
        assertEquals(4096, decoded.getAsIntArray().length);
    }

    @Test
    void defaultTypeIsCompoundWhenMarkerMissing() {
        JsonObject inner = new JsonObject();
        inner.add("a", intNode(1));
        JsonObject noMarker = new JsonObject();
        noMarker.add("v", inner);
        CompoundTag decoded = (CompoundTag) NbtJson.fromJson(noMarker);
        assertEquals(1, decoded.getInt("a"));
    }

    @Test
    void primitiveNodeHelpersMatchNbtTypes() {
        assertEquals(Tag.TAG_BYTE, NbtJson.fromJson(NbtJson.toJson(ByteTag.valueOf((byte) 1)))
                .getId());
        assertEquals(Tag.TAG_SHORT, NbtJson.fromJson(NbtJson.toJson(ShortTag.valueOf((short) 1)))
                .getId());
        assertEquals(Tag.TAG_INT, NbtJson.fromJson(NbtJson.toJson(IntTag.valueOf(1)))
                .getId());
        assertEquals(Tag.TAG_LONG, NbtJson.fromJson(NbtJson.toJson(LongTag.valueOf(1L)))
                .getId());
        assertEquals(Tag.TAG_FLOAT, NbtJson.fromJson(NbtJson.toJson(FloatTag.valueOf(1f)))
                .getId());
        assertEquals(Tag.TAG_DOUBLE, NbtJson.fromJson(NbtJson.toJson(DoubleTag.valueOf(1d)))
                .getId());
        assertEquals(Tag.TAG_STRING, NbtJson.fromJson(NbtJson.toJson(StringTag.valueOf("s")))
                .getId());
    }

    private static JsonObject endNode() {
        JsonObject node = new JsonObject();
        node.addProperty("t", "end");
        return node;
    }

    private static JsonObject intNode(int value) {
        JsonObject node = new JsonObject();
        node.addProperty("t", "int");
        node.addProperty("v", value);
        return node;
    }

    private static JsonObject compoundNode(JsonObject value) {
        JsonObject node = new JsonObject();
        node.addProperty("t", "compound");
        node.add("v", value);
        return node;
    }
}
