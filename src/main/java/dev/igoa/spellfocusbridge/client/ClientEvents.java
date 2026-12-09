// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge.client;

import dev.igoa.spellfocusbridge.SpellFocusBridge;
import net.minecraft.commands.Commands;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SpellFocusBridge.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientEvents {
    private ClientEvents() {}

    /** /spellfocusbridge : 変換GUIを開く(クライアントコマンド)。 */
    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("spellfocusbridge").executes(ctx -> {
            ClientHooks.requestOpen();
            return 1;
        }));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && ClientHooks.consumePending()) {
            ClientHooks.openScreen();
        }
    }
}
