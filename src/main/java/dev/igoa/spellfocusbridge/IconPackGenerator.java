// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModFileInfo;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * 変換元のアイコン画像を、起動のたびにmodのjarから取り出して、
 * config/spellfocusbridge/generated_pack/ にリソースパックとして書き出す。
 *  - Spell→Focus: Iron's spellのアイコンをFocusアイテムの画像にする(+モデルJSON)
 *  - Focus→Spell: Goety Focusのアイテム画像をIron's spellのアイコンにする
 */
public final class IconPackGenerator {
    private static final Gson GSON = new Gson();
    private static final String NS = SpellFocusBridge.MOD_ID;

    private IconPackGenerator() {}

    public static Path packDir() {
        return FMLPaths.CONFIGDIR.get().resolve(NS).resolve("generated_pack");
    }

    public static void generate(List<ConversionDef> spellToFocus, List<FocusToSpellDef> focusToSpell) {
        Path dir = packDir();
        try {
            deleteRecursively(dir);
            Files.createDirectories(dir);
            write(dir.resolve("pack.mcmeta"),
                    "{\"pack\":{\"description\":\"Spell Focus Bridge generated assets\",\"pack_format\":15}}");

            JsonObject lang = new JsonObject();
            JsonObject langJa = new JsonObject();

            // 変換ツール(画像はバニラの本を流用)
            write(dir.resolve("assets/" + NS + "/models/item/" + SpellFocusBridge.TOOL_ID + ".json"),
                    "{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"minecraft:item/writable_book\"}}");
            lang.addProperty("item." + NS + "." + SpellFocusBridge.TOOL_ID, "Spell Focus Bridge Tool");
            langJa.addProperty("item." + NS + "." + SpellFocusBridge.TOOL_ID, "変換ツール (Spell Focus Bridge)");

            for (ConversionDef d : spellToFocus) {
                ResourceLocation spell = ResourceLocation.tryParse(d.ironsSpell);
                Path src = spell == null ? null
                        : findAsset(spell.getNamespace(), "textures/gui/spell_icons/" + spell.getPath() + ".png");
                if (src != null) {
                    copy(src, dir.resolve("assets/" + NS + "/textures/item/" + d.id + ".png"));
                } else {
                    SpellFocusBridge.LOGGER.warn("Iron's spellのアイコンが見つかりません: {}", d.ironsSpell);
                }
                write(dir.resolve("assets/" + NS + "/models/item/" + d.id + ".json"),
                        "{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"" + NS + ":item/" + d.id + "\"}}");
                if (d.displayName != null && !d.displayName.isEmpty()) {
                    lang.addProperty("item." + NS + "." + d.id, d.displayName);
                }
            }

            for (FocusToSpellDef d : focusToSpell) {
                ResourceLocation focusId = ResourceLocation.tryParse(d.goetyFocus);
                Path src = focusId == null ? null : findFocusTexture(focusId);
                if (src != null) {
                    // AbstractSpell.getSpellIconResource() は <ns>:textures/gui/spell_icons/<id>.png 固定(finalで変更不可)
                    copy(src, dir.resolve("assets/" + NS + "/textures/gui/spell_icons/" + d.id + ".png"));
                } else {
                    SpellFocusBridge.LOGGER.warn("Goety Focusの画像が見つかりません: {}", d.goetyFocus);
                }
                String name = (d.displayName != null && !d.displayName.isEmpty()) ? d.displayName : d.id;
                lang.addProperty("spell." + NS + "." + d.id, name);
            }

            write(dir.resolve("assets/" + NS + "/lang/en_us.json"), GSON.toJson(lang));
            write(dir.resolve("assets/" + NS + "/lang/ja_jp.json"), GSON.toJson(langJa));
        } catch (IOException | RuntimeException e) {
            // アイコンが作れなくても、ゲームは起動できるようにする
            SpellFocusBridge.LOGGER.error("アイコン用リソースパックの生成に失敗", e);
        }
    }

    /** Focusのモデル(models/item/<name>.json)のlayer0を読んで、実際の画像ファイルを探す。 */
    private static Path findFocusTexture(ResourceLocation focusId) {
        Path model = findAsset(focusId.getNamespace(), "models/item/" + focusId.getPath() + ".json");
        if (model == null) return null;
        try (Reader r = Files.newBufferedReader(model, StandardCharsets.UTF_8)) {
            JsonObject json = GSON.fromJson(r, JsonObject.class);
            if (json == null || !json.has("textures")) return null;
            JsonObject textures = json.getAsJsonObject("textures");
            if (!textures.has("layer0")) return null;
            ResourceLocation tex = new ResourceLocation(textures.get("layer0").getAsString());
            return findAsset(tex.getNamespace(), "textures/" + tex.getPath() + ".png");
        } catch (Exception e) {
            SpellFocusBridge.LOGGER.warn("Focusのモデルを読めません: {}", focusId, e);
            return null;
        }
    }

    /** modのjar内の assets/<modId>/<path> を探す。無ければnull。 */
    private static Path findAsset(String modId, String path) {
        IModFileInfo info = ModList.get().getModFileById(modId);
        if (info == null) return null;
        Path p = info.getFile().findResource("assets/" + modId + "/" + path);
        return Files.exists(p) ? p : null;
    }

    private static void copy(Path src, Path dst) throws IOException {
        Files.createDirectories(dst.getParent());
        Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(p);
            }
        }
    }
}
