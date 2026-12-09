// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge.client;

import com.Polarice3.Goety.api.items.magic.IFocus;
import dev.igoa.spellfocusbridge.SpellFocusBridge;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 登録済みのIron's spell / Goety Focus / Iron's学派を集める。 */
final class SourceLists {
    private SourceLists() {}

    /** Iron's spell一覧(このmodが作った変換spellは除く)。 */
    static List<SourceEntry> ironsSpells() {
        List<SourceEntry> list = new ArrayList<>();
        Player player = Minecraft.getInstance().player;
        for (AbstractSpell spell : SpellRegistry.getEnabledSpells()) {
            String id = spell.getSpellId();
            if (id.startsWith(SpellFocusBridge.MOD_ID + ":")) continue;
            SourceEntry entry = new SourceEntry(id, spell.getDisplayName(player));
            entry.icon = spell.getSpellIconResource();
            list.add(entry);
        }
        list.sort(Comparator.comparing(e -> e.id));
        return list;
    }

    /** Goety Focus一覧(このmodが作ったFocusは除く)。 */
    static List<SourceEntry> goetyFocuses() {
        List<SourceEntry> list = new ArrayList<>();
        for (Item item : ForgeRegistries.ITEMS) {
            if (!(item instanceof IFocus)) continue;
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
            if (key == null || key.getNamespace().equals(SpellFocusBridge.MOD_ID)) continue;
            ItemStack stack = new ItemStack(item);
            SourceEntry entry = new SourceEntry(key.toString(), stack.getHoverName());
            entry.stack = stack;
            list.add(entry);
        }
        list.sort(Comparator.comparing(e -> e.id));
        return list;
    }

    /** Iron's側の学派(属性)の一覧。{ID, 表示名} の組。 */
    static List<String[]> ironsSchools() {
        List<String[]> list = new ArrayList<>();
        for (SchoolType school : SchoolRegistry.REGISTRY.get().getValues()) {
            list.add(new String[] {school.getId().toString(), school.getDisplayName().getString()});
        }
        list.sort(Comparator.comparing(a -> a[0]));
        return list;
    }
}
