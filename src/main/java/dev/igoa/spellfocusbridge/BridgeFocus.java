// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.Polarice3.Goety.common.items.magic.MagicFocus;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class BridgeFocus extends MagicFocus {
    private final ConversionDef def;

    public BridgeFocus(IronsBridgeSpell spell) {
        super(spell);
        this.def = spell.def();
    }

    @Override
    public Component getName(ItemStack stack) {
        if (def.displayName != null && !def.displayName.isEmpty()) {
            return Component.literal(def.displayName);
        }
        return super.getName(stack);
    }
}
