// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.mojang.logging.LogUtils;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.resource.PathPackResources;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Mod(SpellFocusBridge.MOD_ID)
public class SpellFocusBridge {
    public static final String MOD_ID = "spellfocusbridge";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final String TOOL_ID = "converter_tool";

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, MOD_ID);
    // Iron'sのspellレジストリにspellを足す(キーはIron's側のpublic定数)
    private static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, MOD_ID);

    private static final List<RegistryObject<Item>> FOCUSES = new ArrayList<>();
    // 変換GUIを開くツール(右クリックまたは /spellfocusbridge)
    private static final RegistryObject<Item> CONVERTER_TOOL =
            ITEMS.register(TOOL_ID, () -> new ConverterToolItem(new Item.Properties().stacksTo(1)));

    private static List<ConversionDef> spellToFocus = List.of();
    private static List<FocusToSpellDef> focusToSpell = List.of();

    public SpellFocusBridge() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();

        // デバッグログのon/off(config/spellfocusbridge/spellfocusbridge-common.toml)
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC, "spellfocusbridge/spellfocusbridge-common.toml");

        // 旧バージョンのフォルダ名(conversions)からの移行
        ConversionLoader.migrateLegacyDir("conversions", ConversionWriter.DIR_SPELL_TO_FOCUS);

        // Iron's spell → Goety Focus : 1件につき1つのFocusアイテム
        spellToFocus = ConversionLoader.loadAll(ConversionWriter.DIR_SPELL_TO_FOCUS, ConversionDef.class);
        for (ConversionDef def : spellToFocus) {
            FOCUSES.add(ITEMS.register(def.id, () -> new BridgeFocus(new IronsBridgeSpell(def))));
        }

        // Goety Focus → Iron's spell : 1件につき1つのspell
        focusToSpell = ConversionLoader.loadAll(ConversionWriter.DIR_FOCUS_TO_SPELL, FocusToSpellDef.class);
        for (FocusToSpellDef def : focusToSpell) {
            SPELLS.register(def.id, () -> new FocusBridgeSpell(def));
        }

        // 変換元を使えなくする/レシピ削除/非表示 の設定を反映
        SourceRules.load(spellToFocus, focusToSpell);

        ITEMS.register(bus);
        SPELLS.register(bus);
        bus.addListener(this::addToCreativeTab);
        bus.addListener(this::addPackFinders);
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        SourceRules.hideFromCreativeTab(event);
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(CONVERTER_TOOL.get());
            FOCUSES.forEach(f -> event.accept(f.get()));
        }
    }

    /** アイコン用の生成リソースパックを登録する(クライアントのみ)。 */
    private void addPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;

        IconPackGenerator.generate(spellToFocus, focusToSpell);
        Path dir = IconPackGenerator.packDir();
        Pack pack = Pack.readMetaAndCreate(
                "spellfocusbridge_generated",
                Component.literal("Spell Focus Bridge (generated icons)"),
                true,
                id -> new PathPackResources(id, true, dir),
                PackType.CLIENT_RESOURCES,
                Pack.Position.TOP,
                PackSource.BUILT_IN);
        event.addRepositorySource(consumer -> consumer.accept(pack));
    }
}
