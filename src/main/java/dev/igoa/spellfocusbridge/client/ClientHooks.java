// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge.client;

import net.minecraft.client.Minecraft;

public final class ClientHooks {
    private static boolean pendingOpen;

    private ClientHooks() {}

    public static void openScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setScreen(new ConverterScreen());
        }
    }

    /** コマンドから呼ぶ用: チャット画面が閉じた後(次のtick)に開く。 */
    static void requestOpen() {
        pendingOpen = true;
    }

    static boolean consumePending() {
        boolean was = pendingOpen;
        pendingOpen = false;
        return was;
    }
}
