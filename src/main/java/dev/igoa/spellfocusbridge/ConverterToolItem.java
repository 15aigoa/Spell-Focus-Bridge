// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/** 右クリックで変換GUIを開く開発者向けツール。 */
public class ConverterToolItem extends Item {
    public ConverterToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            // サーバー側でクライアント専用クラスを読み込まないよう、DistExecutor経由で呼ぶ
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> dev.igoa.spellfocusbridge.client.ClientHooks.openScreen());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
