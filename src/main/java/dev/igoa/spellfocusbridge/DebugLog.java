// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

/** デバッグログの出力。configの debug_logging が true で、かつ変換JSONの debug が true のときだけ出す。 */
public final class DebugLog {
    private DebugLog() {}

    public static void log(boolean enabledInJson, String id, String message, Object... args) {
        if (enabledInJson && Config.debugLogging()) {
            SpellFocusBridge.LOGGER.info("[" + id + "] " + message, args);
        }
    }
}
