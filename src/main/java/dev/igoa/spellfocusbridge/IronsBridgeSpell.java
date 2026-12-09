// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.utils.SEHelper;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * GoetyのSpellとして振る舞い、中身はIron's Spellbooksのspellを呼ぶ。
 *
 * Iron's側のspellは種類によって「必要な仕組み」が違うので、呼び方を3通りに分けている:
 *  - DIRECT     : 単発。Iron's側の事前チェック(ターゲット探索など)を通してから onCast を直接呼ぶ
 *  - IRON       : Iron's本来の詠唱(attemptInitiateCast)に任せる。リキャスト型(召喚・Wall of Fireなど)用
 *  - IRON_START : 連続型(ブレスなど)用。Goetyの杖の最初のtickでIron's本来の詠唱を始める。
 *                 Iron's側が杖の使用を終わらせるので「押し続ける/離す」は無い。詠唱はIron's側の最大時間まで続き、
 *                 止めるにはもう一度使う(Iron'sは詠唱中の再発動をキャンセルとして扱う)。
 *                 mana・soulは開始時に1回払い、Goety側のクールダウンも開始時に付ける。
 *
 * soulは、DIRECT/IRONでは杖が SpellResult の前に払う(Goetyの補正込みの額)。発動できない状況でsoulだけ
 * 減らないよう、杖が呼ぶ conditionsMet で先に確認し、それでも発動できなかった場合は払い戻す。
 * IRON_STARTでは杖が払わないので、杖と同じ額(SoulUse)をこちらで払う。
 */
public class IronsBridgeSpell extends Spell {
    /** 杖に「使用を始める(最初のtickで useSpell を呼ぶ)」と認識させるための長い詠唱時間。 */
    private static final int HOLD_DURATION = 72000;

    private enum Route { DIRECT, IRON, IRON_START }

    private final ConversionDef def;
    private AbstractSpell cachedSpell;

    public IronsBridgeSpell(ConversionDef def) {
        this.def = def;
    }

    public ConversionDef def() {
        return def;
    }

    @Override public int defaultSoulCost() { return def.soulCost; }
    @Override public int defaultSpellCooldown() { return def.cooldown; }
    @Override public SpellType getSpellType() { return def.spellType(); }

    @Override
    public int defaultCastDuration() {
        return route() == Route.IRON_START ? HOLD_DURATION : def.castDuration;
    }

    // ---- 呼び方の判定 ----

    /** Iron's側のspellは他のmodも登録するので、使うタイミングで探す(見つかるまでは毎回再試行する)。 */
    private AbstractSpell ironsSpell() {
        if (cachedSpell == null) {
            AbstractSpell found = SpellRegistry.getSpell(def.ironsSpell);
            if (found != null) cachedSpell = found;
        }
        return cachedSpell;
    }

    private AbstractSpell usableSpell() {
        AbstractSpell spell = ironsSpell();
        if (spell == null || !spell.isEnabled()) {
            SpellFocusBridge.LOGGER.warn("Iron's spellが見つからない/無効: {}", def.ironsSpell);
            return null;
        }
        return spell;
    }

    private Route route() {
        AbstractSpell spell = ironsSpell();
        if (spell == null) return Route.DIRECT;
        String mode = def.castMode == null ? "auto" : def.castMode;
        if (mode.equals("direct")) return Route.DIRECT;
        if (spell.getCastType() == CastType.CONTINUOUS) return Route.IRON_START;
        if (mode.equals("iron")) return Route.IRON;
        // auto: リキャストを持つspell(召喚・Wall of Fireなど)だけIron's本来の詠唱に任せる
        return spell.getRecastCount(def.spellLevel, null) > 0 ? Route.IRON : Route.DIRECT;
    }

    // ---- 発動前の確認(杖が soul を払う前に呼ばれる) ----

    /**
     * 杖は、使い始めと使用中の毎tickに、soulを払う前にここを呼ぶ。
     * 発動できない状況(spellが無い・mana不足・ターゲットなし など)では false を返して、soulを無駄にさせない。
     * 毎tick呼ばれうるので、詠唱のキャンセルなどの副作用は起こさない。
     */
    @Override
    public boolean conditionsMet(ServerLevel level, LivingEntity caster) {
        boolean ok = checkConditions(level, caster);
        if (def.debug) {
            if (!ok) {
                dbg("使用不可: conditionsMet=false route={}", route());
            } else if (caster instanceof Player player && !player.isUsingItem()) {
                // 使い始めの1回だけ出す(使用中の毎tickは出さない)。soulの「払う前」の値
                dbg("使用開始: conditionsMet=true route={} souls={} mana={} 杖の消費soul={}", route(), souls(player),
                        MagicData.getPlayerMagicData(player).getMana(), wandCost(player, player.getMainHandItem()));
            }
        }
        return ok;
    }

    private boolean checkConditions(ServerLevel level, LivingEntity caster) {
        AbstractSpell spell = ironsSpell();
        if (spell == null || !spell.isEnabled()) return false;
        if (!(caster instanceof Player player)) return true;

        MagicData magic = MagicData.getPlayerMagicData(player);
        Route route = route();
        if (route != Route.DIRECT && isIronCasting(magic, spell)) {
            return true; // 詠唱中の再使用: Iron's側のキャンセルに任せる(新しい詠唱は始まらない)
        }
        if (!hasMana(player)) {
            notEnoughMana(player);
            return false;
        }
        if (route != Route.DIRECT && !spell.canBeCastedBy(def.spellLevel, CastSource.COMMAND, magic, player).isSuccess()) {
            return false;
        }
        if (magic.isCasting()) {
            return true; // 別のIron's詠唱の最中は、その詠唱の状態を書き換えないよう事前チェックを省く
        }
        // ターゲット系のspellは、ここでターゲットを探す(見つからなければfalse)
        boolean ok = spell.checkPreCastConditions(level, def.spellLevel, player, magic);
        magic.resetAdditionalCastData(); // 記録されたターゲット等は、実際の発動でもう一度取り直す
        return ok;
    }

    // ---- 単発・リキャスト型(杖が soul を払ったあとに呼ばれる) ----

    @Override
    public void SpellResult(ServerLevel level, LivingEntity caster, ItemStack staff, SpellStat spellStat) {
        if (caster instanceof Player player) {
            dbg("SpellResult: souls={} (払った後)", souls(player));
        }
        AbstractSpell spell = usableSpell();
        if (spell == null) {
            refund(caster, staff, "spellが見つからない");
            return;
        }
        Route route = route();
        dbg("route={} castType={}", route, spell.getCastType());

        if (route == Route.IRON_START) {
            return; // 連続型は useSpell で開始する(この場合は杖はsoulを払わない)
        }
        if (route == Route.IRON && caster instanceof ServerPlayer player) {
            if (!hasMana(player)) {
                notEnoughMana(player);
                refund(caster, staff, "mana不足");
                return;
            }
            boolean started = spell.attemptInitiateCast(staff, def.spellLevel, level, player,
                    CastSource.COMMAND, true, "mainhand");
            dbg("attemptInitiateCast -> {}", started);
            if (started) {
                spendMana(player);
            } else {
                refund(caster, staff, "詠唱を開始できなかった(詠唱中の再使用など)");
            }
            return;
        }
        direct(level, caster, spell, staff);
    }

    /** Iron's側の事前チェック(ターゲット探索など)を通してから、onCastを1回呼ぶ。 */
    private void direct(ServerLevel level, LivingEntity caster, AbstractSpell spell, ItemStack staff) {
        MagicData magic = MagicData.getPlayerMagicData(caster);
        if (caster instanceof Player player && !hasMana(player)) {
            notEnoughMana(player);
            refund(caster, staff, "mana不足");
            return;
        }
        boolean wasCasting = magic.isCasting();
        // ターゲット系のspellは、ここでターゲットを探して記録する(見つからなければfalse)
        if (!spell.checkPreCastConditions(level, def.spellLevel, caster, magic)) {
            dbg("checkPreCastConditions=false: 発動を止めました(ターゲットなど)");
            refund(caster, staff, "事前チェック失敗");
            return;
        }
        if (caster instanceof Player player) spendMana(player);

        dbg("onCast前: additionalCastData={} recast={}",
                describe(magic.getAdditionalCastData()), magic.getPlayerRecasts().hasRecastForSpell(spell));
        // mana消費・クールダウン・詠唱時間はIron's側を通さず、効果本体だけが発動する
        spell.onCast(level, def.spellLevel, caster, CastSource.COMMAND, magic);
        dbg("onCast後: additionalCastData={} recast={}",
                describe(magic.getAdditionalCastData()), magic.getPlayerRecasts().hasRecastForSpell(spell));
        // 単発では詠唱状態が「終わる」処理が走らないので、記録したターゲット等を残さない
        // (別のIron's詠唱の最中だった場合は、その詠唱のデータを消さないよう触らない)
        if (!wasCasting) {
            magic.resetAdditionalCastData();
        }
    }

    // ---- 連続型 ----

    /**
     * 杖の最初のtickで、Iron's本来の詠唱を開始する。
     * Iron'sの attemptInitiateCast は、中で杖の使用を終わらせる(stopUsingItem)ので、
     * 2tick目以降は呼ばれず、離したときの stopSpell も呼ばれない。
     */
    @Override
    public void useSpell(ServerLevel level, LivingEntity caster, ItemStack staff, int castTime, SpellStat spellStat) {
        if (castTime > 1 || route() != Route.IRON_START || !(caster instanceof ServerPlayer player)) return;
        AbstractSpell spell = usableSpell();
        if (spell == null) {
            player.stopUsingItem();
            return;
        }
        // 開始: manaとsoulが払えることを確認 -> Iron's詠唱を開始 -> 支払い
        if (!hasMana(player)) {
            notEnoughMana(player);
            player.stopUsingItem();
            return;
        }
        int soul = wandCost(player, staff);
        if (!canPaySoul(player, soul)) {
            player.stopUsingItem();
            return;
        }
        boolean started = spell.attemptInitiateCast(staff, def.spellLevel, level, player,
                CastSource.COMMAND, true, "mainhand");
        dbg("startSpell: attemptInitiateCast -> {}", started);
        if (!started) {
            // 詠唱中の再使用だった場合は、Iron's側がキャンセルして false を返す(支払いは不要)
            player.stopUsingItem();
            return;
        }
        spendMana(player);
        int before = souls(player);
        paySoul(player, soul);
        dbg("startSpell: soul {} -> {} (杖と同じ額 {})", before, souls(player), soul);
        // この後は杖の「完了」処理が走らないので、Goety側のクールダウンはここで付ける
        if (def.cooldown > 0 && !player.isCreative()) {
            SEHelper.addSpellCooldown(player, this, def.cooldown);
        }
    }

    private static boolean isIronCasting(MagicData magic, AbstractSpell spell) {
        return magic.isCasting() && spell.getSpellId().equals(magic.getCastingSpellId());
    }

    // ---- コスト ----

    private boolean hasMana(Player player) {
        if (def.manaCost <= 0 || player.isCreative()) return true;
        return MagicData.getPlayerMagicData(player).getMana() >= def.manaCost;
    }

    private void spendMana(Player player) {
        if (def.manaCost <= 0 || player.isCreative()) return;
        MagicData magic = MagicData.getPlayerMagicData(player);
        magic.setMana(magic.getMana() - def.manaCost);
    }

    private static void notEnoughMana(Player player) {
        player.displayClientMessage(Component.literal("manaが足りません"), true);
    }

    /**
     * 杖が実際に払うsoulの額。Goetyの補正(ローブの割引・環境・SoulCostUpなど)を含む。
     * 杖でない場合は、spell自身の計算値を使う。
     */
    private int wandCost(Player player, ItemStack staff) {
        if (def.soulCost <= 0) return 0;
        if (staff.getItem() instanceof IWand wand) {
            int cost = wand.SoulUse(player, staff);
            if (cost > 0) return cost;
        }
        return soulCost(player, staff);
    }

    private static int souls(Player player) {
        return SEHelper.getSoulAmountInt(player);
    }

    /** 連続型だけ: 杖は最後まで「完了」しないので、soulは開始時にこちらで払う。 */
    private boolean canPaySoul(Player player, int cost) {
        if (cost <= 0 || player.isCreative()) return true;
        if (!SEHelper.getSoulsAmount(player, cost)) {
            player.displayClientMessage(Component.literal("soulが足りません"), true);
            return false;
        }
        return true;
    }

    private void paySoul(Player player, int cost) {
        if (cost <= 0 || player.isCreative()) return;
        SEHelper.decreaseSouls(player, cost);
        SEHelper.sendSEUpdatePacket(player);
    }

    /**
     * 杖が払い済みのsoulを、発動できなかったときに戻す(DIRECT/IRONのみ。連続型は杖が払っていない)。
     * creativeでは杖が払わないので戻さない。
     */
    private void refund(LivingEntity caster, ItemStack staff, String reason) {
        if (!(caster instanceof Player player) || player.isCreative() || def.soulCost <= 0) return;
        if (!(staff.getItem() instanceof IWand)) return;
        int cost = wandCost(player, staff);
        if (cost <= 0) return;
        SEHelper.increaseSouls(player, cost);
        SEHelper.sendSEUpdatePacket(player);
        dbg("soulを{}戻しました(理由: {})", cost, reason);
    }

    // ---- 検証用ログ(configの debug_logging と、JSONの debug の両方が true のときだけ出る) ----

    private void dbg(String message, Object... args) {
        DebugLog.log(def.debug, def.id, message, args);
    }

    private static String describe(Object o) {
        return o == null ? "null" : o.getClass().getSimpleName();
    }
}
