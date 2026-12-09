// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

import net.minecraftforge.common.ForgeConfigSpec;

/** config/spellfocusbridge/spellfocusbridge-common.toml */
public final class Config {
    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue DEBUG_LOGGING;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        DEBUG_LOGGING = builder
                .comment("If true, conversions whose JSON has \"debug\": true write detailed logs (soul/mana, casting steps) to the game log.",
                        "If false (default), no debug logs are written, even if a JSON has \"debug\": true.",
                        "trueにすると、JSONに \"debug\": true がある変換の詳細ログ(soul/mana・詠唱の流れ)を出力します。",
                        "false(既定)では、JSONに \"debug\": true があってもデバッグログは出力しません。")
                .define("debug_logging", false);
        SPEC = builder.build();
    }

    private Config() {}

    /** 設定が読み込まれる前に呼ばれても安全なように、失敗したらfalseにする。 */
    public static boolean debugLogging() {
        try {
            return DEBUG_LOGGING.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
