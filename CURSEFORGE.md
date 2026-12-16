# ResearchLib

> This mod was developed with the help of Anthropic's AI assistant "Claude".

**Requires [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere).**

**This is a Beta.** Back up your world before using it. The data formats (datapacks, KubeJS scripts, saved progress) will stay compatible in future versions. Exception: 0.2.0 removed the old currency cost, and `getNodeProgress` / `getCurrentResearchProgress` lost their currency argument.

## What does this mod do?

Factorio-style research for Minecraft: put science packs into a lab, finish research, unlock recipes, items and actions.

A **library**: no research tree is included. Add trees with datapacks, KubeJS or other mods. Without a tree, nothing is locked.

## Supported mods

- **Minecraft**: crafting table, furnaces, campfire, smithing table, stonecutter, brewing stand
- **[Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2)**: autocrafting, Inscriber, Charger and more
- **[Ars Nouveau](https://www.curseforge.com/minecraft/mc-mods/ars-nouveau)**: Imbuement Chamber, Enchanting Apparatus, Scribe's Table
- **[Botania](https://www.curseforge.com/minecraft/mc-mods/botania)**: Mana Pool, Petal Apothecary, Runic Altar and more
- **[Create](https://www.curseforge.com/minecraft/mc-mods/create)**: all machines, Sequenced Assembly and contraptions
- **[Ender IO](https://www.curseforge.com/minecraft/mc-mods/ender-io)**: recipe machines, Alloy Smelter furnace mode
- **[Extended Crafting](https://www.curseforge.com/minecraft/mc-mods/extended-crafting)**: tables, Auto Crafting Tables, Ender and Flux Crafters, Crafting Core, Quantum Compressor
- **[Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight)**: Cooking Pot, Cutting Board, Skillet, Stove
- **[FastWorkbench](https://www.curseforge.com/minecraft/mc-mods/fastworkbench)**: crafting table and inventory grid
- **[Immersive Engineering](https://www.curseforge.com/minecraft/mc-mods/immersive-engineering)**: all recipe machines
- **[Industrial Foregoing](https://www.curseforge.com/minecraft/mc-mods/industrial-foregoing)**: Dissolution Chamber, Fluid Extractor, Resourceful Furnace
- **[Integrated Dynamics](https://www.curseforge.com/minecraft/mc-mods/integrated-dynamics)**: Squeezer, Drying Basin
- **[Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism)**: all machines and factories, Formulaic Assemblicator, QIO crafting, Robit
- **[Mystical Agriculture](https://www.curseforge.com/minecraft/mc-mods/mystical-agriculture)**: Seed Reprocessor, altars, Soul Extractor, Soulium Spawner
- **[PneumaticCraft: Repressurized](https://www.curseforge.com/minecraft/mc-mods/pneumaticcraft-repressurized)**: all machines, Heat Frame, drones, explosion crafting
- **[Polymorph](https://www.curseforge.com/minecraft/mc-mods/polymorph)**: recipe choice
- **[Powah](https://www.curseforge.com/minecraft/mc-mods/powah-rearchitected)**: Energizing Orb
- **[Refined Storage](https://www.curseforge.com/minecraft/mc-mods/refined-storage)**: Crafting Grid, autocrafting
- **[Sophisticated Backpacks](https://www.curseforge.com/minecraft/mc-mods/sophisticated-backpacks)**: crafting, compacting and smelting upgrades
- **[Thermal Series](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion)**: all recipe machines
- **[Tinkers' Construct](https://www.curseforge.com/minecraft/mc-mods/tinkers-construct)**: melting, casting, alloying, Part Builder, Tinker Station, Modifier Worktable
- **[Tom's Simple Storage](https://www.curseforge.com/minecraft/mc-mods/toms-storage)**: Crafting Terminal
- Many other mods' machines

Details: [Recipe locks](https://github.com/yuhhamu/ResearchLib/blob/main/docs/recipe-locks.md)

## Features

### For players

- **Research Tree screen** (key **J**): search, queue, time left, progress HUD.
- **Research Bench**: research by hand. Press **Space** on time for a speed boost.
- **Research Lab**: FE or redstone fuel. Speed, productivity and efficiency modules.
- **5 science packs**: primitive, processed, metal, dimensional, netherite.
- **JEI**: locked recipes are marked, with a button to the research.

### For pack makers

- **KubeJS or datapacks**, same names. Recipes, items and blocks are picked the KubeJS way.
- **ProbeJS** (6.x / 7.x): autocompletion and descriptions for `ResearchLibEvents.define`. Run `/probejs dump`.
- **Costs**: prerequisites, science packs, or a trigger (craft, pick up, mine, kill, place, smelt, enter a dimension). Levels and infinite research.
- **Locks**: recipes (see *Supported mods*), items (use, pickup, equip including Curios, tools, installing upgrades and augments into machines), blocks, 41 built-in actions.
- **Rewards**: attribute bonuses, script events.
- **In-game editor** for datapack nodes (operators).
- **Tree selection** at world creation, `/research tree` later.
- **Progress**: server-wide (default), per player, or per FTB Teams team.
- **Commands**: `/research grant`, `revoke`, `reset`, `query`, `tree`, `locks` (level 2).
- **Your own packs and machines**: add science packs, labs and benches (also bigger than one block) with KubeJS, give them their own GUI layout, and draw on their GUI from client scripts. `config/research_lib-common.toml` turns off ResearchLib's recipes (`disable_default_recipes`) or its items (`disable_default_items`).

## Documentation

```js
ResearchLibEvents.define(event => {
  event.tree('mypack:my_tree').name('My Tree').icon('minecraft:book')
  event.node('mypack:blast_furnace').tree('mypack:my_tree')
    .name('Blast Furnace').icon('minecraft:blast_furnace')
    .cost('research_lib:primitive_pack', 10, 5) // pack(s), seconds per cycle, cycles
    .lockRecipes('minecraft:blast_furnace')
})
```

Guides on GitHub:

- [Writing a research tree](https://github.com/yuhhamu/ResearchLib/blob/main/docs/trees.md): KubeJS and datapacks, picking recipes, node reference
- [Science packs, labs and benches](https://github.com/yuhhamu/ResearchLib/blob/main/docs/machines.md): adding your own with KubeJS, GUI layout
- [Recipe locks](https://github.com/yuhhamu/ResearchLib/blob/main/docs/recipe-locks.md): supported mods, whose research counts, server config

## Requirements

- Minecraft: 1.20.1
- ModLoader: Forge 47 or later
- Dependencies:
  - [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere) (0.1.0+) — **required**
  - [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) (15.x) — optional
  - [FTB Teams](https://www.curseforge.com/minecraft/mc-mods/ftb-teams-forge) (2001.x) — optional
  - [KubeJS](https://www.curseforge.com/minecraft/mc-mods/kubejs) (2001.x) — optional
  - [ProbeJS](https://www.curseforge.com/minecraft/mc-mods/probejs) (6.x / 7.x) — optional
  - [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2) (15.x) — optional
  - [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) (5.x) — optional
  - [Create](https://www.curseforge.com/minecraft/mc-mods/create) (6.0.x), [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) (1.3.x), [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism) (10.4.x) — optional
  - [Ars Nouveau](https://www.curseforge.com/minecraft/mc-mods/ars-nouveau) (4.12.x), [Botania](https://www.curseforge.com/minecraft/mc-mods/botania) (456), [Extended Crafting](https://www.curseforge.com/minecraft/mc-mods/extended-crafting) (6.0.x), [Immersive Engineering](https://www.curseforge.com/minecraft/mc-mods/immersive-engineering) (10.2.x), [Industrial Foregoing](https://www.curseforge.com/minecraft/mc-mods/industrial-foregoing) (3.5.x), [Mystical Agriculture](https://www.curseforge.com/minecraft/mc-mods/mystical-agriculture) (7.0.x), [Refined Storage](https://www.curseforge.com/minecraft/mc-mods/refined-storage) (1.12.x), [Thermal Expansion](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion) (11.0.x), [Tinkers' Construct](https://www.curseforge.com/minecraft/mc-mods/tinkers-construct) (3.11.x, 3.12.x) — optional
  - [Ender IO](https://www.curseforge.com/minecraft/mc-mods/ender-io) (6.2.x), [FastWorkbench](https://www.curseforge.com/minecraft/mc-mods/fastworkbench) (8.0.x), [Integrated Dynamics](https://www.curseforge.com/minecraft/mc-mods/integrated-dynamics) (1.31.x), [PneumaticCraft: Repressurized](https://www.curseforge.com/minecraft/mc-mods/pneumaticcraft-repressurized) (6.0.x), [Polymorph](https://www.curseforge.com/minecraft/mc-mods/polymorph) (0.49.x), [Powah](https://www.curseforge.com/minecraft/mc-mods/powah-rearchitected) (5.0.x), [Sophisticated Backpacks](https://www.curseforge.com/minecraft/mc-mods/sophisticated-backpacks) (3.26.x), [Tom's Simple Storage](https://www.curseforge.com/minecraft/mc-mods/toms-storage) (1.7.x) — optional

Install on **both server and client**.

## Installation

1. Install Forge.
2. Put ResearchLib and WhoPutItThere into `mods`.
3. Add a research tree.

## Known Limitations

- Machines use their placer's research. With per-player or team progress, machines with no known placer (village furnaces, dispenser-placed) stay locked; place them again.
- Some machines of mods not listed above start only after their inputs change, once the research is done.

## Reporting Issues

Please report bugs on [GitHub Issues](https://github.com/yuhhamu/ResearchLib/issues) or in the comments on this page.

## Credits

- Developed by yuhhamu

## License

This mod is licensed under MIT.

Copyright (c) 2026 yuhhamu

---

# ResearchLib

> 本MODの開発にはAnthropicのAIアシスタント「Claude」を活用しています。

**前提MOD: [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)**

**Beta版です。** 使う前にワールドのバックアップを取ってください。データ形式(データパック・KubeJS スクリプト・保存された進捗)の互換性は今後の版でも維持します。例外: 0.2.0 で旧方式の通貨コストを廃止し、`getNodeProgress` / `getCurrentResearchProgress` の通貨の引数をなくしました。

## これは何をするMODですか?

Factorio のような研究を追加します。サイエンスパックで研究し、レシピ・アイテム・行動を解禁します。

**ライブラリ**です。研究ツリーは同梱していません。データパック・KubeJS・他MODで追加します。ツリーが無ければ何もロックされません。

## 対応している Mod

- **Minecraft**: 作業台、かまど類、焚き火、鍛冶台、石切台、醸造台
- **[Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2)**: 自動クラフト、インスクライバー、チャージャーなど
- **[Ars Nouveau](https://www.curseforge.com/minecraft/mc-mods/ars-nouveau)**: 注入チャンバー、エンチャント装置、スクライブテーブル
- **[Botania](https://www.curseforge.com/minecraft/mc-mods/botania)**: マナプール、花びらの調合所、ルーンの祭壇など
- **[Create](https://www.curseforge.com/minecraft/mc-mods/create)**: すべての機械、組立ライン、動く仕掛け
- **[Ender IO](https://www.curseforge.com/minecraft/mc-mods/ender-io)**: レシピを使う機械、合金炉のかまどモード
- **[Extended Crafting](https://www.curseforge.com/minecraft/mc-mods/extended-crafting)**: 作業台、自動作業台、エンダー・フラックスクラフター、クラフトコア、量子圧縮機
- **[Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight)**: 鍋、まな板、フライパン、コンロ
- **[FastWorkbench](https://www.curseforge.com/minecraft/mc-mods/fastworkbench)**: 作業台とインベントリのクラフト欄
- **[Immersive Engineering](https://www.curseforge.com/minecraft/mc-mods/immersive-engineering)**: すべてのレシピ機械
- **[Industrial Foregoing](https://www.curseforge.com/minecraft/mc-mods/industrial-foregoing)**: 溶解室、流体抽出機、資源豊富なかまど
- **[Integrated Dynamics](https://www.curseforge.com/minecraft/mc-mods/integrated-dynamics)**: 圧搾機、乾燥槽
- **[Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism)**: すべての機械と工場、定式組立機、QIO のクラフト、ロビット
- **[Mystical Agriculture](https://www.curseforge.com/minecraft/mc-mods/mystical-agriculture)**: 種子再処理機、祭壇、魂抽出機、ソウリウムのスポナー
- **[PneumaticCraft: Repressurized](https://www.curseforge.com/minecraft/mc-mods/pneumaticcraft-repressurized)**: すべての機械、ヒートフレーム、ドローン、爆発クラフト
- **[Polymorph](https://www.curseforge.com/minecraft/mc-mods/polymorph)**: レシピの選択
- **[Powah](https://www.curseforge.com/minecraft/mc-mods/powah-rearchitected)**: エナジャイジングオーブ
- **[Refined Storage](https://www.curseforge.com/minecraft/mc-mods/refined-storage)**: 製作グリッド、自動クラフト
- **[Sophisticated Backpacks](https://www.curseforge.com/minecraft/mc-mods/sophisticated-backpacks)**: クラフト・圧縮・かまど系のアップグレード
- **[Thermal Series](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion)**: すべてのレシピ機械
- **[Tinkers' Construct](https://www.curseforge.com/minecraft/mc-mods/tinkers-construct)**: 溶融、鋳造、合金、部品作成台、ティンカー台、モディファイア作業台
- **[Tom's Simple Storage](https://www.curseforge.com/minecraft/mc-mods/toms-storage)**: クラフト端末
- ほかの多くの Mod の機械

詳しくは[レシピのロック](https://github.com/yuhhamu/ResearchLib/blob/main/docs/recipe-locks.ja.md)

## 機能

### プレイヤー向け

- **研究ツリー画面**(キー **J**): 検索、予約、残り時間、進行中の表示。
- **研究台**: 手作業で研究。タイミングよく **Space** で加速。
- **研究所**: FE かレッドストーン燃料。速度・生産力・効率モジュール。
- **サイエンスパック5種**: 原始・加工・金属・次元・ネザライト。
- **JEI**: ロック中のレシピに印と、研究へ移るボタン。

### パック制作者向け

- **KubeJS でもデータパックでも**同じ名前で書けます。指定は KubeJS と同じ書き方です。
- **ProbeJS**(6.x / 7.x): `ResearchLibEvents.define` の補完と説明。`/probejs dump` を実行。
- **条件**: 前提、サイエンスパック、トリガー(作る・拾う・掘る・倒す・置く・製錬・ディメンション移動)。レベル制・無限研究。
- **ロック**: レシピ(「対応している Mod」を参照)、アイテム(使う・拾う・装備(Curios を含む)・道具・機械へのアップグレードや増幅器の取り付け)、ブロック、組み込みの41行動。
- **報酬**: 属性ボーナス、スクリプトへのイベント。
- **ゲーム内エディタ**(OP、データパックのノード)。
- **ツリー選択**: ワールド作成時、後から `/research tree`。
- **進捗**: サーバー全体(既定)、プレイヤー別、FTB Teams のチーム別。
- **コマンド**: `/research grant`・`revoke`・`reset`・`query`・`tree`・`locks`(権限2)。
- **独自のパック・機械**: KubeJS でサイエンスパック・研究所・研究台(2ブロック以上も可)を追加し、GUI の配置を変え、client スクリプトで GUI に描き足せます。`config/research_lib-common.toml` で ResearchLib のレシピ(`disable_default_recipes`)やアイテム(`disable_default_items`)を無効にできます。

## 説明書

```js
ResearchLibEvents.define(event => {
  event.tree('mypack:my_tree').name('My Tree').icon('minecraft:book')
  event.node('mypack:blast_furnace').tree('mypack:my_tree')
    .name('溶鉱炉').icon('minecraft:blast_furnace')
    .cost('research_lib:primitive_pack', 10, 5) // パック, 1回の秒数, 回数
    .lockRecipes('minecraft:blast_furnace')
})
```

GitHub の説明書:

- [研究ツリーの書き方](https://github.com/yuhhamu/ResearchLib/blob/main/docs/trees.ja.md): KubeJS とデータパック、レシピの指定、ノードの項目
- [サイエンスパック・研究所・研究台](https://github.com/yuhhamu/ResearchLib/blob/main/docs/machines.ja.md): KubeJS での追加、GUI の配置
- [レシピのロック](https://github.com/yuhhamu/ResearchLib/blob/main/docs/recipe-locks.ja.md): 対応している Mod、だれの研究で判定するか、サーバー設定

## 必要なもの

- Minecraft: 1.20.1
- ModLoader: Forge 47 以上
- 依存Mod:
  - [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)(0.1.0以上、**必須**)
  - [JEI](https://www.curseforge.com/minecraft/mc-mods/jei)(15.x、任意)
  - [FTB Teams](https://www.curseforge.com/minecraft/mc-mods/ftb-teams-forge)(2001.x、任意)
  - [KubeJS](https://www.curseforge.com/minecraft/mc-mods/kubejs)(2001.x、任意)
  - [ProbeJS](https://www.curseforge.com/minecraft/mc-mods/probejs)(6.x / 7.x、任意)
  - [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2)(15.x、任意)
  - [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios)(5.x、任意)
  - [Create](https://www.curseforge.com/minecraft/mc-mods/create)(6.0.x)、[Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight)(1.3.x)、[Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism)(10.4.x)(任意)
  - [Ars Nouveau](https://www.curseforge.com/minecraft/mc-mods/ars-nouveau)(4.12.x)、[Botania](https://www.curseforge.com/minecraft/mc-mods/botania)(456)、[Extended Crafting](https://www.curseforge.com/minecraft/mc-mods/extended-crafting)(6.0.x)、[Immersive Engineering](https://www.curseforge.com/minecraft/mc-mods/immersive-engineering)(10.2.x)、[Industrial Foregoing](https://www.curseforge.com/minecraft/mc-mods/industrial-foregoing)(3.5.x)、[Mystical Agriculture](https://www.curseforge.com/minecraft/mc-mods/mystical-agriculture)(7.0.x)、[Refined Storage](https://www.curseforge.com/minecraft/mc-mods/refined-storage)(1.12.x)、[Thermal Expansion](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion)(11.0.x)、[Tinkers' Construct](https://www.curseforge.com/minecraft/mc-mods/tinkers-construct)(3.11.x・3.12.x)(任意)
  - [Ender IO](https://www.curseforge.com/minecraft/mc-mods/ender-io)(6.2.x)、[FastWorkbench](https://www.curseforge.com/minecraft/mc-mods/fastworkbench)(8.0.x)、[Integrated Dynamics](https://www.curseforge.com/minecraft/mc-mods/integrated-dynamics)(1.31.x)、[PneumaticCraft: Repressurized](https://www.curseforge.com/minecraft/mc-mods/pneumaticcraft-repressurized)(6.0.x)、[Polymorph](https://www.curseforge.com/minecraft/mc-mods/polymorph)(0.49.x)、[Powah](https://www.curseforge.com/minecraft/mc-mods/powah-rearchitected)(5.0.x)、[Sophisticated Backpacks](https://www.curseforge.com/minecraft/mc-mods/sophisticated-backpacks)(3.26.x)、[Tom's Simple Storage](https://www.curseforge.com/minecraft/mc-mods/toms-storage)(1.7.x)(任意)

**サーバーとクライアントの両方**に入れてください。

## 導入方法

1. Forge を導入。
2. ResearchLib と WhoPutItThere を `mods` に入れる。
3. 研究ツリーを追加する。

## 既知の制限

- 機械は設置者の研究で判定します。個人別・チーム別の進捗では、設置者不明の機械(村のかまど、ディスペンサー設置など)はロックされたままです。置き直してください。
- 上にない Mod の機械には、研究後に中身を入れ替えるまで動かないものがあります。

## 不具合の報告

[GitHub Issues](https://github.com/yuhhamu/ResearchLib/issues) か、このページのコメント欄でお知らせください。

## クレジット

- 開発: yuhhamu

## ライセンス

本MODは MIT ライセンスの下で公開されています。

Copyright (c) 2026 yuhhamu
