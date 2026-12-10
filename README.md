# Spell Focus Bridge

> **This mod was created with the assistance of [Claude](https://claude.ai) (Anthropic).**
> このModはAnthropic社のAIモデル「[Claude](https://claude.ai)」の支援を受けて作成されました。

---

## English

Spell Focus Bridge is a Forge 1.20.1 mod that converts spells from Iron's Spellbooks into Goety Focuses, and Goety Focuses into Iron's spells. It is a developer-oriented mod: you define conversions in JSON, and an in-game tool helps you create those JSON files.

### Supported versions
- Minecraft 1.20.1 / Forge 47.x
- Iron's Spellbooks 3.16.4 (1.20.1)
- Goety 2.5.61.1

### Features
- **Iron's spell → Goety Focus**: Makes an Iron's spell usable through a Goety wand. Normal spells, target-based spells, continuous spells (such as breath spells), and summon/recast spells are supported.
- **Goety Focus → Iron's spell**: Makes a Goety Focus into an Iron's spell. Normal Focuses, projectile Focuses, continuous/charging Focuses, and summon Focuses are supported. Sneak-casting triggers Goety's shift behavior (dismissing or recalling summons).
- **In-game converter tool**: Right-click the converter tool, or type `/spellfocusbridge` in chat, to open the conversion editor.
- **Optional source removal**: You can make the source spell unusable, remove the source Focus's recipes, or hide the source Focus from the creative tab.

### Installation
1. Install Iron's Spellbooks, Goety, and their dependencies.
2. Put the Spell Focus Bridge jar into `mods`.
3. Launch the game once. `config/spellfocusbridge/` will be created.
4. Create conversions with the in-game tool, or copy the JSON files from `config_example/`.
5. **Restart the game** after adding or changing a conversion.

### Notes
- **Items and spells are not deleted.** The removal options only make them unusable, remove recipes, or hide them. Existing items in worlds remain.
- **Source Focuses obtained from loot chests, villager trades, or drops cannot be blocked.**
- **Iron's mana display may not update immediately** after a conversion uses mana.
- **Continuous spells**: Goety Focus → Iron's spell consumes Iron's mana every 0.5 seconds (Iron's rule). Iron's spell → Goety Focus uses Iron's own casting: it runs for Iron's duration, mana (optional) and soul are paid once at the start, and using the Focus again stops it.
- **Some features are still under testing.** Please report problems on the [issue tracker](https://github.com/15aigoa/Spell-Focus-Bridge/issues).
- **On a dedicated server, the JSON files must be identical on the server and on every client.** Items and spells are registered from them, so a mismatch prevents joining.
- Invalid or duplicated JSON entries are skipped with an error in the log; they do not crash the game.
- Other versions of Iron's Spellbooks or Goety may behave differently.

### Development
See [DEVELOPMENT.md](DEVELOPMENT.md) for the JSON reference, code structure, and build instructions.

### License
Spell Focus Bridge is licensed under the Mozilla Public License 2.0 (MPL-2.0). See `LICENSE`.

---

## 日本語

Spell Focus Bridge は、Iron's Spellbooks の spell を Goety の Focus に、Goety の Focus を Iron's の spell に変換する Forge 1.20.1 用の mod です。開発者向けの mod で、変換の内容は JSON で決め、ゲーム内の変換ツールで JSON を作れます。

### 対応バージョン
- Minecraft 1.20.1 / Forge 47.x
- Iron's Spellbooks 3.16.4（1.20.1）
- Goety 2.5.61.1

### できること
- **Iron's spell → Goety Focus**: Iron's の spell を、Goety の杖で使える Focus にします。通常の spell、ターゲットを取る spell、連続して出る spell（ブレスなど）、召喚・リキャスト型の spell に対応しています。
- **Goety Focus → Iron's spell**: Goety の Focus を、Iron's の spell にします。通常の Focus、飛ばす Focus、連続・チャージ型、召喚型に対応しています。スニーク中の詠唱では、Goety の「召喚体の解除・呼び戻し」の動作になります。
- **変換ツール**: 変換ツールを右クリック、またはチャットで `/spellfocusbridge` と入力すると、変換を作る画面が開きます。
- **元を消す（任意）**: 変換元の spell を使えなくしたり、元の Focus のレシピを消したり、クリエイティブタブから隠したりできます。

### 導入方法
1. Iron's Spellbooks、Goety、その依存 mod を入れます。
2. Spell Focus Bridge の jar を `mods` に入れます。
3. 起動すると `config/spellfocusbridge/` ができます。
4. 変換ツールで作るか、`config_example/` の JSON をコピーして変換を追加します。
5. 変換を追加・変更したら、**ゲームの再起動**が必要です。

### 注意点
- **アイテムや spell は消えません。** 「消す」設定は、使えなくする・レシピを消す・隠すのいずれかです。既存のワールドのアイテムは残ります。
- **宝箱・取引・ドロップで手に入る元の Focus は止められません。**
- **Iron's 側の mana 表示は、すぐには更新されない場合があります。**
- **連続型**: Goety Focus → Iron's spell では、Iron's の仕様で 0.5 秒ごとに Iron's の mana を消費します。Iron's spell → Goety Focus は Iron's 本来の詠唱を使い、Iron's 側の時間まで続きます。mana（任意）と soul は開始時に 1 回だけ払い、もう一度使うと止まります。
- **まだ検証中の機能があります。** 不具合があれば [Issue](https://github.com/15aigoa/Spell-Focus-Bridge/issues) で教えてください。
- **専用サーバーでは、サーバーとすべてのクライアントで JSON を同一にしてください。** アイテムと spell は JSON から登録されるため、内容が違うと接続できません。
- 不正な JSON や重複した ID は、ログにエラーを出してスキップされます（クラッシュはしません）。
- Iron's Spellbooks や Goety の別バージョンでは、動作が変わる可能性があります。

### 開発者向け情報
JSON の書き方、コードの構成、ビルド方法は [DEVELOPMENT.md](DEVELOPMENT.md)（英語）を見てください。

### ライセンス
Spell Focus Bridge は Mozilla Public License 2.0（MPL-2.0）で公開します。`LICENSE` を見てください。
