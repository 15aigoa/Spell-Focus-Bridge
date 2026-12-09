// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.Polarice3.Goety.api.magic.SpellType;
import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/** config/spellfocusbridge/spell_to_focus/*.json 1ファイル = 1変換(Iron's spell → Goety Focus)。 */
public class ConversionDef implements Validatable {
    /** 生成されるFocusのID(例: "fireball_focus" -> spellfocusbridge:fireball_focus)。小文字・数字・_のみ。 */
    public String id;

    @SerializedName("display_name")
    public String displayName; // 省略可

    /** 元のIron's spellのID(例: "irons_spellbooks:fireball")。 */
    @SerializedName("irons_spell")
    public String ironsSpell;

    /** 発動するspellレベル(1以上)。 */
    @SerializedName("spell_level")
    public int spellLevel = 1;

    /** Goety側の属性。none/necromancy/nether/ill/frost/geomancy/wind/storm/abyss/wild/void */
    @SerializedName("goety_school")
    public String goetySchool = "none";

    /** Goety杖が支払うsoul消費。 */
    @SerializedName("soul_cost")
    public int soulCost = 10;

    /** 任意: soulと同時に、プレイヤーのIron's manaからも引く量(0(既定)ならmana消費なし=soulのみ)。 */
    @SerializedName("mana_cost")
    public int manaCost = 0;

    /** 詠唱時間(tick)。0なら即発動。 */
    @SerializedName("cast_duration")
    public int castDuration = 0;

    /** クールダウン(tick)。 */
    public int cooldown = 20;

    /**
     * 詠唱方式。
     *  auto(既定)  : 連続型・リキャスト型はIron's本来の詠唱に任せ、それ以外は単発で呼ぶ
     *  direct      : 常に単発で呼ぶ(従来の動作)
     *  iron        : 常にIron's本来の詠唱に任せる(Iron's側の詠唱時間もかかる)
     */
    @SerializedName("cast_mode")
    public String castMode = "auto";

    /**
     * 任意: trueにすると、変換元のIron's spellを、スペルブック・スクロール・剣などから使えなくする
     * (詠唱前イベントをキャンセルする)。コマンド詠唱と、このmodのFocusからの呼び出しは影響を受けない。
     * spell自体は登録されたままなので、スクロール等のアイテムは残る。
     */
    @SerializedName("disable_source_spell")
    public boolean disableSourceSpell = false;

    /** trueにすると、Iron's spellを呼ぶ前後の状態をログに出す(検証用)。 */
    public boolean debug = false;

    public SpellType spellType() {
        for (SpellType t : SpellType.values()) {
            if (t.name().equals(goetySchool.toUpperCase(Locale.ROOT))) return t;
        }
        return SpellType.NONE;
    }

    @Override
    public String defId() {
        return id;
    }

    @Override
    public String validate() {
        if (id == null || !id.matches("[a-z0-9_]+")) return "idは小文字・数字・_のみ: " + id;
        if (id.equals(SpellFocusBridge.TOOL_ID)) return "このidは変換ツールが使用中です: " + id;
        if (ironsSpell == null || !ironsSpell.contains(":")) return "irons_spellが未指定/形式不正(例 irons_spellbooks:fireball)";
        if (ResourceLocation.tryParse(ironsSpell) == null) return "irons_spellに使えない文字があります(小文字・数字・_ . - / のみ): " + ironsSpell;
        if (spellLevel < 1) return "spell_levelは1以上";
        if (castMode == null || !(castMode.equals("auto") || castMode.equals("direct") || castMode.equals("iron"))) {
            return "cast_modeは auto / direct / iron のどれか: " + castMode;
        }
        boolean known = false;
        for (SpellType t : SpellType.values()) known |= t.name().equals(goetySchool.toUpperCase(Locale.ROOT));
        if (!known) return "goety_schoolが不明: " + goetySchool;
        return null;
    }
}
