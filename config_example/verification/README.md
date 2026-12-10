# Verification guide / 検証ガイド

## English

JSON files and procedures for checking every feature of Spell Focus Bridge in-game.
Expected results were derived from reading the Iron's Spellbooks and Goety code. Numbers (8 vexes, 3–5 vexes,
100 shots, soul 2/4/18, ...) are Goety's defaults and change if you change Goety's config.
Log messages written by this mod are in Japanese; the English text below quotes the key tokens (`startSpell`, `pulse #20`, `soul -2`, ...).

### Preparation
1. Copy `spell_to_focus/*.json` to `config/spellfocusbridge/spell_to_focus/` and `focus_to_spell/*.json` to `config/spellfocusbridge/focus_to_spell/`, then restart.
   **Delete older copies of the same files first**: if two files use the same `id`, the later one (by file name) is skipped with an error in the log.
2. To see debug logs, set `debug_logging = true` in `config/spellfocusbridge/spellfocusbridge-common.toml` (created on first launch; default `false`). Both this switch and `"debug": true` in the JSON are required. Search the log for `[verify_`.
3. Test in survival mode (creative mode consumes no soul or mana).
4. Getting the spells (Focus → spell tests, needs OP):
   - `/createScroll spellfocusbridge:<id> 1`: a scroll. **No mana is consumed and cooldowns are ignored** (Iron's rule).
   - `/cast @s spellfocusbridge:<id> 1`: command cast. No mana or cooldown either.
   - **To check mana, use a spellbook**: inscribe the scroll at Iron's inscription table, equip the book and select the spell.
5. Getting the Focuses (spell → Focus tests): creative tab "Tools & Utilities" or `/give @s spellfocusbridge:<id>`. Use them in a Goety wand as usual.

### A. Goety Focus → Iron's spell (`focus_to_spell/`)

| # | What to check | JSON | Steps | Expected |
|---|---|---|---|---|
| 1 | Summon limit | `verify_vex_auto` | Cast repeatedly **without sneaking**; count with `/execute if entity @e[type=goety:vex_servant]` | Casting is refused once the count reaches `vexLimit` (default 8, `config/goety/goety-spells.toml`); log `conditionsMet=false`. The check runs before the cast, so the total can overshoot (e.g. 7 → 12) |
| 2 | Wand bonus (auto) | `verify_vex_auto` | `/kill @e[type=goety:vex_servant]`, cast, count; repeat | Log `staff=goety:ominous_staff rightStaff=true`; **3–5 vexes** per cast |
| 3 | Mismatched wand | `verify_vex_dark_wand` | Same as 2 | Log `rightStaff=false`; **exactly 3** per cast |
| 4 | Potency comes from attributes | `verify_vex_auto` | `/attribute @s goety:spell_potency base set 3`, cast; reset with `... base set 0` | `potency` in the log rises; vex weapons get enchantments |
| 5 | Mana + soul together | `verify_vex_both_costs` | Cast from a spellbook | Mana −5 and soul −18 (log `soul -18`) |
| 6 | Continuous: start to end | `verify_fire_breath` | Cast and keep holding | Log `startSpell`, `pulse #1`, `#20`, `#40`, …; at 100 shots the cast stops and `stopSpell ... shots=100` is logged |
| 7 | Continuous: cancel | `verify_fire_breath` | Release the key early | `stopSpell ... cancelled=true` |
| 8 | Continuous: Iron's max duration | `verify_fire_breath_short` | Keep holding | Stops after about 40 ticks (before the 100-shot limit) |
| 9 | Continuous: soul per second | `verify_fire_breath_soul` | Keep holding | `soul -2` at `pulse #20`, `#40`, `#60`, … (once per second) |
| 10 | Pulse interval keeps soul per second | `verify_fire_breath_slow` | Keep holding | Pulses every 10 ticks; `soul -2` every 2nd pulse (still once per second) |
| 11 | Continuous: mana every 0.5 s | `verify_fire_breath` | Cast from a spellbook | Mana −5 every 10 ticks |
| 12 | Non-ever-charge type | `verify_steaming` | Keep holding | Pulses every 2 ticks, `soul -4` **per pulse** (fast drain); stops when soul runs out |

**Shift behavior** (Goety's "sneak with a wand" behavior; JSON key `shift_behavior`):

| # | JSON | Steps | Expected |
|---|---|---|---|
| S1 | `verify_vex_auto` | Summon a few vexes, then **sneak** and cast | No new vexes; your vexes are dismissed (smoke and sound) |
| S2 | `verify_vex_auto` | Summon up to the limit, then sneak and cast | Allowed even at the limit (the limit check is waived while sneaking) |
| S3 | `verify_vex_shift_off` | Same as S1 | Shift behavior is off: a normal summon (blocked at the limit) |
| S4 | `verify_vex_auto` | Hold another item (a torch, …) in the **off hand** and do S1 | The off-hand item is still there afterwards (it is swapped temporarily and restored) |
| S5 | another summon Focus | Sneak and cast | Your minions are recalled to you |
| S6 | `verify_vex_auto` | Start a sneak cast, **release sneak before the cast finishes** | Still dismisses (the sneak state at the start of the cast is used) |

**Source removal** (`remove_source_recipes`, `hide_source_item`) with `verify_src_vex_remove`:

| # | Steps | Expected |
|---|---|---|
| R4 | Look up the recipes of `goety:vexing_focus` (JEI/EMI, including Goety's own crafting) | The recipes are gone; log says how many were removed |
| R5 | Check the creative tabs | `goety:vexing_focus` is hidden (still obtainable with `/give`); a warning is logged if hiding fails |
| R6 | Use the converted `[verify] Vex ...` spell | Works (it is a separate spell) |

### B. Iron's spell → Goety Focus (`spell_to_focus/`)

| # | JSON | Expected |
|---|---|---|
| A | `verify_s2f_fireball` | Baseline: works. Log `route=DIRECT` |
| B | `verify_s2f_fire_breath` | `route=IRON_START`. Starts when used and runs until Iron's maximum duration **without holding** (like the original); using the Focus again stops it (`attemptInitiateCast -> false`) |
| C | `verify_s2f_chain_lightning` | `route=DIRECT`. Needs a target in view; with no target nothing is cast |
| D | `verify_s2f_summon_vex` | `route=IRON`. First use summons after Iron's cast time; the second use is Iron's recast and dismisses the summons |
| E | `verify_s2f_wall_of_fire` | `route=IRON`. Same flow as the original Iron's spell |

**Soul and cooldown:**

| # | JSON | Steps | Expected |
|---|---|---|---|
| T1 | `verify_s2f_chain_lightning_soul` | Use with **no target** | Nothing is cast and the soul does not change |
| T2 | same | Use on a target | Soul decreases by the cost shown in the wand tooltip (`soul_cost` is a base value; Goety's modifiers such as robe discounts apply). The log shows `souls=<before>` and `souls=<after>` |
| T3 | a Focus with `mana_cost` > 0 | Use without enough mana | A "not enough mana" message appears and the soul does not change |
| C3 | `verify_s2f_fire_breath_soul` | Use once | Soul is paid once at the start, in the same amount as T2; Goety's cooldown is applied (you cannot use the same Focus again, even to stop it, until it ends) |
| C4 | a recast Focus or `cast_mode: iron` | Use again while casting | No new cast; the net soul change is 0 (log says the soul was refunded) |

**Disabling the source spell** (`disable_source_spell`) with `verify_s2f_fireball_disable_source`:

| # | Steps | Expected |
|---|---|---|
| R1 | Use `/createScroll irons_spellbooks:fireball 1` | A "this spell was converted and cannot be used" message appears; no cast |
| R2 | Use the converted Focus | Still works (it is cast as a command cast) |
| R3 | `/cast @s irons_spellbooks:fireball 1` | Works (command casts are not blocked) |

### C. Startup validation (`negative/`)
Copy `negative/spell_to_focus/*.json` and `negative/focus_to_spell/*.json` to the matching config folders and start the game.

| # | File | Expected |
|---|---|---|
| N1 | `bad_id_format.json` (uppercase in `irons_spell`) | The game starts; the log says the file was skipped because of invalid characters |
| N2 | `dup_a.json` + `dup_b.json` (same `id`) | The game starts; the second file is skipped with a "duplicate id" error |
| N3 | `focus_to_spell/bad_school.json` (space and uppercase in `irons_school`) | The game starts; the file is skipped |
| N4 | `focus_to_spell/dup_a.json` + `dup_b.json` | Same as N2 |
| N5 | all of the above together | The game still starts; the icon pack is generated without errors |

Remove the `negative/` files afterwards.

If a result differs from the expectation, please open an issue with the `[verify_...]` log lines: https://github.com/15aigoa/Spell-Focus-Bridge/issues

## 日本語

Spell Focus Bridge のすべての機能を、ゲーム内で確かめるための JSON と手順です。
期待する結果は、Iron's Spellbooks と Goety のコードを読んで立てたものです。数字（8 体・3〜5 体・100 回・soul 2/4/18 など）は
Goety の既定値で、Goety の設定を変えていれば変わります。このmodが出すログは日本語です。

### 準備
1. `spell_to_focus/*.json` を `config/spellfocusbridge/spell_to_focus/` に、`focus_to_spell/*.json` を `config/spellfocusbridge/focus_to_spell/` にコピーして起動します。
   **先に、同じファイルの古いコピーを消してください。** `id` が同じファイルが 2 つあると、ファイル名順で後のものがスキップされ、ログにエラーが出ます。
2. デバッグログを出すには、`config/spellfocusbridge/spellfocusbridge-common.toml` の `debug_logging` を `true` にします（初回起動後にできます。既定は `false`）。このスイッチと、JSON の `"debug": true` の両方が必要です。ログは `[verify_` で検索します。
3. サバイバルで確認します（creative は soul と mana を消費しません）。
4. spell の入手（Focus → spell の確認用。OP が必要）:
   - `/createScroll spellfocusbridge:<id> 1`: スクロール。**mana は消費されず、クールダウンも無視されます**（Iron's の仕様）。
   - `/cast @s spellfocusbridge:<id> 1`: コマンド詠唱。こちらも mana・クールダウンなしです。
   - **mana を確認したいときはスペルブック経由**にします。Iron's の碑文テーブルでスクロールをスペルブックに書き込み、装備して選択します。
5. Focus の入手（spell → Focus の確認用）: クリエイティブの「道具」タブ、または `/give @s spellfocusbridge:<id>`。Goety の杖で、いつもどおり使います。

### A. Goety Focus → Iron's spell（`focus_to_spell/`）

| # | 確認すること | JSON | 手順 | 期待する結果 |
|---|---|---|---|---|
| 1 | 召喚上限 | `verify_vex_auto` | **スニークせずに**繰り返し詠唱し、`/execute if entity @e[type=goety:vex_servant]` で数える | 上限（`config/goety/goety-spells.toml` の `vexLimit`、既定 8）に達すると詠唱できず、ログに `conditionsMet=false`。確認は詠唱の前に 1 回なので、上限を超えることがある（例: 7 → 12） |
| 2 | 杖ボーナス（auto） | `verify_vex_auto` | `/kill @e[type=goety:vex_servant]` → 詠唱 → 数える。繰り返す | ログ `staff=goety:ominous_staff rightStaff=true`、1 回で **3〜5 体** |
| 3 | 合わない杖 | `verify_vex_dark_wand` | 2 と同じ | ログ `rightStaff=false`、毎回 **3 体ちょうど** |
| 4 | 強化値は属性から計算される | `verify_vex_auto` | `/attribute @s goety:spell_potency base set 3` → 詠唱。戻すときは `... base set 0` | ログの `potency` が増え、Vex の武器にエンチャントが付く |
| 5 | mana と soul の同時消費 | `verify_vex_both_costs` | スペルブックから詠唱 | mana が 5、soul が 18 減る（ログ `soul -18`） |
| 6 | 連続系: 開始〜終了 | `verify_fire_breath` | 詠唱して押し続ける | ログに `startSpell`、`pulse #1`、`#20`、`#40`…。100 回（発射数の上限）で止まり、`stopSpell ... shots=100` |
| 7 | 連続系: キャンセル | `verify_fire_breath` | 途中でキーを離す | `stopSpell ... cancelled=true` |
| 8 | 連続系: Iron's 側の最大時間 | `verify_fire_breath_short` | 押し続ける | 約 40tick で止まる（発射数の上限 100 より先） |
| 9 | 連続系: soul（1 秒あたり） | `verify_fire_breath_soul` | 押し続ける | `soul -2` が `pulse #20`、`#40`、`#60`… で出る（1 秒に 1 回） |
| 10 | 間隔を変えても soul は 1 秒あたり | `verify_fire_breath_slow` | 押し続ける | pulse は 10tick ごと。`soul -2` は 2 回に 1 回（1 秒ごと） |
| 11 | 連続系: mana（0.5 秒ごと） | `verify_fire_breath` | スペルブックから詠唱 | 10tick ごとに mana が 5 ずつ減る |
| 12 | 非 ever 型 | `verify_steaming` | 押し続ける | pulse が 2tick ごとで、**pulse ごとに** `soul -4`（消費が速い）。soul が尽きると止まる |

**shift 動作**（Goety の「杖を持ってスニーク」の動作。JSON の `shift_behavior`）:

| # | JSON | 手順 | 期待する結果 |
|---|---|---|---|
| S1 | `verify_vex_auto` | Vex を数体召喚 → **スニークして**詠唱 | 新しくは召喚されず、自分の Vex が全部消える（煙とサウンド） |
| S2 | `verify_vex_auto` | 上限まで召喚 → スニークして詠唱 | 上限でも詠唱できる（スニーク中は上限チェックが免除される） |
| S3 | `verify_vex_shift_off` | S1 と同じ | shift 動作が無効なので、通常の召喚になる（上限では止まる） |
| S4 | `verify_vex_auto` | **副手**に別のアイテム（松明など）を持って S1 を行う | 詠唱後も副手のアイテムがそのまま残る（一時的に入れ替えて戻す作り） |
| S5 | 別の召喚系 Focus | スニークして詠唱 | 召喚体が自分の位置に呼び戻される |
| S6 | `verify_vex_auto` | スニークして詠唱を始め、**詠唱が終わる前に shift を離す** | 離しても解除になる（詠唱開始時のスニーク状態を使う） |

**元を消す設定**（`remove_source_recipes`、`hide_source_item`）。`verify_src_vex_remove` を使います:

| # | 手順 | 期待する結果 |
|---|---|---|
| R4 | `goety:vexing_focus` のレシピを JEI/EMI などで確認（Goety の専用の作成台を含む） | レシピが無くなっている。ログに削除件数が出る |
| R5 | クリエイティブのタブを見る | `goety:vexing_focus` が表示されない（`/give` では出せる）。隠せないときはログに警告 |
| R6 | 変換後の `[検証] Vex ...` の spell を使う | 使える（別の spell なので） |

### B. Iron's spell → Goety Focus（`spell_to_focus/`）

| # | JSON | 期待する結果 |
|---|---|---|
| A | `verify_s2f_fireball` | 基準。動く。ログ `route=DIRECT` |
| B | `verify_s2f_fire_breath` | `route=IRON_START`。使うと始まり、**押し続けなくても** Iron's 側の最大時間まで続く（元と同じ）。もう一度使うと止まる（`attemptInitiateCast -> false`） |
| C | `verify_s2f_chain_lightning` | `route=DIRECT`。視線の先に対象が必要。いないと発動しない |
| D | `verify_s2f_summon_vex` | `route=IRON`。1 回目は Iron's の詠唱時間のあとで召喚。2 回目は Iron's の再詠唱で、召喚体が解除される |
| E | `verify_s2f_wall_of_fire` | `route=IRON`。元の Iron's の spell と同じ流れ |

**soul とクールダウン:**

| # | JSON | 手順 | 期待する結果 |
|---|---|---|---|
| T1 | `verify_s2f_chain_lightning_soul` | **ターゲットがいない状態**で使う | 発動せず、soul も減らない |
| T2 | 同上 | 対象を見て使う | 杖のツールチップに出る消費 soul だけ減る（`soul_cost` は基準値で、ローブの割引などの Goety の補正がかかる）。ログに `souls=<払う前>` と `souls=<払った後>` が出る |
| T3 | `mana_cost` が 1 以上の Focus | mana が足りない状態で使う | 「manaが足りません」と出て、soul は減らない |
| C3 | `verify_s2f_fire_breath_soul` | 1 回使う | soul は開始時に 1 回だけ、T2 と同じ額が減る。Goety のクールダウンが付く（終わるまで、止めるためにも同じ Focus は使えない） |
| C4 | リキャスト型の Focus、または `cast_mode: iron` | 詠唱中にもう一度使う | 新しい詠唱は始まらず、soul は差し引き 0（ログに払い戻しが出る） |

**元の spell を使えなくする設定**（`disable_source_spell`）。`verify_s2f_fireball_disable_source` を使います:

| # | 手順 | 期待する結果 |
|---|---|---|
| R1 | `/createScroll irons_spellbooks:fireball 1` を使う | 「このspellは変換されたため使えません」と出て、詠唱できない |
| R2 | 変換後の Focus を使う | 使える（コマンド詠唱として呼ぶため） |
| R3 | `/cast @s irons_spellbooks:fireball 1` | 使える（コマンド詠唱は止めない） |

### C. 起動時の検証（`negative/`）
`negative/spell_to_focus/*.json` と `negative/focus_to_spell/*.json` を、対応する config のフォルダにコピーして起動します。

| # | ファイル | 期待する結果 |
|---|---|---|
| N1 | `bad_id_format.json`（`irons_spell` に大文字） | 起動でき、ログに「使えない文字」でスキップしたと出る |
| N2 | `dup_a.json` + `dup_b.json`（同じ `id`） | 起動でき、2 つ目が「idは重複できません」のエラーでスキップされる |
| N3 | `focus_to_spell/bad_school.json`（`irons_school` に空白・大文字） | 起動でき、スキップされる |
| N4 | `focus_to_spell/dup_a.json` + `dup_b.json` | N2 と同じ |
| N5 | 上記すべてを置いた状態 | 起動でき、アイコン用パックの生成も失敗しない |

終わったら、`negative/` のファイルは消してください。

予想と違う結果が出たら、`[verify_...]` のログの行を添えて、Issue で教えてください: https://github.com/15aigoa/Spell-Focus-Bridge/issues
