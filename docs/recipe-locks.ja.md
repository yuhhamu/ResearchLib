# レシピのロック

[English](recipe-locks.md) | [README](../README.md)

ロックされたレシピは、研究が終わるまで作れません。

## だれの研究で判定するか

- **手で作るとき**(作業台などの GUI、右クリック、手に持ったアイテム): 作っているプレイヤー。
- **機械**: その機械を置いたプレイヤー([WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere) が記録)。
- **動く機械・お手伝い**(Create の動く仕掛け、Mekanism のロビット): Mod が持ち主を記録していればその持ち主。
- **設置者・持ち主が分からないとき**: 進捗がサーバー全体(既定)ならサーバーの研究。個人別・チーム別ならロックされたままです。置き直してください。

## 対応している Mod

| Mod | ロックが効く場所 |
|---|---|
| Minecraft | 作業台とインベントリのクラフト欄、かまど、溶鉱炉、燻製器、焚き火(既定はオフ)、鍛冶台、石切台、醸造台 |
| [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2) | 自動クラフト(計画内のすべてのレシピ)、クラフティングターミナル、インスクライバー、チャージャー、エントロピーマニピュレーター、ワールド内変換 |
| [Create](https://www.curseforge.com/minecraft/mc-mods/create) | 石臼、破砕ホイール、メカニカルプレス、メカニカルミキサーと鉢、メカニカルソー、ケース入りファン(洗浄・憑霊・燻製・製錬)、デプロイヤー、アイテム注液口、アイテム排液口、メカニカルクラフター、組立ライン、紙やすり、手でのアイテム適用、動く仕掛け |
| [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) | 鍋、まな板、フライパン(設置・手持ち)、コンロ |
| [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism) | すべてのレシピ機械と工場、定式組立機、QIO のクラフト、ロビット |

研究が終わると中身を触らなくても動き出し、研究を取り消すと次のレシピから止まります。

## ほかの Mod

標準の方法でレシピを探す機械にも効きます。そのうち前回のレシピを覚えている機械は、研究後に中身を入れ替えるまで動かないことがあります。

## サーバー設定

`serverconfig/research_lib-server.toml` の `[crafting_lock]`:

| 項目 | 既定 | |
|---|---|---|
| `enable_vanilla_crafting_table_lock` | `true` | 作業台とインベントリのクラフト欄 |
| `enable_vanilla_furnace_family_lock` | `true` | かまど・溶鉱炉・燻製器 |
| `enable_vanilla_campfire_lock` | `false` | 焚き火 |
| `enable_vanilla_stonecutter_lock` | `true` | 石切台 |
| `enable_vanilla_smithing_table_lock` | `true` | 鍛冶台 |
| `enable_ae2_crafting_terminal_lock` | `true` | AE2 |
| `enable_brewing_lock` | `true` | 醸造台 |
| `enable_generic_machine_lock` | `true` | Create・Farmer's Delight・Mekanism とほかの Mod |
| `generic_lock_excluded_mods` | `[]` | 外す Mod の ID(例: `["create"]`) |

ブロックタグ `research_lib:generic_lock_exempt` に入れたブロックも対象外になります。
