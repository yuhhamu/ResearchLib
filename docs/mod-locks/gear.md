# Apotheosis / Tinkers' Construct / Botania / Create / Create Enchantment Industry

install と書いたものは、要素ロックの `items` に仮想 ID を書く(`lockKinds` を省略すると install も含まれる)。

## Apotheosis

| 対象 | ID | ロック |
| --- | --- | --- |
| ジェムのソケット装着(種類ごと) | `apotheosis:gem/<ジェムのパス>`(例 `apotheosis:gem/core/brawlers`) | install |
| 接辞付き装備(レア度ごと) | `apotheosis:rarity/<レア度>`(`common` `uncommon` `rare` `epic` `mythic` `ancient`) | use / equip / tool / pickup |

- ジェムの ID はアイテムの NBT `gem`。ロックはそのジェムの全レア度に効く。
- 接辞付き装備のロックは、手持ちの使用・道具としての使用・攻撃、防具、Curios / Accessories の装備に効く。接辞の無い装備(ソケットだけの装備、ジェム)は対象外。

```json
{ "type": "research_lib:element", "items": ["apotheosis:gem/core/brawlers", "apotheosis:rarity/mythic"] }
```

## Tinkers' Construct

`<名前空間>:material/<素材のパス>`(例 `tconstruct:material/iron`)の install。派生(`#oak` など)は同じ ID になる。

- 止めるもの: Part Builder の部品、Tinker Station / Anvil の組み立てと部品交換、鋳造台・鋳造鉢の素材入り部品と道具。
- すでにその素材を持つ道具の修理・モディファイア追加はできる。
- 判定は、台は操作しているプレイヤー、鋳造は設置者。

## Botania

Terra Shatterer のランク上限: `botania:terra_pick/1`(C)〜 `/5`(SS)の install。
ロックされた最初のランクの1つ下の範囲で掘る。蓄えたマナと表示上のランクは変わらない。

## Create(行動ロック)

| ID | 内容 | 判定 |
| --- | --- | --- |
| `create:train_assembly` | 駅での列車の組み立て | 操作したプレイヤー(不在なら駅の設置者) |
| `create:train_driving` | 列車の手動運転 | 運転者 |

## Create Enchantment Industry

専用の ID は無い。組み込みの行動ロックが設置者の研究で効く。

| 機械 | 行動ロック |
| --- | --- |
| Blaze Enchanter(通常・クラシック) | `research_lib:weapon_enchanting` / `tool_enchanting` / `armor_enchanting` |
| Blaze Forger の適用、本と装備の合成 | 同上 |
| Blaze Forger の装備同士の合成 | `research_lib:anvil_advanced_repair` |
| Blaze Forger の抽出 | `research_lib:curse_removal`(砥石と同じ扱い) |

ビルドには `libs/` に `Apotheosis-1.20.1-7.4.8.jar`、`create-enchantment-industry-2.5.4b.jar`、`CreateDragonsPlus-1.11.9.jar` が必要。
