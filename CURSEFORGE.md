# ResearchLib

> This mod was developed with the help of Anthropic's AI assistant "Claude".

**Requires [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere).**

**This is a Beta.** Back up your world before using it.

## What does this mod do?

ResearchLib adds Factorio-style research to Minecraft. Players pick a technology, feed science packs into a lab, and unlock recipes, items and actions as the research completes.

ResearchLib is a **library**. It does **not** come with a research tree. The trees come from datapacks, KubeJS scripts, other mods or modpacks. Without a tree, nothing is locked and the game plays as usual.

## Features

### For players

- **Research Tree screen** (default key: **J**): the tree is laid out automatically. You can search, queue research, and reorder the queue by dragging. It shows the estimated time left, and a small HUD shows the research in progress.
- **Research Bench**: research by hand with primitive science packs. Press **Space** at the right moment for a speed boost.
- **Research Lab**: takes every science pack tier. It runs on Forge Energy (FE), or on redstone dust as fuel. Speed, productivity and efficiency modules (3 tiers each) change how it works.
- **5 science packs** with recipes: primitive, processed, metal, dimensional and netherite.
- **JEI**: locked recipes get a "Locked" badge and a button that jumps to the research that unlocks them.

### For pack makers

- **Datapack driven**: trees, nodes, currencies and pack conversions are JSON. No code needed.
- **What a node needs**: prerequisites, a science pack cost, or a trigger (craft, pick up, mine, kill, place, smelt, or enter a dimension). Nodes can have levels, including infinite research.
- **What a node can lock**:
  - recipes in the crafting table, furnaces, stonecutter, smithing table and brewing stand
  - every recipe of a machine type from another mod (`research_lib:recipe_type`)
  - items and blocks
  - 41 built-in actions, such as entering the Nether, breeding, villager trading, taming, elytra flight and enchanting
- **What a node can give**: attribute bonuses, or a named event for KubeJS scripts (see below).
- **In-game editor**: operators can edit nodes from the Research Tree screen, including the script events a node sends. Changes are saved to a datapack in the world.
- **World creation**: choose which trees are enabled when you create a world. Change it later with `/research tree`.
- **Who shares progress**: the whole server (default), each player (config), or each FTB Teams team.
- **KubeJS**: run your own script when a research completes. Give the node a script event name in the editor (or a `research_lib:fire_event` unlock with `"data": { "event": "open_gate" }`), then listen for it:

  ```js
  ResearchLibEvents.fireEvent('open_gate', event => {
    event.players.forEach(p => p.tell('The gate is open!'))
  })
  ```

  `event` has `name`, `nodeId`, `scopeKey`, `data`, `players` and `server`. Other events: `nodeUnlocked`, `nodeSelected`, `queueChanged`, `treeSelectionFinalized`. The `ResearchLib` binding checks unlock state from scripts.
- **AE2**: autocrafting requests are blocked for locked recipes.
- **Admin commands**: `/research grant`, `revoke`, `reset`, `query`, `tree`, `locks` (permission level 2).

## A minimal tree

Put these files in a datapack:

`data/mypack/research_tree/my_tree.json`

```json
{
  "display_name": "My Tree",
  "icon": "minecraft:book",
  "default_enabled": true
}
```

`data/mypack/research_node/blast_furnace.json`

```json
{
  "prerequisites": [],
  "science_pack_cost": {
    "packs": ["research_lib:primitive_pack"],
    "processing_ticks": 200,
    "times": 5
  },
  "locks": [
    { "type": "research_lib:recipe", "recipes": ["minecraft:blast_furnace"] }
  ],
  "display": {
    "title": "Blast Furnace",
    "description": "Smelt ores twice as fast.",
    "icon": "minecraft:blast_furnace",
    "category": "mypack:my_tree"
  }
}
```

The blast furnace can't be crafted until this research is done. It takes 5 primitive science packs, 10 seconds each, in a Research Bench or Research Lab.

## Requirements

- Minecraft: 1.20.1
- ModLoader: Forge 47 or later
- Dependencies:
  - [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere) (0.1.0+) — **required**
  - [JEI](https://www.curseforge.com/minecraft/mc-mods/jei) (15.x) — optional
  - [FTB Teams](https://www.curseforge.com/minecraft/mc-mods/ftb-teams-forge) (2001.x) — optional
  - [KubeJS](https://www.curseforge.com/minecraft/mc-mods/kubejs) (2001.x) — optional
  - [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2) (15.x) — optional

Install it on **both the server and the client**.

## Installation

1. Install Forge.
2. Put this mod's jar file and WhoPutItThere's jar file into your `mods` folder.
3. Add a research tree with a datapack, KubeJS, or a mod that provides one.

## Known Limitations

- Furnaces, blast furnaces and smokers use the research of the player who placed them. If no placer is known (village furnaces, or blocks placed before this mod was installed), locked recipes can't be made in them. Break the block and place it again.
- Brewing locks always use the server-wide progress, because Minecraft does not tell which player is brewing.
- AE2: only the requested item is checked. A locked intermediate can still be made as part of an unlocked final item. Requests from Pattern Providers are not checked.
- JEI 16 and later are not supported.
- The default key J is also used by JourneyMap. If both are installed, change one of them in Controls.

## Reporting Issues

Please report bugs in the comments on this page.

## Credits

- Developed by yuhhamu

## License

This mod is licensed under MIT.

Copyright (c) 2026 yuhhamu

---

# ResearchLib

> 本MODの開発にはAnthropicのAIアシスタント「Claude」を活用しています。

**前提MOD: [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)**

**Beta版です。** 使う前にワールドのバックアップを取ってください。

## これは何をするMODですか?

Factorio のような「研究」を Minecraft に追加します。プレイヤーは技術を選び、サイエンスパックを研究所に入れて研究し、完了するとレシピ・アイテム・行動が解禁されます。

ResearchLib は**ライブラリ**で、研究ツリーは**同梱していません**。ツリーはデータパック、KubeJS、他のMODやモッドパックから追加します。ツリーが無ければ何もロックされず、普段どおりに遊べます。

## 機能

### プレイヤー向け

- **研究ツリー画面**(既定のキー: **J**): ツリーは自動で並びます。検索、研究の予約(キュー)、ドラッグでの並べ替えができます。完了までの目安時間を表示し、研究中の内容は小さなHUDにも出ます。
- **研究台**: 原始サイエンスパックで手作業の研究をします。タイミングよく **Space** を押すと速くなります。
- **研究所**: すべての段階のサイエンスパックを使えます。Forge Energy(FE)か、燃料のレッドストーンで動きます。速度・生産力・効率のモジュール(各3段階)で性能が変わります。
- **サイエンスパック5種**(レシピ付き): 原始・加工・金属・次元・ネザライト。
- **JEI**: ロック中のレシピに「ロック中」の印と、解禁する研究へ移るボタンが付きます。

### パック制作者向け

- **データパックで定義**: ツリー・ノード・通貨・パックの変換は JSON で書きます。コードは不要です。
- **研究に必要なもの**: 前提、サイエンスパックのコスト、またはトリガー(作る・拾う・掘る・倒す・置く・製錬する・ディメンションに入る)。レベル制や無限研究も作れます。
- **ロックできるもの**:
  - 作業台・かまど類・石切台・鍛冶台・醸造台のレシピ
  - 他MODの機械の種類ごとのレシピすべて(`research_lib:recipe_type`)
  - アイテムとブロック
  - 組み込みの41種類の行動(ネザーへの移動、繁殖、村人との取引、手懐け、エリトラでの滑空、エンチャントなど)
- **研究で得られるもの**: 属性ボーナスや、KubeJS スクリプトへ送る名前付きのイベント(下記)。
- **ゲーム内エディタ**: OP は研究ツリー画面からノードを編集できます。ノードが送るスクリプトイベントも設定できます。変更はワールド内のデータパックに保存されます。
- **ワールド作成時の選択**: 有効にするツリーをワールド作成画面で選べます。後から `/research tree` で変えられます。
- **進捗の共有単位**: サーバー全体(既定)、プレイヤーごと(設定)、FTB Teams のチームごと。
- **KubeJS**: 研究が終わったときに自分のスクリプトを動かせます。エディタでノードにスクリプトイベントの名前を付け(または解禁効果 `research_lib:fire_event` に `"data": { "event": "open_gate" }` を書き)、スクリプト側で受け取ります。

  ```js
  ResearchLibEvents.fireEvent('open_gate', event => {
    event.players.forEach(p => p.tell('門が開いた!'))
  })
  ```

  `event` からは `name`・`nodeId`・`scopeKey`・`data`・`players`・`server` が使えます。ほかのイベント: `nodeUnlocked`・`nodeSelected`・`queueChanged`・`treeSelectionFinalized`。`ResearchLib` バインディングで解禁状況も確認できます。
- **AE2**: ロック中のレシピはオートクラフトの要求を止めます。
- **管理者コマンド**: `/research grant`・`revoke`・`reset`・`query`・`tree`・`locks`(権限レベル2)。

## 最小のツリー

次のファイルをデータパックに入れます。

`data/mypack/research_tree/my_tree.json`

```json
{
  "display_name": "My Tree",
  "icon": "minecraft:book",
  "default_enabled": true
}
```

`data/mypack/research_node/blast_furnace.json`

```json
{
  "prerequisites": [],
  "science_pack_cost": {
    "packs": ["research_lib:primitive_pack"],
    "processing_ticks": 200,
    "times": 5
  },
  "locks": [
    { "type": "research_lib:recipe", "recipes": ["minecraft:blast_furnace"] }
  ],
  "display": {
    "title": "Blast Furnace",
    "description": "Smelt ores twice as fast.",
    "icon": "minecraft:blast_furnace",
    "category": "mypack:my_tree"
  }
}
```

この研究が終わるまで溶鉱炉は作れません。研究台か研究所で、原始サイエンスパック5個(1個10秒)を使って研究します。

## 必要なもの

- Minecraft: 1.20.1
- ModLoader: Forge 47 以上
- 依存Mod:
  - [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)(0.1.0以上、**必須**)
  - [JEI](https://www.curseforge.com/minecraft/mc-mods/jei)(15.x、任意)
  - [FTB Teams](https://www.curseforge.com/minecraft/mc-mods/ftb-teams-forge)(2001.x、任意)
  - [KubeJS](https://www.curseforge.com/minecraft/mc-mods/kubejs)(2001.x、任意)
  - [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2)(15.x、任意)

**サーバーとクライアントの両方**に入れてください。

## 導入方法

1. Forge を導入する。
2. 本MODと WhoPutItThere の jar ファイルを `mods` フォルダに配置する。
3. データパック・KubeJS・ツリーを含むMODのいずれかで、研究ツリーを追加する。

## 既知の制限

- かまど・溶鉱炉・燻製器は、設置したプレイヤーの研究状況で判定します。設置者が分からないもの(村のかまどや、このMODを入れる前に置いたもの)では、ロック中のレシピは作れません。壊して置き直してください。
- 醸造のロックは、常にサーバー全体の進捗で判定します。Minecraft が「誰が醸造しているか」を渡さないためです。
- AE2: 判定するのは要求したアイテムだけです。ロック中の中間素材でも、解禁済みの最終成果物の材料としてなら作れてしまいます。Pattern Provider からの要求は判定しません。
- JEI 16 以降には対応していません。
- 既定のキー J は JourneyMap と重なります。両方入れる場合は、操作設定でどちらかを変えてください。

## 不具合の報告

このページのコメント欄でお知らせください。

## クレジット

- 開発: yuhhamu

## ライセンス

本MODは MIT ライセンスの下で公開されています。

Copyright (c) 2026 yuhhamu
