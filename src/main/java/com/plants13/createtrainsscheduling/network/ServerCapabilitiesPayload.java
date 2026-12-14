// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.network;

import com.plants13.createtrainsscheduling.CreateTrainsScheduling;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 服务端 → 客户端：服务端能力与启动配置（审查 P1-3）。
 *
 * <p>用来在进服时做一次能力握手，避免"服务端启用了关门延迟条件、客户端却是旧版/配置不一致"时静默出错：
 * <ul>
 *   <li>新客户端收到后对比自身启动配置，不一致时在聊天栏给出明确原因；</li>
 *   <li>旧客户端没有这个通道：服务端用旧的剪贴板通道判断对方是本模组旧版，直接发一句旧客户端提示。</li>
 * </ul>
 *
 * <p>所有字段都是只读的能力声明，不携带任何可执行内容。
 *
 * @param protocolVersion 能力协议版本（0.1.0 起为 1；字段含义变化时递增）
 * @param modVersion       服务端本模组版本字符串（仅用于提示）
 * @param doorCloseCondition 服务端是否注册了 {@code door_close_delay} 条件
 * @param countdownDisplay 服务端是否注册了发车倒计时数据源
 */
public record ServerCapabilitiesPayload(int protocolVersion, String modVersion, boolean doorCloseCondition,
                                        boolean countdownDisplay) implements CustomPacketPayload {

    /** 能力协议版本；0.1.0 起为 1。 */
    public static final int PROTOCOL = 1;

    public static final Type<ServerCapabilitiesPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(CreateTrainsScheduling.MODID, "server_capabilities"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ServerCapabilitiesPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerCapabilitiesPayload::protocolVersion,
            ByteBufCodecs.STRING_UTF8, ServerCapabilitiesPayload::modVersion,
            ByteBufCodecs.BOOL, ServerCapabilitiesPayload::doorCloseCondition,
            ByteBufCodecs.BOOL, ServerCapabilitiesPayload::countdownDisplay,
            ServerCapabilitiesPayload::new);

    @Override
    public Type<ServerCapabilitiesPayload> type() {
        return TYPE;
    }
}
