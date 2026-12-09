// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.google.gson.annotations.SerializedName;
import net.minecraft.resources.ResourceLocation;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;

import java.util.Locale;

/** config/spellfocusbridge/focus_to_spell/*.json 1ファイル = 1変換(Goety Focus → Iron's spell)。 */
public class FocusToSpellDef implements Validatable {
    /** 生成されるIron's spellのID(例: "ignite_spell" -> spellfocusbridge:ignite_spell)。小文字・数字・_のみ。 */
    public String id;

    @SerializedName("display_name")
    public String displayName; // 省略可

    /** 元のGoety FocusのアイテムID(例: "goety:ignite_focus")。 */
    @SerializedName("goety_focus")
    public String goetyFocus;

    /** Iron's側の学派(属性)のID(例: "irons_spellbooks:fire")。 */
    @SerializedName("irons_school")
    public String ironsSchool = "irons_spellbooks:evocation";

    /** COMMON / UNCOMMON / RARE / EPIC / LEGENDARY */
    @SerializedName("min_rarity")
    public String minRarity = "COMMON";

    @SerializedName("max_level")
    public int maxLevel = 1;

    /** Iron's側のmana消費(レベル1)。 */
    @SerializedName("mana_cost")
    public int manaCost = 30;

    /** レベルが1上がるごとの追加mana。 */
    @SerializedName("mana_cost_per_level")
    public int manaCostPerLevel = 0;

    @SerializedName("cooldown_seconds")
    public double cooldownSeconds = 5.0;

    /**
     * Goety側のsoul消費(任意)。0(既定)ならsoulは消費せず、Iron's側のmanaだけを使う。
     * -1ならFocus本来のsoul消費、1以上ならその固定値を、manaと同時に消費する。
     */
    @SerializedName("soul_cost")
    public int soulCost = 0;

    /** 詠唱時間(tick)。-1ならFocus本来の詠唱時間を使う。0なら即発動。 */
    @SerializedName("cast_time")
    public int castTime = -1;

    /**
     * Goetyのspellに「杖」として渡すアイテム。"auto"ならspellの属性に合う杖を自動で選ぶ
     * (spellは杖の種類を見てボーナスを変えるものがあるため)。
     */
    @SerializedName("staff_item")
    public String staffItem = "auto";

    /** 連続/チャージ型spell用: 最大詠唱時間(tick)。 */
    @SerializedName("max_duration")
    public int maxDuration = 100;

    /** 連続/チャージ型spell用: 効果が出る間隔(tick)。-1ならspell本来の間隔、0なら毎tick。 */
    @SerializedName("pulse_interval")
    public int pulseInterval = -1;

    /**
     * trueなら、スニーク(shift)しながら詠唱したときにGoetyの「杖を持ってshift」の動作をさせる
     * (召喚体の解除・呼び戻し、上限チェックの免除など)。Goetyはshift動作の条件に「主手か副手に杖」を
     * 要求するため、詠唱の間だけ副手に杖を持たせた状態にして呼び出す。
     */
    @SerializedName("shift_behavior")
    public boolean shiftBehavior = true;

    /** 任意: trueにすると、変換元のGoety Focusを作るレシピを(全種類)削除する。 */
    @SerializedName("remove_source_recipes")
    public boolean removeSourceRecipes = false;

    /**
     * 任意: trueにすると、変換元のGoety Focusをクリエイティブタブから隠す。
     * アイテム自体は登録されたままで、既存のものや/giveは影響を受けない(削除しないので安全)。
     */
    @SerializedName("hide_source_item")
    public boolean hideSourceItem = false;

    /** trueにすると、杖・強化値・soul/mana・開始/終了などの動作をログに出す(検証用)。 */
    public boolean debug = false;

    @Override
    public String defId() {
        return id;
    }

    @Override
    public String validate() {
        if (id == null || !id.matches("[a-z0-9_]+")) return "idは小文字・数字・_のみ: " + id;
        if (goetyFocus == null || !goetyFocus.contains(":")) return "goety_focusが未指定/形式不正(例 goety:ignite_focus)";
        if (ResourceLocation.tryParse(goetyFocus) == null) return "goety_focusに使えない文字があります(小文字・数字・_ . - / のみ): " + goetyFocus;
        if (ironsSchool == null || !ironsSchool.contains(":")) return "irons_schoolの形式が不正(例 irons_spellbooks:fire)";
        if (ResourceLocation.tryParse(ironsSchool) == null) return "irons_schoolに使えない文字があります(小文字・数字・_ . - / のみ): " + ironsSchool;
        if (staffItem == null) return "staff_itemが未指定(autoまたはアイテムID)";
        if (!staffItem.equalsIgnoreCase("auto") && ResourceLocation.tryParse(staffItem) == null) {
            return "staff_itemに使えない文字があります(autoまたはアイテムID): " + staffItem;
        }
        if (maxLevel < 1) return "max_levelは1以上";
        if (maxDuration < 1) return "max_durationは1以上";
        try {
            SpellRarity.valueOf(minRarity.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return "min_rarityが不明: " + minRarity;
        }
        return null;
    }
}
