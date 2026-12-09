// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 変換JSONの「元を消す」設定を、このmod本体で処理する(KubeJS等には依存しない)。
 *
 *  - disable_source_spell  (Spell→Focus): 元のIron's spellの詠唱前イベントをキャンセルして、使えなくする
 *  - remove_source_recipes (Focus→Spell): 元のGoety Focusを作るレシピを、レシピ読み込みの後で取り除く
 *  - hide_source_item      (Focus→Spell): 元のGoety Focusをクリエイティブタブから隠す
 *
 * アイテムやspellの登録自体は消さない(既存のワールドやセーブを壊さないため)。
 */
@Mod.EventBusSubscriber(modid = SpellFocusBridge.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SourceRules {
    private static final Set<String> BLOCKED_SPELLS = new HashSet<>();
    private static final Set<ResourceLocation> RECIPE_REMOVED_ITEMS = new HashSet<>();
    private static final Set<ResourceLocation> HIDDEN_ITEMS = new HashSet<>();
    private static boolean warnedHideFailure;

    private SourceRules() {}

    /** 起動時に、読み込んだ変換定義から対象を集める。 */
    static void load(List<ConversionDef> spellToFocus, List<FocusToSpellDef> focusToSpell) {
        for (ConversionDef d : spellToFocus) {
            if (d.disableSourceSpell) BLOCKED_SPELLS.add(d.ironsSpell);
        }
        for (FocusToSpellDef d : focusToSpell) {
            ResourceLocation id = ResourceLocation.tryParse(d.goetyFocus);
            if (id == null) continue;
            if (d.removeSourceRecipes) RECIPE_REMOVED_ITEMS.add(id);
            if (d.hideSourceItem) HIDDEN_ITEMS.add(id);
        }
        if (!BLOCKED_SPELLS.isEmpty() || !RECIPE_REMOVED_ITEMS.isEmpty() || !HIDDEN_ITEMS.isEmpty()) {
            SpellFocusBridge.LOGGER.info("元の扱い: 使用不可のspell={} / レシピ削除のFocus={} / 非表示のFocus={}",
                    BLOCKED_SPELLS.size(), RECIPE_REMOVED_ITEMS.size(), HIDDEN_ITEMS.size());
        }
    }

    // ---- 元のIron's spellを使えなくする ----

    /** コマンド詠唱(このmodのFocusもこの方式で呼ぶ)以外の詠唱をキャンセルする。 */
    @SubscribeEvent
    public static void onSpellPreCast(SpellPreCastEvent event) {
        if (BLOCKED_SPELLS.isEmpty() || event.getCastSource() == CastSource.COMMAND) return;
        if (BLOCKED_SPELLS.contains(event.getSpellId())) {
            event.setCanceled(true);
            event.getEntity().displayClientMessage(Component.literal("このspellは変換されたため使えません"), true);
        }
    }

    // ---- 元のGoety Focusのレシピ削除 ----

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        if (RECIPE_REMOVED_ITEMS.isEmpty()) return;
        RecipeManager recipes = event.getServerResources().getRecipeManager();
        RegistryAccess access = event.getRegistryAccess();
        // イベントで追加したリスナーは、バニラのレシピ読み込みの後に実行される
        event.addListener(new SimplePreparableReloadListener<Void>() {
            @Override
            protected Void prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
                return null;
            }

            @Override
            protected void apply(Void unused, ResourceManager resourceManager, ProfilerFiller profiler) {
                removeRecipes(recipes, access);
            }
        });
    }

    private static void removeRecipes(RecipeManager manager, RegistryAccess access) {
        List<Recipe<?>> kept = new ArrayList<>();
        int removed = 0;
        for (Recipe<?> recipe : manager.getRecipes()) {
            boolean remove = false;
            try {
                ResourceLocation key = ForgeRegistries.ITEMS.getKey(recipe.getResultItem(access).getItem());
                remove = key != null && RECIPE_REMOVED_ITEMS.contains(key);
            } catch (Exception ignored) {
                // 出力を持たない特殊なレシピは対象外
            }
            if (remove) {
                removed++;
            } else {
                kept.add(recipe);
            }
        }
        if (removed > 0) {
            manager.replaceRecipes(kept);
            SpellFocusBridge.LOGGER.info("変換元のFocusのレシピを{}件削除しました", removed);
        }
    }

    // ---- 元のGoety Focusの非表示 ----

    /** クリエイティブタブのイベント(mod側のバス)から呼ぶ。 */
    static void hideFromCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (HIDDEN_ITEMS.isEmpty()) return;
        Object entries = event.getEntries();
        for (ResourceLocation id : HIDDEN_ITEMS) {
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item == null || item == Items.AIR) continue;
            try {
                // エントリ一覧の remove(Object) を名前で呼ぶ(Forge側のクラスの細部に依存しないため)
                Method remove = entries.getClass().getMethod("remove", Object.class);
                remove.invoke(entries, new ItemStack(item));
            } catch (Exception e) {
                if (!warnedHideFailure) {
                    warnedHideFailure = true;
                    SpellFocusBridge.LOGGER.warn("クリエイティブタブからFocusを隠せませんでした(hide_source_item)", e);
                }
            }
        }
    }
}
