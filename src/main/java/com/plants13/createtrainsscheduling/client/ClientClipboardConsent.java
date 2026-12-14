// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.client;

/**
 * 客户端剪贴板访问的本地授权状态（审查 P1-1）。
 *
 * <p>服务端可以在任意时刻发 {@code clipboard_request} 或 {@code editor_json}。以前客户端收到就直接
 * 读写剪贴板，恶意/被攻陷的服务端可以借此窃取或覆盖剪贴板内容。现在默认每次访问都要玩家在确认屏里
 * 允许（见 {@link ClientScheduleEditorHandler}）；唯一的例外是玩家刚刚在本模组的界面里点击了导入/导出：
 * 由 {@code XaeroDispatchMenu} 调 {@link #grant()} 授权**紧接着的一次**访问，随后立即失效。
 *
 * <p>单人游戏由本地集成服务器承载，直接视为可信（不发确认屏）。
 */
public final class ClientClipboardConsent {

    /** 点击后多少毫秒内到达的请求算作"这次点击触发的"。 */
    private static final long WINDOW_MS = 10_000L;

    private static long validUntilMs;

    private ClientClipboardConsent() {}

    /** 玩家刚在本模组界面里主动发起导入/导出：允许下一次剪贴板访问。 */
    public static void grant() {
        validUntilMs = System.currentTimeMillis() + WINDOW_MS;
    }

    /** 取出一次性授权；窗口内返回 true，并立即消费掉。 */
    public static boolean consume() {
        if (System.currentTimeMillis() <= validUntilMs) {
            validUntilMs = 0L;
            return true;
        }
        return false;
    }

    /** 断线/退出世界时清空。 */
    public static void clear() {
        validUntilMs = 0L;
    }
}
