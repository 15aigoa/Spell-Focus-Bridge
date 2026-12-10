# config_example

## English

Example conversion files for Spell Focus Bridge.

- `spell_to_focus/*.json`: Iron's spell → Goety Focus examples
- `focus_to_spell/*.json`: Goety Focus → Iron's spell examples
- `verification/`: a larger set of files for testing every feature, with a step-by-step guide. See [verification/README.md](verification/README.md)

### How to use
1. Copy the JSON files you want into `config/spellfocusbridge/spell_to_focus/` or `config/spellfocusbridge/focus_to_spell/` (the same folder names as here).
2. Restart the game. Each file registers one Focus or spell.
3. The `id` of every file must be unique within its folder. If two files use the same `id`, the later file (by file name) is skipped and an error is written to the log.

**Do not copy the whole `verification/` folder into a normal game.** It registers many test items and spells. Use it only for testing.

The JSON reference is in [DEVELOPMENT.md](../DEVELOPMENT.md).

## 日本語

Spell Focus Bridge の変換ファイルの例です。

- `spell_to_focus/*.json`: Iron's spell → Goety Focus の例
- `focus_to_spell/*.json`: Goety Focus → Iron's spell の例
- `verification/`: すべての機能を確かめるためのファイルと手順書です。[verification/README.md](verification/README.md) を見てください

### 使い方
1. 使いたい JSON を、`config/spellfocusbridge/spell_to_focus/` または `config/spellfocusbridge/focus_to_spell/` にコピーします（フォルダ名はここと同じです）。
2. ゲームを再起動します。1 ファイルにつき、Focus または spell が 1 つ登録されます。
3. 各ファイルの `id` は、同じフォルダの中で重複できません。同じ `id` のファイルが 2 つあると、ファイル名順で後のものがスキップされ、ログにエラーが出ます。

**`verification/` フォルダを、普段のゲームにそのままコピーしないでください。** テスト用のアイテムと spell がたくさん登録されます。テストのときだけ使ってください。

JSON の項目の説明は [DEVELOPMENT.md](../DEVELOPMENT.md)（英語）にあります。
