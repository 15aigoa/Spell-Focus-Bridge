// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge.client;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/** 一覧に出す1行分(Iron's spell または Goety Focus)。 */
final class SourceEntry {
    final String id;
    final Component name;
    final String search;
    ResourceLocation icon; // spellのアイコン(16x16)
    ItemStack stack;       // Focusのアイテム画像

    SourceEntry(String id, Component name) {
        this.id = id;
        this.name = name;
        this.search = (id + " " + name.getString()).toLowerCase(Locale.ROOT);
    }
}
