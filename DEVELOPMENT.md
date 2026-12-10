# Spell Focus Bridge — Developer Documentation

This mod was created with the assistance of Claude (Anthropic).

## 0. Version and license
- Version: 1.0.0 (`mod_version` in `gradle.properties`)
- License: Mozilla Public License 2.0 (MPL-2.0). The full text is in `LICENSE` at the repository root.
- Every Java source file starts with `// SPDX-License-Identifier: MPL-2.0`.
- Iron's Spellbooks and Goety are governed by their own licenses. Their jars are not included, so they are not redistributed here.

## 1. Build
- JDK 17 is required (Gradle 8.1.1 does not run on JDK 21).
- Place the jars in `libs/` using these names (rename the supplied jars when copying):
  - `goety-2.5.61.1.jar`
  - `irons_spellbooks-1.20.1-3.16.4.jar`
- Iron's also references classes from curios, geckolib, playeranimator, and irons_lib. Add these to the classpath as needed.
- Run `./gradlew build` (on Windows, `gradlew.bat build`). The first build takes a while because ForgeGradle sets itself up.
- In IntelliJ, set the Gradle JVM to 17.

## 2. File layout
```
src/main/java/dev/igoa/spellfocusbridge/
  SpellFocusBridge.java      Main class. Reads JSON at startup and registers Items/Spells
  ConversionDef.java         JSON definition for spell → focus
  FocusToSpellDef.java       JSON definition for focus → spell
  ConversionLoader.java      JSON loading and folder-name migration
  ConversionWriter.java      Writes JSON from the GUI
  BridgeFocus.java           Generated Focus (extends Goety's MagicFocus)
  IronsBridgeSpell.java      spell → focus implementation (calls Iron's from Goety's side)
  FocusBridgeSpell.java      focus → spell implementation (calls Goety from Iron's side)
  IconPackGenerator.java     Writes source icons into a generated resource pack
  SourceRules.java           Handles the "remove source" options
  ConverterToolItem.java     Converter tool (right-click opens the GUI)
  Config.java                Mod config (`debug_logging`)
  DebugLog.java              Debug log helper
  Validatable.java           Common interface of the JSON definitions
  client/                    GUI (ConverterScreen), source lists (SourceLists), command
config_example/              Example JSON files
  verification/              Verification JSON files and procedures (see config_example/verification/README.md)
```

## 3. Configuration paths
- `config/spellfocusbridge/spell_to_focus/*.json`: Iron's spell → Goety Focus
- `config/spellfocusbridge/focus_to_spell/*.json`: Goety Focus → Iron's spell
- `config/spellfocusbridge/generated_pack/`: icon resource pack generated at startup (enabled automatically)
- If a legacy `conversions` folder exists and `spell_to_focus` does not, it is renamed automatically at startup.
- Validation: IDs (`id`, `irons_spell`, `goety_focus`, `irons_school`, `staff_item`) must be valid resource locations (lowercase letters, digits, `_ . - /`). Invalid files, and any file whose `id` is already used by another file in the same folder, are skipped with an error in the log (they no longer crash startup). Unknown JSON keys are ignored silently.

## 4. JSON: spell_to_focus (Iron's spell → Goety Focus)

| Key | Type | Default | Description |
|---|---|---|---|
| id | string | required | ID of the generated Focus (`spellfocusbridge:<id>`). Lowercase letters, digits, `_` |
| display_name | string | optional | Display name |
| irons_spell | string | required | Source spell (e.g. `irons_spellbooks:fireball`) |
| spell_level | int | 1 | Spell level to cast |
| goety_school | string | none | Goety attribute (SpellType name, e.g. `nether`, `frost`, `void`) |
| soul_cost | int | 10 | Base Goety soul cost. Goety's own modifiers (robe discounts, environment, SoulCostUp) apply, so the amount actually paid can differ from this value. The wand's tooltip shows the real cost |
| mana_cost | int | 0 | Optional. Also consumes Iron's mana together with soul |
| cast_duration | int | 0 | Cast time (ticks) |
| cooldown | int | 20 | Cooldown (ticks) |
| cast_mode | string | auto | Cast method (see below) |
| disable_source_spell | bool | false | Makes the source Iron's spell unusable from books, scrolls, etc. |
| debug | bool | false | Logs the state before and after each call |

**cast_mode**
- `auto`: continuous and recast spells use Iron's own casting (`attemptInitiateCast`); others are called directly.
- `direct`: always called directly (pre-checks such as target search still run).
- `iron`: always uses Iron's own casting (Iron's cast time is added).

**Call flow**
- Direct: pre-check (`checkPreCastConditions`, target search) → mana → `onCast`.
- Continuous: on the wand's first tick the bridge calls `attemptInitiateCast`. Iron's calls `stopUsingItem()` inside it, so the wand use ends immediately: there is no hold/release, the cast runs until Iron's maximum duration, and using the Focus again cancels it (Iron's toggle). Mana (optional) is paid once at the start. Soul is also paid once at the start, in the same amount the wand would charge (`IWand.SoulUse`, including Goety's modifiers). Goety's `cooldown` is applied at the start. While the cooldown is active the wand refuses to use the Focus, including to stop the cast.
- Recast: handled by Iron's recast mechanism (a second use dismisses summons, for example).
- Pre-check: Goety's wand calls `conditionsMet` before paying soul (at the start of use and on every tick of use). The bridge checks that the spell exists, mana, Iron's `canBeCastedBy` and `checkPreCastConditions` (target search) there, so soul is not consumed when the cast cannot happen. It has no side effects (it never cancels a running cast). If a cast still cannot start after the wand has paid (for example a recast toggle), the bridge refunds the soul.

## 5. JSON: focus_to_spell (Goety Focus → Iron's spell)

| Key | Type | Default | Description |
|---|---|---|---|
| id | string | required | ID of the generated spell (`spellfocusbridge:<id>`) |
| display_name | string | optional | Display name |
| goety_focus | string | required | Source Focus (e.g. `goety:vexing_focus`) |
| irons_school | string | irons_spellbooks:evocation | Iron's school (e.g. `irons_spellbooks:fire`) |
| min_rarity | string | COMMON | COMMON / UNCOMMON / RARE / EPIC / LEGENDARY |
| max_level | int | 1 | Maximum level |
| mana_cost | int | 30 | Iron's mana cost |
| mana_cost_per_level | int | 0 | Extra mana per level |
| cooldown_seconds | double | 5.0 | Cooldown (seconds) |
| soul_cost | int | 0 | Optional soul cost. 0 means no soul. -1 uses the source Focus's value |
| cast_time | int | -1 | Cast time (ticks). -1 uses the source Focus's value. 0 means instant |
| max_duration | int | 100 | Maximum duration for continuous/charging spells (ticks) |
| pulse_interval | int | -1 | Interval for continuous/charging effects (ticks). -1 uses the source value, 0 means every tick |
| staff_item | string | auto | Wand passed to Goety. `auto` picks a wand matching the school; set an item ID to fix it |
| shift_behavior | bool | true | When sneak-casting, gives Goety's wand-shift behavior (dismiss/recall summons, bypass summon limit) |
| remove_source_recipes | bool | false | Removes recipes that produce the source Focus |
| hide_source_item | bool | false | Hides the source Focus from the creative tab (item still exists) |
| debug | bool | false | Logs behavior |

**How shift_behavior works**
Goety's spells enter shift behavior only when the player is sneaking and holds a wand (IWand) in main or off hand. Iron's casting does not hold a wand, so during a sneak cast the bridge temporarily places a wand in the off hand, calls the Goety spell, and always restores the original off-hand item afterwards.

The sneak state is recorded when the cast starts (`checkPreCastConditions`) and reused when the effect fires. If the player releases sneak during a spell with a cast time, the bridge still treats the cast as a shift cast: Goety reads the live sneak state, so the sneak flag is also set temporarily for the duration of the call and restored afterwards.

**Soul handling (ever-charge types)**
Goety's ever-charge spells cost soul per second regardless of pulse interval. The bridge accumulates the interval and pays every 20 ticks.

**Iron's per-spell config.** Iron's reads per-spell overrides from `config/irons_spellbooks_spell_config/<namespace>/<spell>.json` (and from datapacks). If you create such a file for a generated spell (`spellfocusbridge/<id>.json`), its values (school, rarity, max level, cooldown, enabled) override the ones from this mod's JSON. Without such a file, the defaults come from this mod's JSON.

## 6. "Remove source" mechanics (SourceRules)
- `disable_source_spell`: cancels `SpellPreCastEvent`. Command casts (`CastSource.COMMAND`) and this mod's Focuses are excluded.
- `remove_source_recipes`: adds an `AddReloadListenerEvent` listener that runs after vanilla recipe loading and removes recipes whose output is the target Focus via `RecipeManager.replaceRecipes`.
- `hide_source_item`: removes the target Focus from the creative tab entries in `BuildCreativeModeTabContentsEvent`. This depends on Forge internals, so a warning is logged on failure.

Item and spell registrations are never removed, so existing worlds stay intact.

## 7. GUI
- Open with the converter tool (`spellfocusbridge:converter_tool`, right-click) or `/spellfocusbridge` (client command).
- The left list shows registered Iron's spells (`SpellRegistry.getEnabledSpells()`) or Goety Focuses (items implementing `IFocus`). It is searchable.
- The right side is split into pages: basic, advanced, and (Focus → spell only) further settings. Schools, rarity, and cast mode are chosen from picker lists.
- Output goes to the client's `config/spellfocusbridge/`. On dedicated servers, copy the JSON to the same location on the server (no sync mechanism yet). **The files must be identical on the server and on every client**: items and spells are registered from them, so a mismatch makes the registries differ and prevents joining.

## 8. Verification
- `config_example/verification/` contains verification JSON files (`focus_to_spell/`, `spell_to_focus/`, and `negative/` for startup-validation tests). Debug logging needs both switches: `"debug": true` in the conversion JSON, **and** `debug_logging = true` in `config/spellfocusbridge/spellfocusbridge-common.toml` (default `false`, so nothing is logged unless you enable it). Logs appear in `logs/latest.log` tagged `[<id>]`.
- Procedures and expected results are in `config_example/verification/README.md`. Expectations are derived from reading the code, not from runtime observation; keep them separate from confirmed results.

## 9. Known limitations
- Goety continuous/charging spells that do not fit Iron's casting flow may behave differently.
- Holding a source Focus-equivalent wand is not blocked on the Focus → spell side.
- No dedicated-server JSON sync yet.
- Spell → Focus continuous spells cannot be held and released (Iron's ends the wand use at the start); they run for Iron's duration and are stopped by using the Focus again, which is blocked while Goety's cooldown is active.
- Mana is spent without syncing Iron's mana bar, so the bar may lag until Iron's next sync.
- `hide_source_item` may not affect JEI/EMI lists depending on the environment.
- The converter GUI items may overlap at some GUI scales.
- Some features (off-hand swap during shift casting, source Focus removal) are not yet fully verified in-game.

## 10. Design decisions
- Conversion wraps the other mod's mechanism rather than copying contents. Spell → Focus implements Goety's `ISpell` and calls Iron's spell. Focus → Spell extends Iron's `AbstractSpell` and calls Goety's `ISpell`.
- Registration happens at startup, before registries close, so saving a conversion in-game takes effect after a restart.
- No KubeJS dependency.
