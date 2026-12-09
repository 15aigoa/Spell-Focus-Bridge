// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import com.Polarice3.Goety.api.items.magic.IFocus;
import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.api.magic.IBlockSpell;
import com.Polarice3.Goety.api.magic.IChargingSpell;
import com.Polarice3.Goety.api.magic.ISpell;
import com.Polarice3.Goety.api.magic.ITouchSpell;
import com.Polarice3.Goety.api.magic.SpellType;
import com.Polarice3.Goety.common.magic.Spell;
import com.Polarice3.Goety.common.magic.SpellStat;
import com.Polarice3.Goety.utils.SEHelper;
import com.Polarice3.Goety.utils.WandUtil;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.api.spells.CastType;
import io.redspace.ironsspellbooks.api.spells.SpellRarity;
import io.redspace.ironsspellbooks.api.util.Utils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Iron's SpellbooksのSpellとして振る舞い、中身はGoetyのFocus(のISpell)を呼ぶ。
 *
 * Goetyのspellは種類ごとに「効果を呼ぶ場所」が違い、本来は杖が呼び分けている。ここでは杖の代わりに呼ぶ:
 *  - 通常         : SpellResult(...)                       -> Iron's INSTANT/LONG
 *  - ITouchSpell  : touchResult(...)  (見ている生き物)       -> Iron's INSTANT/LONG
 *  - IBlockSpell  : rightBlock/blockResult (見ているブロック) -> Iron's INSTANT/LONG
 *  - IChargingSpell(連続/チャージ/ブレス): startSpell / useSpell(毎tick) / SpellResult(間隔ごと) / stopSpell
 *                                                            -> Iron's CONTINUOUS
 * 召喚spellは通常spellと同じ経路で、発動前に conditionsMet(召喚上限など)を確認する。
 */
public class FocusBridgeSpell extends AbstractSpell {
    private final FocusToSpellDef def;
    private final ResourceLocation spellId;
    private final DefaultConfig defaultConfig;

    private ISpell goetySpell;
    private Item focusItem;
    private Item staffItem;
    private boolean warnedMissing;

    /** プレイヤーごとの連続詠唱の状態(サーバースレッドからのみ触る)。 */
    private final Map<UUID, ChargeState> charging = new HashMap<>();

    /**
     * 詠唱を始めた時点で、スニーク(shift)していたか。詠唱時間のある spell では、効果が出る時点で
     * shiftを離していることがあるため、開始時の状態を覚えておく(サーバースレッドからのみ触る)。
     */
    private final Map<UUID, Boolean> castShift = new HashMap<>();

    /** 視線の先で見つけた対象。entityならTouch、posならBlock、どちらもnullなら対象不要。 */
    private static final class Target {
        LivingEntity entity;
        BlockPos pos;
        Direction dir;
    }

    /** 杖のNBT("Cool","Shots","Seconds")相当の状態。 */
    private static final class ChargeState {
        final ItemStack staff;
        int ticks;       // 詠唱開始からのtick(杖のCastTimeに相当)
        int cool;        // 間隔カウンタ
        int shots;       // 発射数
        int seconds;     // everCharge型のsoul支払い用タイマー(20tick分たまったら支払う)
        int pulses;      // 効果を出した回数(ログ用)
        long lastGameTime;

        ChargeState(ItemStack staff) {
            this.staff = staff;
        }
    }

    public FocusBridgeSpell(FocusToSpellDef def) {
        this.def = def;
        this.spellId = new ResourceLocation(SpellFocusBridge.MOD_ID, def.id);
        this.defaultConfig = new DefaultConfig()
                .setMinRarity(SpellRarity.valueOf(def.minRarity.toUpperCase(Locale.ROOT)))
                .setSchoolResource(new ResourceLocation(def.ironsSchool))
                .setMaxLevel(def.maxLevel)
                .setCooldownSeconds(def.cooldownSeconds)
                .build();
        this.baseManaCost = def.manaCost; // 連続系ではIron's仕様どおり、10tick(0.5秒)ごとに消費される
        this.manaCostPerLevel = def.manaCostPerLevel;
        this.baseSpellPower = 1;
        this.spellPowerPerLevel = 0;
        this.castTime = Math.max(def.castTime, 0);
    }

    @Override public ResourceLocation getSpellResource() { return spellId; }
    @Override public DefaultConfig getDefaultConfig() { return defaultConfig; }

    @Override
    public CastType getCastType() {
        if (isCharging()) return CastType.CONTINUOUS;
        return castTicks() > 0 ? CastType.LONG : CastType.INSTANT;
    }

    @Override
    public int getCastTime(int spellLevel) {
        return isCharging() ? def.maxDuration : castTicks();
    }

    // ---- 発動前チェック(mana消費の前) ----

    @Override
    public boolean checkPreCastConditions(Level level, int spellLevel, LivingEntity entity, MagicData magicData) {
        ISpell spell = goetySpell();
        if (spell == null || !(level instanceof ServerLevel serverLevel)) return false;

        ItemStack staff = createStaff();
        if (entity instanceof Player starter) {
            // 詠唱の開始時にshiftしていたかを記録する(効果が出る時点で離していても、解除の動作にするため)
            castShift.put(starter.getUUID(), starter.isShiftKeyDown() || starter.isCrouching());
        }
        // 召喚上限など、Goety側の発動条件(杖のcannotCastと同じ)。shift中は上限が免除される
        boolean conditions = withWand(entity, staff, () -> spell.conditionsMet(serverLevel, entity));
        if (!conditions) {
            dbg("conditionsMet=false (召喚上限など): 発動を止めました");
            return false;
        }
        if (entity instanceof Player player && !player.isCreative()) {
            int cost = soulCost(entity, staff);
            if (cost > 0 && !SEHelper.getSoulsAmount(player, cost)) {
                dbg("soul不足 cost={}: 発動を止めました", cost);
                player.displayClientMessage(Component.literal("soulが足りません"), true);
                return false;
            }
        }
        if (locate(serverLevel, entity, spell, staff) == null) {
            dbg("対象が見つかりません: 発動を止めました");
            if (entity instanceof Player player) {
                player.displayClientMessage(Component.literal("対象が見つかりません"), true);
            }
            return false;
        }
        return true;
    }

    // ---- 単発(通常/Touch/Block/召喚) ----

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource castSource, MagicData magicData) {
        if (isCharging()) {
            // 連続型の効果は onServerCastTick 側で出す。ここ(0.5秒ごと)では何もしない。
            return;
        }
        ISpell spell = goetySpell();
        if (spell != null && level instanceof ServerLevel serverLevel) {
            ItemStack staff = createStaff();
            Target target = locate(serverLevel, entity, spell, staff);
            logCastInfo(spell, entity, staff);
            if (target != null) {
                SpellStat stats = WandUtil.getStats(entity, spell);
                if (target.entity != null) {
                    if (pay(entity, staff)) {
                        withWand(entity, staff, () -> ((ITouchSpell) spell).touchResult(serverLevel, entity, target.entity, staff, stats));
                    }
                } else if (target.pos != null) {
                    IBlockSpell blockSpell = (IBlockSpell) spell;
                    // 杖と同じ順序: rightBlockで確認 -> 支払い -> blockResult
                    boolean right = withWand(entity, staff, () -> blockSpell.rightBlock(serverLevel, entity, target.pos, target.dir, stats));
                    if (right && pay(entity, staff)) {
                        withWand(entity, staff, () -> blockSpell.blockResult(serverLevel, entity, staff, target.pos, target.dir, stats));
                    }
                } else if (pay(entity, staff)) {
                    withWand(entity, staff, () -> spell.SpellResult(serverLevel, entity, staff, stats));
                }
            }
        }
        if (entity instanceof Player caster) {
            castShift.remove(caster.getUUID());
        }
        super.onCast(level, spellLevel, entity, castSource, magicData);
    }

    // ---- 連続/チャージ型 ----

    /** 毎tick呼ばれる。Goetyの杖の onUseTick(m_5929_) と同じ流れを再現する。 */
    @Override
    public void onServerCastTick(Level level, int spellLevel, LivingEntity entity, MagicData magicData) {
        if (!isCharging() || !(level instanceof ServerLevel serverLevel)) return;
        ISpell spell = goetySpell();
        if (spell == null) return;
        IChargingSpell chargingSpell = (IChargingSpell) spell;

        long now = level.getGameTime();
        ChargeState state = charging.get(entity.getUUID());
        if (state == null || now - state.lastGameTime > 20) {
            state = new ChargeState(createStaff()); // 前回の終了処理が漏れていた場合も新規扱い
            charging.put(entity.getUUID(), state);
        }
        state.lastGameTime = now;

        SpellStat stats = WandUtil.getStats(entity, spell);
        state.ticks++;
        if (state.ticks == 1) {
            dbg("startSpell");
            logCastInfo(spell, entity, state.staff);
            spell.startSpell(serverLevel, entity, state.staff, stats);
        }
        spell.useSpell(serverLevel, entity, state.staff, state.ticks, stats);

        int castUp = chargingSpell.castUp(entity, state.staff);
        if (state.ticks >= castUp || castUp <= 0) {
            state.cool++;
            int interval = def.pulseInterval >= 0 ? def.pulseInterval
                    : chargingSpell.Cooldown(entity, state.staff, state.shots);
            if (state.cool >= interval) {
                state.cool = 0;
                int shotLimit = chargingSpell.shotsNumber(entity, state.staff);
                if (shotLimit > 0) state.shots++;
                state.pulses++;
                if (state.pulses == 1 || state.pulses % 20 == 0) {
                    dbg("pulse #{} (tick {}, shots {}/{})", state.pulses, state.ticks, state.shots, shotLimit);
                }
                if (!pulse(serverLevel, entity, spell, chargingSpell, state, interval)) {
                    dbg("soul不足のため詠唱を止めます (pulse #{})", state.pulses);
                    cancelCast(entity);
                    return;
                }
                if (shotLimit > 0 && state.shots >= shotLimit) {
                    dbg("規定の発射数に達したため詠唱を止めます (shots {}/{})", state.shots, shotLimit);
                    cancelCast(entity);
                }
            }
        }
    }

    /** 終了時・キャンセル時。Goetyの杖の releaseUsing(m_5551_) に相当する stopSpell を呼ぶ。 */
    @Override
    public void onServerCastComplete(Level level, int spellLevel, LivingEntity entity, MagicData magicData, boolean cancelled) {
        castShift.remove(entity.getUUID());
        if (level instanceof ServerLevel serverLevel) {
            ChargeState state = charging.remove(entity.getUUID());
            ISpell spell = goetySpell();
            if (state != null && spell != null) {
                dbg("stopSpell: ticks={} pulses={} shots={} cancelled={}", state.ticks, state.pulses, state.shots, cancelled);
                ItemStack focus = focusItem == null ? ItemStack.EMPTY : new ItemStack(focusItem);
                spell.stopSpell(serverLevel, entity, state.staff, focus, state.ticks, WandUtil.getStats(entity, spell));
            }
        }
        super.onServerCastComplete(level, spellLevel, entity, magicData, cancelled); // 詠唱状態のリセット(必須)
    }

    /** 1回分の効果。杖の MagicResults と同じ: soul確認 -> (everCharge型は20回に1回)支払い -> SpellResult。 */
    private boolean pulse(ServerLevel level, LivingEntity caster, ISpell spell, IChargingSpell chargingSpell, ChargeState state, int interval) {
        if (caster instanceof Player player && !player.isCreative()) {
            int cost = soulCost(caster, state.staff);
            if (cost > 0 && !SEHelper.getSoulsAmount(player, cost)) return false;
            boolean spent = true;
            if (chargingSpell.everCharge()) {
                // 「1秒あたりのコスト」型: 効果の間隔(最低1tick)ぶんの時間をためて、20tickごとに1回支払う。
                // 間隔0(毎tick)なら従来どおり20回に1回で、pulse_intervalを変えても1秒あたりのコストは変わらない。
                state.seconds += Math.max(1, interval);
                if (state.seconds < 20) {
                    spent = false;
                } else {
                    state.seconds = 0;
                }
            }
            if (spent && cost > 0) {
                dbg("soul -{} (pulse #{})", cost, state.pulses);
                SEHelper.decreaseSouls(player, cost);
                SEHelper.sendSEUpdatePacket(player);
            }
        }
        withWand(caster, state.staff, () -> spell.SpellResult(level, caster, state.staff, WandUtil.getStats(caster, spell)));
        return true;
    }

    private static void cancelCast(LivingEntity entity) {
        if (entity instanceof ServerPlayer serverPlayer) {
            Utils.serverSideCancelCast(serverPlayer, true);
        }
    }

    private boolean isCharging() {
        ISpell s = goetySpell();
        return s instanceof IChargingSpell && !(s instanceof ITouchSpell) && !(s instanceof IBlockSpell);
    }

    // ---- 対象の探索(単発用) ----

    /** 視線の先の対象を探す。見つからなければnull。ここではGoetyの効果は一切発動しない。 */
    private Target locate(ServerLevel level, LivingEntity caster, ISpell spell, ItemStack staff) {
        boolean touch = spell instanceof ITouchSpell;
        boolean block = spell instanceof IBlockSpell;
        if (!touch && !block) {
            return new Target(); // 対象不要のspell(通常・召喚・連続)
        }
        SpellStat stats = WandUtil.getStats(caster, spell);

        if (touch) {
            double reach = reach(caster, ForgeMod.ENTITY_REACH.get(), 3.0);
            LivingEntity found = findLookedAtEntity(level, caster, reach);
            if (found != null && ((ITouchSpell) spell).targetConditions(level, caster, found, staff, stats)) {
                Target t = new Target();
                t.entity = found;
                return t;
            }
        }
        if (block) {
            double reach = reach(caster, ForgeMod.BLOCK_REACH.get(), 4.5);
            HitResult hit = caster.pick(reach, 1.0F, false);
            if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
                Target t = new Target();
                t.pos = blockHit.getBlockPos();
                t.dir = blockHit.getDirection();
                return t;
            }
        }
        return null;
    }

    private static LivingEntity findLookedAtEntity(ServerLevel level, LivingEntity caster, double reach) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(reach));
        AABB box = caster.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(
                caster, eye, end, box,
                e -> !e.isSpectator() && e.isPickable() && e instanceof LivingEntity,
                reach * reach);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity living)) return null;
        // 壁越しは対象にしない
        BlockHitResult wall = level.clip(new ClipContext(eye, hit.getLocation(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return wall.getType() == HitResult.Type.MISS ? living : null;
    }

    private static double reach(LivingEntity caster, Attribute attribute, double fallback) {
        AttributeInstance inst = caster.getAttribute(attribute);
        return inst == null ? fallback : inst.getValue();
    }

    // ---- shift詠唱(杖を持っている状態にして呼ぶ) ----

    /**
     * Goetyのspellは「shift動作」の条件に「スニーク中 かつ 主手か副手に杖(IWand)」を要求する
     * (召喚体の解除・呼び戻し、召喚上限の免除など。41種のspellが使う)。
     * Iron's経由では杖を持っていないので、shift動作にしたいときだけ、呼び出しの間だけ副手に杖を持たせる。
     * さらにGoetyは「今この瞬間のスニーク状態」を見るため、詠唱の途中でshiftを離していても、
     * 開始時にshiftしていたなら、呼び出しの間だけスニーク状態にする。終わったら必ず元に戻す。
     * 同じtick内で入れ替えて戻すだけなので、クライアントの見た目は変わらない。
     */
    private <T> T withWand(LivingEntity caster, ItemStack staff, Supplier<T> action) {
        if (!def.shiftBehavior || !(caster instanceof Player player) || staff.isEmpty()) {
            return action.get();
        }
        boolean currentlyShifting = player.isShiftKeyDown() || player.isCrouching();
        Boolean recorded = castShift.get(player.getUUID());
        boolean shifting = recorded != null ? recorded : currentlyShifting; // 開始時の状態を優先
        if (!shifting) {
            return action.get();
        }
        boolean needWand = WandUtil.findWand(player).isEmpty();
        boolean needShift = !currentlyShifting;
        if (!needWand && !needShift) {
            return action.get();
        }
        NonNullList<ItemStack> offhand = player.getInventory().offhand;
        ItemStack originalOffhand = offhand.get(0);
        boolean originalShiftFlag = player.isShiftKeyDown();
        if (needWand) offhand.set(0, staff);
        if (needShift) player.setShiftKeyDown(true);
        dbg("shift詠唱: 一時的に{}{}で呼び出します", needWand ? "副手に杖(" + ForgeRegistries.ITEMS.getKey(staff.getItem()) + ")を持たせ " : "",
                needShift ? "スニーク状態にして(詠唱中にshiftを離していたため)" : "");
        try {
            return action.get();
        } finally {
            if (needShift) player.setShiftKeyDown(originalShiftFlag);
            if (needWand) offhand.set(0, originalOffhand);
        }
    }

    private void withWand(LivingEntity caster, ItemStack staff, Runnable action) {
        withWand(caster, staff, () -> {
            action.run();
            return Boolean.TRUE;
        });
    }

    // ---- 検証用ログ(JSONで "debug": true のときだけ出る) ----

    private void dbg(String message, Object... args) {
        DebugLog.log(def.debug, def.id, message, args);
    }

    /** 杖の種類・杖ボーナス(rightStaff)・強化値(potency等)をログに出す。 */
    private void logCastInfo(ISpell spell, LivingEntity caster, ItemStack staff) {
        if (!def.debug) return;
        boolean rightStaff = spell instanceof Spell s && s.rightStaff(staff);
        SpellStat st = WandUtil.getStats(caster, spell);
        dbg("staff={} rightStaff={} potency={} duration={} range={}",
                ForgeRegistries.ITEMS.getKey(staff.getItem()), rightStaff, st.getPotency(), st.getDuration(), st.getRange());
    }

    // ---- soul ----

    /** soulを支払う(単発用)。支払えなければfalse。creativeは無料。 */
    private boolean pay(LivingEntity caster, ItemStack staff) {
        if (!(caster instanceof Player player) || player.isCreative()) return true;
        int cost = soulCost(caster, staff);
        if (cost <= 0) {
            dbg("soul消費なし (cost=0)");
            return true;
        }
        if (!SEHelper.getSoulsAmount(player, cost)) {
            dbg("soul不足 cost={}", cost);
            return false;
        }
        dbg("soul -{} (払う前 {})", cost, SEHelper.getSoulAmountInt(player));
        SEHelper.decreaseSouls(player, cost);
        SEHelper.sendSEUpdatePacket(player);
        return true;
    }

    private int soulCost(LivingEntity caster, ItemStack staff) {
        if (def.soulCost >= 0) return def.soulCost;
        ISpell s = goetySpell();
        return s == null ? 0 : s.soulCost(caster, staff);
    }

    // ---- Goety側の解決 ----

    /** Focusは他modが登録するので、使うタイミングで探す(見つかるまでは毎回再試行する)。 */
    private ISpell goetySpell() {
        if (goetySpell == null) {
            ResourceLocation focusId = ResourceLocation.tryParse(def.goetyFocus);
            Item item = focusId == null ? null : ForgeRegistries.ITEMS.getValue(focusId);
            if (item instanceof IFocus focus) {
                focusItem = item;
                goetySpell = focus.getSpell();
            } else if (!warnedMissing) {
                warnedMissing = true;
                SpellFocusBridge.LOGGER.error("Goety Focusが見つからない(またはFocusではない): {}", def.goetyFocus);
            }
        }
        return goetySpell;
    }

    private int castTicks() {
        if (def.castTime >= 0) return def.castTime;
        ISpell s = goetySpell();
        return s == null ? 0 : s.defaultCastDuration();
    }

    /**
     * Goetyのspellに渡す「杖」の種類を決める。
     * JSONで指定があればそれ。"auto"なら、spellの属性に対応する杖(対応属性が最も少ないもの=専用の杖)を選ぶ。
     */
    private Item resolveStaffItem() {
        if (staffItem != null) return staffItem;
        String configured = def.staffItem;
        if (configured != null && !configured.isEmpty() && !configured.equalsIgnoreCase("auto")) {
            ResourceLocation staffId = ResourceLocation.tryParse(configured);
            Item item = staffId == null ? null : ForgeRegistries.ITEMS.getValue(staffId);
            if (item != null && item != Items.AIR) {
                staffItem = item;
                return item;
            }
            SpellFocusBridge.LOGGER.warn("{}: staff_item {} が見つからないので自動選択にします", def.id, configured);
        }
        ISpell spell = goetySpell();
        Item best = null;
        if (spell != null) {
            SpellType type = spell.getSpellType();
            int bestSize = Integer.MAX_VALUE;
            for (Item item : ForgeRegistries.ITEMS) {
                if (item instanceof IWand wand) {
                    List<SpellType> types = wand.getSpellTypes();
                    if (types.contains(type) && types.size() < bestSize) {
                        best = item;
                        bestSize = types.size();
                    }
                }
            }
        }
        if (best == null) {
            best = ForgeRegistries.ITEMS.getValue(new ResourceLocation("goety", "dark_wand"));
        }
        if (best != null && spell != null) {
            staffItem = best;
            SpellFocusBridge.LOGGER.info("{}: 杖として {} を使います", def.id, ForgeRegistries.ITEMS.getKey(best));
        }
        return best;
    }

    /** Goetyのspellに渡す「杖」。Goety側が杖のNBTを前提にしているので、空のNBTを持たせる。 */
    private ItemStack createStaff() {
        Item item = resolveStaffItem();
        ItemStack stack = new ItemStack(item == null ? Items.AIR : item);
        stack.getOrCreateTag();
        return stack;
    }
}
