// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** GUIで作った変換定義を config/spellfocusbridge/<subdir>/<id>.json に書き出す。 */
public final class ConversionWriter {
    public static final String DIR_SPELL_TO_FOCUS = "spell_to_focus";
    public static final String DIR_FOCUS_TO_SPELL = "focus_to_spell";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ConversionWriter() {}

    public static Path fileFor(String subdir, String id) {
        return ConversionLoader.baseDir().resolve(subdir).resolve(id + ".json");
    }

    public static boolean exists(String subdir, String id) {
        return Files.exists(fileFor(subdir, id));
    }

    public static Path save(String subdir, String id, Object def) throws IOException {
        Path file = fileFor(subdir, id);
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(def), StandardCharsets.UTF_8);
        return file;
    }
}
