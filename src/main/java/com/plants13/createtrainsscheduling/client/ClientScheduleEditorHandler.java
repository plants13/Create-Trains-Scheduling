// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.client;

import com.plants13.createtrainsscheduling.network.ClipboardContentPayload;
import com.plants13.createtrainsscheduling.network.ClipboardRequestPayload;
import com.plants13.createtrainsscheduling.network.EditorJsonPayload;
import com.plants13.createtrainsscheduling.schedule.ScheduleJsonValidator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 客户端：时刻表编辑器的剪贴板交互。
 *
 * <p><b>剪贴板安全（审查 P1-1）</b>：服务端可以随时发来"读剪贴板"（导入时刻表）或"写剪贴板"（导出）请求。
 * 多人游戏下默认弹出确认屏，只有玩家本次允许才会真正读写；单人游戏视为可信直接执行；玩家刚刚在本模组的
 * 地图菜单里点了导入/导出时，那一次点击即为授权（{@link ClientClipboardConsent}）。
 */
public final class ClientScheduleEditorHandler {

    private static final String PROMPT = "create_trains_scheduling.clipboard.prompt.";

    private ClientScheduleEditorHandler() {}

    public static void handleEditorJson(EditorJsonPayload payload) {
        if (autoAllowed()) {
            applyEditorJson(payload);
            return;
        }
        ask("write", allowed -> {
            if (allowed) {
                applyEditorJson(payload);
            } else {
                notify(PROMPT + "denied.write");
            }
        });
    }

    public static void handleClipboardRequest(ClipboardRequestPayload payload) {
        if (!ClientChannelCheck.canSendToServer(ClipboardContentPayload.TYPE)) {
            return;
        }
        if (autoAllowed()) {
            sendClipboardContent(payload);
            return;
        }
        ask("read", allowed -> {
            if (allowed) {
                sendClipboardContent(payload);
            } else {
                notify(PROMPT + "denied.read");
            }
        });
    }

    // ------------------------------------------------------------------
    // 授权与确认
    // ------------------------------------------------------------------

    /** 单人游戏（本地集成服务器）或玩家刚在菜单里主动发起操作。 */
    private static boolean autoAllowed() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getSingleplayerServer() != null) {
            return true;
        }
        return ClientClipboardConsent.consume();
    }

    private static void ask(String kind, java.util.function.Consumer<Boolean> callback) {
        Minecraft minecraft = Minecraft.getInstance();
        Screen previous = minecraft.screen;
        ConfirmScreen screen = new ConfirmScreen(allowed -> {
            minecraft.setScreen(previous);
            callback.accept(allowed);
        }, Component.translatable(PROMPT + "title"),
                Component.translatable(PROMPT + kind),
                Component.translatable(PROMPT + "allow"),
                Component.translatable(PROMPT + "deny"));
        minecraft.setScreen(screen);
    }

    private static void notify(String messageKey, Object... args) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable(messageKey, args), false);
        }
    }

    // ------------------------------------------------------------------
    // 实际动作
    // ------------------------------------------------------------------

    private static void applyEditorJson(EditorJsonPayload payload) {
        ClientClipboard.copy(payload.json());
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            Component message;
            if (EditorJsonPayload.KIND_CATALOG.equals(payload.kind())) {
                message = Component.translatable("create_trains_scheduling.command.getcrn.copied");
            } else if (EditorJsonPayload.KIND_TRAIN_SCHEDULE.equals(payload.kind())) {
                message = Component.translatable("create_trains_scheduling.train_schedule.exported");
            } else {
                message = Component.translatable("create_trains_scheduling.command.getsch.copied");
            }
            minecraft.player.displayClientMessage(message, false);
        }
    }

    private static void sendClipboardContent(ClipboardRequestPayload payload) {
        String text = ClientClipboard.read();
        if (text.length() > ScheduleJsonValidator.MAX_JSON_CHARS) {
            notify("create_trains_scheduling.command.writesch.too_large", ScheduleJsonValidator.MAX_JSON_CHARS);
            return;
        }
        PacketDistributor.sendToServer(new ClipboardContentPayload(payload.token(), text));
    }
}
