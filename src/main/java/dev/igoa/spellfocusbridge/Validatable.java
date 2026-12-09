// SPDX-License-Identifier: MPL-2.0
package dev.igoa.spellfocusbridge;

/** JSON定義の共通インターフェース。問題があればメッセージを返し、OKならnullを返す。 */
public interface Validatable {
    String validate();

    /** 登録に使うID(重複の検出用)。 */
    String defId();
}
