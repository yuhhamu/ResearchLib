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
| [Apotheosis](https://www.curseforge.com/minecraft/mc-mods/apotheosis) | 注入、サルベージング台、リフォージ台、スポナーの改造、宝石の加工 |
| [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2) | 自動クラフト(計画内のすべてのレシピ)、クラフティングターミナル、インスクライバー、チャージャー、エントロピーマニピュレーター、ワールド内変換 |
| [Ars Nouveau](https://www.curseforge.com/minecraft/mc-mods/ars-nouveau) | 注入チャンバー、エンチャント装置、スクライブテーブル(グリフ) |
| [Botania](https://www.curseforge.com/minecraft/mc-mods/botania) | マナプール、花びらの調合所、ルーンの祭壇、ボタニア醸造台、ピュアデイジー、エルヴンゲート、大地性集結プレート |
| [Cooking for Blockheads](https://www.curseforge.com/minecraft/mc-mods/cooking-for-blockheads) | 調理台(レシピ本からの作成) |
| [Create](https://www.curseforge.com/minecraft/mc-mods/create) | 石臼、破砕ホイール、メカニカルプレス、メカニカルミキサーと鉢、メカニカルソー、ケース入りファン(洗浄・憑霊・燻製・製錬)、デプロイヤー、アイテム注液口、アイテム排液口、メカニカルクラフター、組立ライン、紙やすり、手でのアイテム適用、動く仕掛け |
| [Ender IO](https://www.curseforge.com/minecraft/mc-mods/ender-io) | レシピを使う機械(合金炉のかまどモードを含む) |
| [Extended Crafting](https://www.curseforge.com/minecraft/mc-mods/extended-crafting) | 作業台と自動作業台、エンダークラフター、フラックスクラフター、クラフトコア、量子圧縮機 |
| [ExtendedAE](https://www.curseforge.com/minecraft/mc-mods/ex-pattern-provider) | 拡張型の分子組立機・インスクライバー・チャージャー・回路切断機・クラフト端末 |
| [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) | 鍋、まな板、フライパン(設置・手持ち)、コンロ |
| [FastWorkbench](https://www.curseforge.com/minecraft/mc-mods/fastworkbench) | 作業台とインベントリのクラフト欄 |
| [Flux Networks](https://www.curseforge.com/minecraft/mc-mods/flux-networks) | 黒曜石の下の redstone を Flux Dust にする操作 |
| [Functional Storage](https://www.curseforge.com/minecraft/mc-mods/functional-storage) | 圧縮ドロワー |
| [Immersive Engineering](https://www.curseforge.com/minecraft/mc-mods/immersive-engineering) | コークス炉、原始高炉・改良型高炉、合金窯、工業用粉砕機、金属プレス機、アーク炉、工業用撹拌機、工業用圧搾機、工業用発酵槽、工業用精製機、瓶詰機、工業用製材機、園芸クローシュ |
| [Industrial Foregoing](https://www.curseforge.com/minecraft/mc-mods/industrial-foregoing) | 溶解室、流体抽出機、資源豊富なかまど |
| [Integrated Dynamics](https://www.curseforge.com/minecraft/mc-mods/integrated-dynamics) | 圧搾機と乾燥槽(機械版を含む) |
| [Iron Furnaces](https://www.curseforge.com/minecraft/mc-mods/iron-furnaces) | すべてのかまど |
| [Iron's Spells 'n Spellbooks](https://www.curseforge.com/minecraft/mc-mods/irons-spells-n-spellbooks) | 巻物の鍛造台、錬金術師の大釜、秘術の金床 |
| [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism) | すべてのレシピ機械と工場、定式組立機、QIO のクラフト、ロビット |
| [Mystical Agriculture](https://www.curseforge.com/minecraft/mc-mods/mystical-agriculture) | 種子再処理機、注入の祭壇、覚醒の祭壇、魂抽出機、ソウリウムのスポナー |
| [Occultism](https://www.curseforge.com/minecraft/mc-mods/occultism) | 儀式、霊炎、精霊との取引、悪魔の伴侶、次元の鉱山坑 |
| [PneumaticCraft: Repressurized](https://www.curseforge.com/minecraft/mc-mods/pneumaticcraft-repressurized) | 加圧室、熱空気処理プラント、精製機、液体ミキサー、組立システム、ヒートフレーム、ドローン、爆発クラフト |
| [Polymorph](https://www.curseforge.com/minecraft/mc-mods/polymorph) | レシピの選択(ロック中のレシピは選べない) |
| [Powah](https://www.curseforge.com/minecraft/mc-mods/powah-rearchitected) | エナジャイジングオーブ |
| [Rechiseled](https://www.curseforge.com/minecraft/mc-mods/rechiseled) | ロック中のレシピの完成品へののみ加工(Rechiseled: Create の機械のみも) |
| [Refined Storage](https://www.curseforge.com/minecraft/mc-mods/refined-storage) | 製作グリッド、自動クラフト(ロック中の工程は研究が終わるまで待つ) |
| [Sophisticated Backpacks](https://www.curseforge.com/minecraft/mc-mods/sophisticated-backpacks) | クラフト・圧縮・かまど系のアップグレード |
| [Sophisticated Storage](https://www.curseforge.com/minecraft/mc-mods/sophisticated-storage) | 圧縮・結合分解・かまど系のアップグレード |
| [Storage Drawers](https://www.curseforge.com/minecraft/mc-mods/storage-drawers) | 圧縮ドロワー |
| [Thermal Series](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion) | すべてのレシピ機械(レッドストーンかまど、粉砕機、製材機、誘導加熱炉、植物日照機、遠心分離器、マルチサーボプレス機、溶岩るつぼ、急速冷凍機、分画蒸留機、熱分解機、流体密封機、錬金術的醸造機、結晶化機、連続作製機) |
| [Tinkers' Construct](https://www.curseforge.com/minecraft/mc-mods/tinkers-construct) | 溶融器と製錬炉・鋳造炉の溶融、鋳造台・鋳造鉢、合金炉と製錬炉・鋳造炉の合金、部品作成台、ティンカー台、モディファイア作業台 |
| [Tom's Simple Storage](https://www.curseforge.com/minecraft/mc-mods/toms-storage) | クラフト端末 |

研究が終わると中身を触らなくても動き出し、研究を取り消すと次のレシピから止まります(作業中の加工を中断する機械もあります)。

どのクラフト欄でも(ほかの Mod のものを含む)、ロック中の完成品は表示されていても取り出せません。

爆発クラフトは、爆発物に火をつけたプレイヤーの研究で判定します。クリーパーなどそれ以外の爆発は、持ち主が分からないものとして扱います。

Botania の花びらの調合所では、ロック中に種を入れても受け付けません。研究が終わると、その種で作られます。

## ID の無いレシピ

ゲーム上はレシピではないものは、`locks.recipes` に次の ID を書いてロックします。

| ID | ロックするもの |
|---|---|
| `apotheosis:gem_cutting` | Apotheosis の宝石の加工 |
| `<名前空間>:scroll_forge/<呪文>` | 巻物の鍛造台の、その呪文の巻物(例: `irons_spellbooks:scroll_forge/fireball`) |
| `<名前空間>:alchemist_cauldron/<完成品>` | 錬金術師の大釜の、その完成品 |
| `irons_spellbooks:arcane_anvil` | 秘術の金床 |
| `fluxnetworks:flux_dust` | Flux Dust の作成 |

これらの ID は、研究画面でアイコンが表示されません。

## 持ち運び・採掘・チーム

- **Carry On**: `place` ロック中のブロックは持ち上げられません。持ち上げても「掘った」ことにはなりません。
- **FTB Ultimine**: 右クリックの一括操作もロックに従います。
- **Accessories**: `equip` ロックがアクセサリー枠にも効きます。
- **Open Parties and Claims**: FTB Teams のチームが無いとき、パーティーで研究を共有します。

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
| `enable_generic_machine_lock` | `true` | 上の表の Mod(Minecraft・AE2 を除く)とほかの Mod |
| `generic_lock_excluded_mods` | `[]` | 外す Mod の ID(例: `["create"]`) |

ブロックタグ `research_lib:generic_lock_exempt` に入れたブロックも対象外になります。
