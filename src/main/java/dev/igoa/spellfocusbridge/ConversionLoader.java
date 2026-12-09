// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.google.gson.Gson;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class ConversionLoader {
    private static final Gson GSON = new Gson();

    private ConversionLoader() {}

    public static Path baseDir() {
        return FMLPaths.CONFIGDIR.get().resolve(SpellFocusBridge.MOD_ID);
    }

    /**
     * 旧フォルダ名(例: conversions)があって新フォルダ名が無ければ、フォルダごと改名する。
     * 両方ある場合は何もせず警告だけ出す(中身を勝手に混ぜない)。
     */
    public static void migrateLegacyDir(String oldName, String newName) {
        Path oldDir = baseDir().resolve(oldName);
        Path newDir = baseDir().resolve(newName);
        if (!Files.isDirectory(oldDir)) return;
        if (Files.exists(newDir)) {
            SpellFocusBridge.LOGGER.warn("旧フォルダ {} と新フォルダ {} が両方あります。新フォルダのみ読み込みます", oldName, newName);
            return;
        }
        try {
            Files.move(oldDir, newDir);
            SpellFocusBridge.LOGGER.info("フォルダ名を {} から {} に変更しました", oldName, newName);
        } catch (IOException e) {
            SpellFocusBridge.LOGGER.error("旧フォルダ {} を {} へ移行できませんでした", oldName, newName, e);
        }
    }

    /**
     * config/spellfocusbridge/<subdir>/*.json を全部読む。
     * アイテム/spellの登録はレジストリが閉じる前に済ませる必要があるため、起動時に1回だけ呼ぶ。
     */
    public static <T extends Validatable> List<T> loadAll(String subdir, Class<T> type) {
        List<T> result = new ArrayList<>();
        Map<String, String> idToFile = new HashMap<>(); // IDの重複検出用(登録時の重複は起動クラッシュになる)
        Path dir = baseDir().resolve(subdir);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            SpellFocusBridge.LOGGER.error("フォルダを作れません: {}", dir, e);
            return result;
        }
        try (Stream<Path> files = Files.list(dir)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".json")).sorted()::iterator) {
                try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                    T def = GSON.fromJson(r, type);
                    String err = def == null ? "空のファイル" : def.validate();
                    if (err != null) {
                        SpellFocusBridge.LOGGER.error("{}/{} をスキップ: {}", subdir, p.getFileName(), err);
                        continue;
                    }
                    String other = idToFile.putIfAbsent(def.defId(), p.getFileName().toString());
                    if (other != null) {
                        SpellFocusBridge.LOGGER.error("{}/{} をスキップ: id \"{}\" は {} で既に使われています(idは重複できません)",
                                subdir, p.getFileName(), def.defId(), other);
                        continue;
                    }
                    result.add(def);
                } catch (Exception e) {
                    SpellFocusBridge.LOGGER.error("{}/{} の読み込みに失敗", subdir, p.getFileName(), e);
                }
            }
        } catch (IOException e) {
            SpellFocusBridge.LOGGER.error("フォルダを読めません: {}", dir, e);
        }
        SpellFocusBridge.LOGGER.info("{}: {} 件の定義を読み込みました", subdir, result.size());
        return result;
    }
}
