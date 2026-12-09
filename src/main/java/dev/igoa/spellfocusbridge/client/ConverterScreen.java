// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge.client;

import com.Polarice3.Goety.api.magic.SpellType;
import dev.igoa.spellfocusbridge.ConversionDef;
import dev.igoa.spellfocusbridge.ConversionWriter;
import dev.igoa.spellfocusbridge.FocusToSpellDef;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 変換定義を作るGUI。
 *  左: 変換元(Iron's spell または Goety Focus)の検索つき一覧
 *  右: 変換後の設定(ID・属性・コストなど)。属性などの選択項目はボタンを押すとリストが開く
 *  「保存」でJSONを書き出す(反映には再起動が必要)
 */
public class ConverterScreen extends Screen {
    private enum Mode { SPELL_TO_FOCUS, FOCUS_TO_SPELL }

    private static final int ROW_H = 20;
    private static final int T_TEXT = 0, T_INT = 1, T_DOUBLE = 2, T_CYCLE = 3;

    private static final class Field {
        final String key;
        final int type;
        Field(String key, int type) {
            this.key = key;
            this.type = type;
        }
    }

    private static final class Label {
        final int x, y;
        final String text;
        Label(int x, int y, String text) {
            this.x = x;
            this.y = y;
            this.text = text;
        }
    }

    /** 選択リストの1項目。valueが保存される値、labelが表示名、subが補足。 */
    private static final class Opt {
        final String value, label, sub;
        Opt(String value, String label, String sub) {
            this.value = value;
            this.label = label;
            this.sub = sub;
        }
    }

    private static final Map<String, String> LABELS = new HashMap<>();
    static {
        LABELS.put("id", "ID(小文字・数字・_)");
        LABELS.put("display_name", "表示名(省略可)");
        LABELS.put("goety_school", "Goety側の属性");
        LABELS.put("irons_school", "Iron's側の属性(学派)");
        LABELS.put("min_rarity", "レア度");
        LABELS.put("soul_cost", "soul消費");
        LABELS.put("mana_cost", "mana消費");
        LABELS.put("mana_cost_per_level", "レベルごとの追加mana");
        LABELS.put("spell_level", "spellレベル");
        LABELS.put("max_level", "最大レベル");
        LABELS.put("cast_duration", "詠唱時間(tick)");
        LABELS.put("cast_time", "詠唱時間(tick, -1=元の値)");
        LABELS.put("cooldown", "クールダウン(tick)");
        LABELS.put("cooldown_seconds", "クールダウン(秒)");
        LABELS.put("cast_mode", "詠唱方式");
        LABELS.put("max_duration", "連続系の最大時間(tick)");
        LABELS.put("pulse_interval", "連続系の間隔(tick, -1=元の値)");
        LABELS.put("staff_item", "杖(auto=自動選択)");
        LABELS.put("shift_behavior", "shift詠唱で杖の動作");
        LABELS.put("disable_source_spell", "元のIron's spellを使えなくする");
        LABELS.put("remove_source_recipes", "元のFocusのレシピを削除");
        LABELS.put("hide_source_item", "元のFocusを非表示");
    }

    private Mode mode = Mode.SPELL_TO_FOCUS;
    private int page = 0;

    private List<SourceEntry> sources = new ArrayList<>();
    private List<SourceEntry> filtered = new ArrayList<>();
    private SourceEntry selected;
    private int scroll = 0;
    private String searchText = "";

    private final Map<String, String> values = new HashMap<>();
    private final List<Label> labels = new ArrayList<>();
    private List<Opt> ironsSchoolOpts;

    // 選択リスト(ポップアップ)
    private String pickerKey;
    private List<Opt> pickerOptions = new ArrayList<>();
    private int pickerScroll = 0;

    private Component status = Component.empty();
    private int statusColor = 0xFFFFFF;

    private int listX, listY, listW, listH, rightX, rightW;
    private EditBox searchBox;
    private Button spellToFocusButton, focusToSpellButton;

    public ConverterScreen() {
        super(Component.literal("Spell Focus Bridge"));
        resetDefaults();
        loadSources();
    }

    // ---- データ ----

    private void resetDefaults() {
        values.clear();
        if (mode == Mode.SPELL_TO_FOCUS) {
            values.put("spell_level", "1");
            values.put("goety_school", "none");
            values.put("soul_cost", "10");
            values.put("mana_cost", "0");
            values.put("cast_duration", "0");
            values.put("cooldown", "20");
            values.put("cast_mode", "auto");
            values.put("disable_source_spell", "off");
        } else {
            values.put("irons_school", "irons_spellbooks:evocation");
            values.put("min_rarity", "COMMON");
            values.put("max_level", "1");
            values.put("mana_cost", "30");
            values.put("mana_cost_per_level", "0");
            values.put("cooldown_seconds", "5.0");
            values.put("soul_cost", "0");
            values.put("cast_time", "-1");
            values.put("max_duration", "100");
            values.put("pulse_interval", "-1");
            values.put("staff_item", "auto");
            values.put("shift_behavior", "on");
            values.put("remove_source_recipes", "off");
            values.put("hide_source_item", "off");
        }
    }

    private void loadSources() {
        sources = mode == Mode.SPELL_TO_FOCUS ? SourceLists.ironsSpells() : SourceLists.goetyFocuses();
        applyFilter();
    }

    private void applyFilter() {
        String[] tokens = searchText.toLowerCase(Locale.ROOT).trim().split("\\s+");
        List<SourceEntry> result = new ArrayList<>();
        for (SourceEntry e : sources) {
            boolean ok = true;
            for (String t : tokens) {
                if (!t.isEmpty() && !e.search.contains(t)) {
                    ok = false;
                    break;
                }
            }
            if (ok) result.add(e);
        }
        filtered = result;
        scroll = 0;
    }

    /** ページごとの項目。基本 → 詳細の順。 */
    private List<List<Field>> pages() {
        List<List<Field>> pages = new ArrayList<>();
        if (mode == Mode.SPELL_TO_FOCUS) {
            List<Field> p0 = new ArrayList<>();
            p0.add(new Field("id", T_TEXT));
            p0.add(new Field("display_name", T_TEXT));
            p0.add(new Field("goety_school", T_CYCLE));
            p0.add(new Field("soul_cost", T_INT));
            p0.add(new Field("mana_cost", T_INT));
            List<Field> p1 = new ArrayList<>();
            p1.add(new Field("spell_level", T_INT));
            p1.add(new Field("cast_duration", T_INT));
            p1.add(new Field("cooldown", T_INT));
            p1.add(new Field("cast_mode", T_CYCLE));
            p1.add(new Field("disable_source_spell", T_CYCLE));
            pages.add(p0);
            pages.add(p1);
        } else {
            List<Field> p0 = new ArrayList<>();
            p0.add(new Field("id", T_TEXT));
            p0.add(new Field("display_name", T_TEXT));
            p0.add(new Field("irons_school", T_CYCLE));
            p0.add(new Field("mana_cost", T_INT));
            p0.add(new Field("soul_cost", T_INT));
            p0.add(new Field("cooldown_seconds", T_DOUBLE));
            List<Field> p1 = new ArrayList<>();
            p1.add(new Field("min_rarity", T_CYCLE));
            p1.add(new Field("max_level", T_INT));
            p1.add(new Field("mana_cost_per_level", T_INT));
            p1.add(new Field("cast_time", T_INT));
            List<Field> p2 = new ArrayList<>();
            p2.add(new Field("max_duration", T_INT));
            p2.add(new Field("pulse_interval", T_INT));
            p2.add(new Field("staff_item", T_TEXT));
            p2.add(new Field("shift_behavior", T_CYCLE));
            p2.add(new Field("remove_source_recipes", T_CYCLE));
            p2.add(new Field("hide_source_item", T_CYCLE));
            pages.add(p0);
            pages.add(p1);
            pages.add(p2);
        }
        return pages;
    }

    private List<Opt> optionsFor(String key) {
        List<Opt> options = new ArrayList<>();
        switch (key) {
            case "goety_school":
                for (SpellType t : SpellType.values()) {
                    String name = t.name().toLowerCase(Locale.ROOT);
                    options.add(new Opt(name, name, ""));
                }
                break;
            case "irons_school":
                if (ironsSchoolOpts == null) {
                    ironsSchoolOpts = new ArrayList<>();
                    for (String[] s : SourceLists.ironsSchools()) {
                        ironsSchoolOpts.add(new Opt(s[0], s[1], s[0]));
                    }
                }
                options.addAll(ironsSchoolOpts);
                break;
            case "min_rarity":
                for (SpellRarity r : SpellRarity.values()) {
                    options.add(new Opt(r.name(), r.name(), ""));
                }
                break;
            case "cast_mode":
                options.add(new Opt("auto", "auto", "連続・リキャスト型だけIron's詠唱"));
                options.add(new Opt("direct", "direct", "常に単発で呼ぶ"));
                options.add(new Opt("iron", "iron", "常にIron's詠唱(詠唱時間も加算)"));
                break;
            case "shift_behavior":
                options.add(new Opt("on", "on", "shiftで召喚の解除などを有効"));
                options.add(new Opt("off", "off", "無効"));
                break;
            case "disable_source_spell":
                options.add(new Opt("off", "off", "そのまま使える"));
                options.add(new Opt("on", "on", "スペルブック・スクロール等から使えなくする"));
                break;
            case "remove_source_recipes":
                options.add(new Opt("off", "off", "そのまま"));
                options.add(new Opt("on", "on", "元のFocusを作るレシピを削除"));
                break;
            case "hide_source_item":
                options.add(new Opt("off", "off", "そのまま"));
                options.add(new Opt("on", "on", "クリエイティブタブから隠す(アイテムは残る)"));
                break;
            default:
                break;
        }
        return options;
    }

    /** ボタンに表示する文字(選択中の項目の表示名)。 */
    private String displayOf(String key) {
        String value = values.getOrDefault(key, "");
        for (Opt o : optionsFor(key)) {
            if (o.value.equals(value)) {
                return o.label.equals(o.value) ? o.label : o.label + "  (" + o.value + ")";
            }
        }
        return value;
    }

    // ---- 選択リスト ----

    private void openPicker(String key) {
        pickerKey = key;
        pickerOptions = optionsFor(key);
        pickerScroll = 0;
        // 現在の選択が見える位置までスクロール
        String current = values.getOrDefault(key, "");
        for (int i = 0; i < pickerOptions.size(); i++) {
            if (pickerOptions.get(i).value.equals(current)) {
                pickerScroll = Math.max(0, i - 3);
                break;
            }
        }
    }

    private void closePicker() {
        pickerKey = null;
    }

    private int pickerX() { return (this.width - pickerW()) / 2; }
    private int pickerY() { return (this.height - pickerH()) / 2; }
    private int pickerW() { return Math.min(300, this.width - 20); }
    private int pickerH() { return Math.min(220, this.height - 20); }
    private int pickerRows() { return (pickerH() - 24) / 18; }

    private void renderPicker(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, this.width, this.height, 0xAA000000);
        int px = pickerX(), py = pickerY(), pw = pickerW(), ph = pickerH();
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, 0xFFFFFFFF);
        g.fill(px, py, px + pw, py + ph, 0xFF202020);
        g.drawString(this.font, LABELS.getOrDefault(pickerKey, pickerKey) + " を選択", px + 6, py + 5, 0xFFFF88, false);

        int listTop = py + 20;
        int rows = pickerRows();
        int maxScroll = Math.max(0, pickerOptions.size() - rows);
        pickerScroll = Math.max(0, Math.min(pickerScroll, maxScroll));
        String current = values.getOrDefault(pickerKey, "");

        g.enableScissor(px, listTop, px + pw, listTop + rows * 18);
        for (int i = 0; i < rows && pickerScroll + i < pickerOptions.size(); i++) {
            Opt o = pickerOptions.get(pickerScroll + i);
            int ry = listTop + i * 18;
            boolean hover = mouseX >= px && mouseX < px + pw && mouseY >= ry && mouseY < ry + 18;
            if (o.value.equals(current)) {
                g.fill(px + 2, ry, px + pw - 2, ry + 18, 0x663399FF);
            } else if (hover) {
                g.fill(px + 2, ry, px + pw - 2, ry + 18, 0x33FFFFFF);
            }
            g.drawString(this.font, o.label, px + 8, ry + 5, 0xFFFFFF, false);
            if (!o.sub.isEmpty()) {
                int labelW = this.font.width(o.label);
                int subX = px + 8 + labelW + 8;
                g.drawString(this.font, this.font.plainSubstrByWidth(o.sub, Math.max(10, px + pw - 6 - subX)), subX, ry + 5, 0x888888, false);
            }
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int barH = Math.max(10, rows * 18 * rows / pickerOptions.size());
            int barY = listTop + (rows * 18 - barH) * pickerScroll / maxScroll;
            g.fill(px + pw - 4, barY, px + pw - 1, barY + barH, 0xFF888888);
        }
    }

    private boolean pickerClicked(double mouseX, double mouseY) {
        int px = pickerX(), py = pickerY(), pw = pickerW(), ph = pickerH();
        boolean inside = mouseX >= px && mouseX < px + pw && mouseY >= py && mouseY < py + ph;
        if (!inside) {
            closePicker();
            return true;
        }
        int listTop = py + 20;
        if (mouseY >= listTop && mouseY < listTop + pickerRows() * 18) {
            int idx = pickerScroll + (int) ((mouseY - listTop) / 18);
            if (idx >= 0 && idx < pickerOptions.size()) {
                values.put(pickerKey, pickerOptions.get(idx).value);
                closePicker();
                rebuild(); // ボタンの表示を更新
            }
        }
        return true;
    }

    // ---- 画面の組み立て ----

    private void rebuild() {
        this.clearWidgets();
        this.init();
    }

    @Override
    protected void init() {
        labels.clear();
        listX = 8;
        listY = 54;
        listW = Math.max(120, (int) (this.width * 0.42));
        listH = this.height - listY - 8;
        rightX = listX + listW + 10;
        rightW = Math.max(80, this.width - rightX - 8);

        int half = listW / 2;
        spellToFocusButton = Button.builder(Component.literal("Iron's → Goety"), b -> switchMode(Mode.SPELL_TO_FOCUS))
                .bounds(listX, 8, half - 1, 18).build();
        focusToSpellButton = Button.builder(Component.literal("Goety → Iron's"), b -> switchMode(Mode.FOCUS_TO_SPELL))
                .bounds(listX + half + 1, 8, half - 1, 18).build();
        spellToFocusButton.active = mode != Mode.SPELL_TO_FOCUS;
        focusToSpellButton.active = mode != Mode.FOCUS_TO_SPELL;
        this.addRenderableWidget(spellToFocusButton);
        this.addRenderableWidget(focusToSpellButton);

        searchBox = new EditBox(this.font, listX, 30, listW, 18, Component.literal("検索"));
        searchBox.setMaxLength(64);
        searchBox.setValue(searchText);
        searchBox.setHint(Component.literal("検索 (名前 / ID)"));
        searchBox.setResponder(text -> {
            searchText = text;
            applyFilter();
        });
        this.addRenderableWidget(searchBox);

        List<List<Field>> pages = pages();
        if (page >= pages.size()) page = 0;
        int y = 34;
        for (Field f : pages.get(page)) {
            labels.add(new Label(rightX, y, LABELS.getOrDefault(f.key, f.key)));
            int boxY = y + 10;
            final String key = f.key;
            if (f.type == T_CYCLE) {
                // 押すと選択リストが開く
                this.addRenderableWidget(Button.builder(Component.literal(this.font.plainSubstrByWidth(displayOf(key) + " ▼", rightW - 8)),
                        btn -> openPicker(key)).bounds(rightX, boxY, rightW, 16).build());
            } else {
                EditBox box = new EditBox(this.font, rightX, boxY, rightW, 16, Component.literal(key));
                box.setMaxLength(64);
                if (f.type == T_INT) {
                    box.setFilter(s -> s.matches("-?\\d*"));
                } else if (f.type == T_DOUBLE) {
                    box.setFilter(s -> s.matches("-?\\d*\\.?\\d*"));
                }
                box.setValue(values.getOrDefault(key, ""));
                box.setResponder(v -> values.put(key, v));
                this.addRenderableWidget(box);
            }
            y += 28;
        }

        int by = this.height - 24;
        int bw = (rightW - 4) / 2;
        this.addRenderableWidget(Button.builder(Component.literal("保存"), b -> save())
                .bounds(rightX, by, bw, 18).build());
        String pageLabel = pages.size() <= 1 ? "" : (page == 0 ? "詳細設定 " : "次へ ") + (page + 1) + "/" + pages.size() + " →";
        Button pageButton = Button.builder(Component.literal(pageLabel), b -> {
            page = (page + 1) % pages().size();
            rebuild();
        }).bounds(rightX + bw + 4, by, bw, 18).build();
        pageButton.active = pages.size() > 1;
        this.addRenderableWidget(pageButton);
    }

    private void switchMode(Mode newMode) {
        mode = newMode;
        page = 0;
        selected = null;
        searchText = "";
        status = Component.empty();
        resetDefaults();
        loadSources();
        rebuild();
    }

    private void select(SourceEntry entry) {
        selected = entry;
        String path = entry.id.substring(entry.id.indexOf(':') + 1);
        String base = sanitize(path);
        if (mode == Mode.SPELL_TO_FOCUS) {
            values.put("id", base + "_focus");
            values.put("display_name", entry.name.getString() + " Focus");
        } else {
            if (base.endsWith("_focus")) base = base.substring(0, base.length() - "_focus".length());
            values.put("id", base + "_spell");
            values.put("display_name", entry.name.getString());
        }
        status = Component.empty();
        rebuild();
    }

    private static String sanitize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    }

    // ---- 保存 ----

    private void setError(String message) {
        status = Component.literal(message);
        statusColor = 0xFF5555;
    }

    private void save() {
        if (selected == null) {
            setError("先に左の一覧から変換元を選んでください");
            return;
        }
        String currentKey = "";
        try {
            String id = values.getOrDefault("id", "").trim();
            String displayName = values.getOrDefault("display_name", "").trim();
            String subdir;
            Object def;
            String error;

            if (mode == Mode.SPELL_TO_FOCUS) {
                ConversionDef d = new ConversionDef();
                d.id = id;
                d.displayName = displayName.isEmpty() ? null : displayName;
                d.ironsSpell = selected.id;
                d.goetySchool = values.getOrDefault("goety_school", "none");
                currentKey = "spell_level"; d.spellLevel = intVal(currentKey);
                currentKey = "soul_cost"; d.soulCost = intVal(currentKey);
                currentKey = "mana_cost"; d.manaCost = intVal(currentKey);
                currentKey = "cast_duration"; d.castDuration = intVal(currentKey);
                currentKey = "cooldown"; d.cooldown = intVal(currentKey);
                d.castMode = values.getOrDefault("cast_mode", "auto");
                d.disableSourceSpell = values.getOrDefault("disable_source_spell", "off").equals("on");
                error = d.validate();
                subdir = ConversionWriter.DIR_SPELL_TO_FOCUS;
                def = d;
            } else {
                FocusToSpellDef d = new FocusToSpellDef();
                d.id = id;
                d.displayName = displayName.isEmpty() ? null : displayName;
                d.goetyFocus = selected.id;
                d.ironsSchool = values.getOrDefault("irons_school", "irons_spellbooks:evocation");
                d.minRarity = values.getOrDefault("min_rarity", "COMMON");
                currentKey = "max_level"; d.maxLevel = intVal(currentKey);
                currentKey = "mana_cost"; d.manaCost = intVal(currentKey);
                currentKey = "mana_cost_per_level"; d.manaCostPerLevel = intVal(currentKey);
                currentKey = "cooldown_seconds"; d.cooldownSeconds = doubleVal(currentKey);
                currentKey = "soul_cost"; d.soulCost = intVal(currentKey);
                currentKey = "cast_time"; d.castTime = intVal(currentKey);
                currentKey = "max_duration"; d.maxDuration = intVal(currentKey);
                currentKey = "pulse_interval"; d.pulseInterval = intVal(currentKey);
                String staff = values.getOrDefault("staff_item", "auto").trim();
                d.staffItem = staff.isEmpty() ? "auto" : staff;
                d.shiftBehavior = values.getOrDefault("shift_behavior", "on").equals("on");
                d.removeSourceRecipes = values.getOrDefault("remove_source_recipes", "off").equals("on");
                d.hideSourceItem = values.getOrDefault("hide_source_item", "off").equals("on");
                error = d.validate();
                subdir = ConversionWriter.DIR_FOCUS_TO_SPELL;
                def = d;
            }

            if (error != null) {
                setError(error);
                return;
            }
            boolean existed = ConversionWriter.exists(subdir, id);
            Path file = ConversionWriter.save(subdir, id, def);
            status = Component.literal((existed ? "上書きしました: " : "保存しました: ") + file.getFileName()
                    + "  (ゲームの再起動で反映されます)");
            statusColor = 0x55FF55;
        } catch (NumberFormatException e) {
            setError("数値が正しくありません: " + LABELS.getOrDefault(currentKey, currentKey));
        } catch (Exception e) {
            setError("保存に失敗しました: " + e.getMessage());
        }
    }

    private int intVal(String key) {
        String s = values.getOrDefault(key, "").trim();
        if (s.isEmpty() || s.equals("-")) throw new NumberFormatException(key);
        return Integer.parseInt(s);
    }

    private double doubleVal(String key) {
        String s = values.getOrDefault(key, "").trim();
        if (s.isEmpty() || s.equals("-") || s.equals(".")) throw new NumberFormatException(key);
        return Double.parseDouble(s);
    }

    // ---- 描画・入力 ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);

        // 一覧
        g.fill(listX - 1, listY - 1, listX + listW + 1, listY + listH + 1, 0xFF000000);
        g.fill(listX, listY, listX + listW, listY + listH, 0xFF202020);
        int visibleRows = listH / ROW_H;
        int maxScroll = Math.max(0, filtered.size() - visibleRows);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        g.enableScissor(listX, listY, listX + listW, listY + listH);
        for (int i = 0; i <= visibleRows && scroll + i < filtered.size(); i++) {
            SourceEntry e = filtered.get(scroll + i);
            int ry = listY + i * ROW_H;
            boolean hover = pickerKey == null && mouseX >= listX && mouseX < listX + listW && mouseY >= ry && mouseY < ry + ROW_H;
            if (e == selected) {
                g.fill(listX, ry, listX + listW, ry + ROW_H, 0x663399FF);
            } else if (hover) {
                g.fill(listX, ry, listX + listW, ry + ROW_H, 0x33FFFFFF);
            }
            if (e.icon != null) {
                g.blit(e.icon, listX + 2, ry + 2, 0f, 0f, 16, 16, 16, 16);
            } else if (e.stack != null) {
                g.renderItem(e.stack, listX + 2, ry + 2);
            }
            int textW = listW - 26;
            g.drawString(this.font, this.font.plainSubstrByWidth(e.name.getString(), textW), listX + 22, ry + 2, 0xFFFFFF, false);
            g.drawString(this.font, this.font.plainSubstrByWidth(e.id, textW), listX + 22, ry + 11, 0x888888, false);
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int barH = Math.max(10, listH * visibleRows / filtered.size());
            int barY = listY + (listH - barH) * scroll / maxScroll;
            g.fill(listX + listW - 3, barY, listX + listW, barY + barH, 0xFF888888);
        }
        g.drawString(this.font, filtered.size() + " 件", listX, listY + listH + 0, 0x666666, false);

        // 右側: 選択中の変換元
        String sel = selected == null ? "← 左の一覧から変換元を選んでください"
                : "元: " + selected.name.getString() + " (" + selected.id + ")";
        g.drawString(this.font, this.font.plainSubstrByWidth(sel, rightW), rightX, 14, 0xFFFF88, false);

        super.render(g, mouseX, mouseY, partialTick);

        for (Label l : labels) {
            g.drawString(this.font, l.text, l.x, l.y, 0xAAAAAA, false);
        }
        if (!status.getString().isEmpty()) {
            int sy = this.height - 36;
            g.drawString(this.font, this.font.plainSubstrByWidth(status.getString(), rightW), rightX, sy, statusColor, false);
        }

        if (pickerKey != null) {
            renderPicker(g, mouseX, mouseY);
        }
    }

    private boolean inList(double mx, double my) {
        return mx >= listX && mx < listX + listW && my >= listY && my < listY + listH;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (pickerKey != null) {
            return button == 0 ? pickerClicked(mouseX, mouseY) : true;
        }
        if (button == 0 && inList(mouseX, mouseY)) {
            int idx = scroll + (int) ((mouseY - listY) / ROW_H);
            if (idx >= 0 && idx < filtered.size()) {
                select(filtered.get(idx));
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (pickerKey != null) {
            pickerScroll -= (int) Math.signum(delta);
            return true;
        }
        if (inList(mouseX, mouseY)) {
            scroll -= (int) Math.signum(delta);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (pickerKey != null) {
            if (keyCode == 256) { // ESC
                closePicker();
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (pickerKey != null) return true;
        return super.charTyped(codePoint, modifiers);
    }
}
