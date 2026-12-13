# ResearchLib

> This mod was developed with the help of Anthropic's AI assistant "Claude".

**Requires [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere).**

**This is a Beta.** Back up your world before using it. The data formats (datapacks, KubeJS scripts, saved progress) will stay compatible in future versions. Exception: 0.2.0 removed the old currency cost, and `getNodeProgress` / `getCurrentResearchProgress` lost their currency argument.

## What does this mod do?

Factorio-style research for Minecraft: put science packs into a lab, finish research, unlock recipes, items and actions.

A **library**: no research tree is included. Add trees with datapacks, KubeJS or other mods. Without a tree, nothing is locked.

## Supported mods

Mods whose machines follow recipe locks:

| Mod | Where recipes are locked |
|---|---|
| Minecraft | Crafting table and inventory grid (crafting recipes from any mod), furnace, blast furnace, smoker, campfire, smithing table, stonecutter, brewing stand |
| [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2) 15.x | Autocrafting, Crafting Terminal, Inscriber, Charger, Entropy Manipulator, in-water crafting |
| [Create](https://www.curseforge.com/minecraft/mc-mods/create) 6.0 | Millstone (other machines not checked yet) |
| [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) 1.3 | Cooking Pot, Cutting Board |

**Other mods**: machines and workstations that look recipes up the standard Minecraft way follow recipe locks too (server config `enable_generic_machine_lock`, on by default). A machine uses the research of the player who placed it; crafting by hand (right-click, GUI) uses that player's research. To leave a mod alone, list it in `generic_lock_excluded_mods`, or put blocks in the block tag `research_lib:generic_lock_exempt`. Machines with their own recipe lookup are not covered.

**Planned** (no date yet):

- [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism): recipe locks in its machines (basic machines, factories, chemical machines) and in QIO autocrafting.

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
- **Locks**: recipes (see *Supported mods*), items, blocks, 41 built-in actions.
- **Rewards**: attribute bonuses, script events.
- **In-game editor** for datapack nodes (operators).
- **Tree selection** at world creation, `/research tree` later.
- **Progress**: server-wide (default), per player, or per FTB Teams team.
- **Commands**: `/research grant`, `revoke`, `reset`, `query`, `tree`, `locks` (level 2).
- **Your own packs and machines**: add science packs, labs and benches (also bigger than one block) with KubeJS, give them their own GUI layout, and draw on their GUI from client scripts. `config/research_lib-common.toml` turns off ResearchLib's recipes (`disable_default_recipes`) or its items (`disable_default_items`).

## Writing a tree

### KubeJS (`kubejs/server_scripts`)

```js
ResearchLibEvents.define(event => {
  event.tree('mypack:my_tree').name('My Tree').icon('minecraft:book')

  event.node('mypack:blast_furnace')
    .tree('mypack:my_tree')
    .name('Blast Furnace')
    .description('Smelt ores twice as fast.')
    .icon('minecraft:blast_furnace')
    .cost('research_lib:primitive_pack', 10, 5) // pack(s), seconds per cycle, cycles
    .lockRecipes('minecraft:blast_furnace')

  event.node('mypack:beds')
    .tree('mypack:my_tree')
    .name('Beds')
    .icon('minecraft:red_bed')
    .requires('mypack:blast_furnace')
    .cost('research_lib:primitive_pack', 10, 3)
    .lockRecipes({ output: '#minecraft:beds' })
    .lockActions('research_lib:villager_trading')
    .fireEvent('beds_done')
})

// runs when mypack:beds is researched
ResearchLibEvents.fireEvent('beds_done', event => {
  event.players.forEach(p => p.tell('You can make beds now!'))
})
```

`/reload` applies changes. `event.remove(id)` / `event.removeTree(id)` remove datapack nodes and trees.

### Datapack

`data/mypack/research_tree/my_tree.json`

```json
{ "name": "My Tree", "icon": "minecraft:book" }
```

`data/mypack/research_node/blast_furnace.json`

```json
{
  "tree": "mypack:my_tree",
  "name": "Blast Furnace",
  "description": "Smelt ores twice as fast.",
  "icon": "minecraft:blast_furnace",
  "cost": { "packs": ["research_lib:primitive_pack"], "seconds": 10, "times": 5 },
  "locks": { "recipes": ["minecraft:blast_furnace"] }
}
```

Locks the blast furnace until researched: 5 primitive packs, 10 seconds each.

### Picking recipes, items and blocks (KubeJS style)

- **Recipes**: an id, a regex (`'/_stairs$/'`), or a filter: `output`, `input`, `type`, `mod`, `id`, `group`, `not`, `or`, `and`. All keys in an object must match; a list matches any. `and: [...]` combines filters, e.g. `{ and: [{ output: '#minecraft:planks' }, { not: { output: 'minecraft:oak_planks' } }] }`. `{ type: '...' }` locks a whole machine.
- **Items and blocks**: `'minecraft:stone'`, `'#forge:ingots'`, `'@create'`, `'/_ore$/'`.

### Node reference

| KubeJS | JSON | |
|---|---|---|
| `.tree(id)` | `tree` | tree the node belongs to |
| `.name(text)` `.description(text)` `.icon(item)` | `name` `description` `icon` | text or translation key |
| `.requires(ids)` | `requires` | prerequisites |
| `.cost(packs, seconds, times)` | `cost: { packs, seconds, times }` | packs are used together, one set per cycle |
| `.trigger(type, target)` | `trigger: { type, item/block/entity/dimension }` | `craft_item` `pickup_item` `smelt_item` `mine_block` `place_block` `kill_entity` `enter_dimension` |
| `.levels({...})` | `levels` | levelled / infinite research |
| `.lockRecipes(...)` | `locks: { recipes }` | |
| `.lockItems(items, kinds?)` | `locks: { items: ['id', { item, kinds }] }` | kinds: `use` (right-click), `pickup`, `equip` (armor, shield), `tool` (attack, mining). Default: all but `pickup` |
| `.lockBlocks(blocks, kinds?)` | `locks: { blocks: ['id', { block, kinds }] }` | kinds: `place`, `break`, `use` (open, operate). Default: `place` |
| `.hideFromJei()` | `locks: { hide_from_jei: true }` | hide the locked items/blocks in JEI |
| `.lockActions(ids)` | `locks: { actions }` | e.g. `research_lib:elytra_flight` |
| `.lockBrewing(ingredient, input, output)` | `locks: { brewing: [{ ingredient, input, output }] }` | |
| `.fireEvent(names)` | `events` | names for `ResearchLibEvents.fireEvent` |
| `.effect({...})` | `effects` | e.g. `{ type: 'research_lib:attribute_bonus', ... }` |
| `.sort(n)` `.silent()` `.tags(list)` `.position(x, y)` | `sort` `silent` `tags` `position` | |

Trees: `.name()` `.icon()` `.enabled(false)` `.dependencies(ids)` / `name` `icon` `enabled` `dependencies`.

Events: `fireEvent`, `nodeUnlocked`, `nodeSelected`, `queueChanged`, `treeSelectionFinalized`. The `ResearchLib` binding checks unlock state.

## Adding science packs, labs and benches (KubeJS)

`kubejs/startup_scripts` (needs a restart):

```js
StartupEvents.registry('item', e => {
  e.create('mypack:alien_pack', 'research_lib:science_pack').tier(3)
})
StartupEvents.registry('block', e => {
  e.create('mypack:advanced_lab', 'research_lib:lab')
    .moduleSlots(4).maxPackTier(5).powerUsage(40).powerCapacity(50000)
    .packSlots('generic', 6)
  e.create('mypack:big_bench', 'research_lib:bench')
    .packs(['research_lib:primitive_pack', 'mypack:alien_pack'])
    .parts([[0, 0, 0], [1, 0, 0]])
    .partModel([0, 0, 0], 'mypack:block/big_bench_left')
    .partModel([1, 0, 0], 'mypack:block/big_bench_right')
})
```

- **Science pack**: also registers a pack with the item's id; use that id in `.cost()`.
- **Lab / bench**: the values here are defaults. Textures are yours, as for any KubeJS block: `front`, `side`, `top`, `bottom`, and `front_active` while researching; or `model(...)` / `partModel(part, model, activeModel)`.
- **Pack slots**: `'dedicated'` (one slot per pack, default), `('generic', n)` (slots that take any accepted pack), or a list of pack ids and `'generic'`.
- **Bigger machines**: `.parts([[right, up, back], ...])` from the placed block. Placed only if every block is free; any block opens the GUI and takes items and power (`.ports(...)` limits that); breaking one breaks all. Models face north: the block to the right of the front is at -X.
- **GUI**: `.gui(g => g.size(w, h).background('mypack:textures/gui/lab.png').packSlots(x, y, perRow).moduleSlots(...).fuelSlot(...).inventory(...).move(part, x, y).color(part, 0xFF3FA0FF).hide(part))`. `ResearchLibEvents.modifyGui('research_lib:research_lab', g => ...)` changes ResearchLib's own machines.
- **GUI parts**: lab `title`, `help`, `card`, `research_title`, `research_bar`, `research_percent`, `no_selection`, `productivity_bar`, `energy_bar`, `fuel_bar`; bench `title`, `help`, `card`, `research_title`, `progress_bar`, `progress_percent`, `no_selection`, `qte_bar`, `qte_button`, `unsupported_band`. Moving the slots does not move the other parts.

`kubejs/server_scripts` (applied on `/reload`, only the values you set change):

```js
ResearchLibEvents.define(event => {
  event.lab('mypack:advanced_lab').moduleSlots(6)
  event.bench('research_lib:research_bench').packs(['research_lib:primitive_pack', 'research_lib:processed_pack'])
  event.sciencePack('mypack:alien_pack').tier(4)
  event.sciencePack('mypack:other_pack').item('othermod:thing').tier(2)
})
```

`kubejs/client_scripts`:

```js
ResearchLibEvents.drawGui('mypack:advanced_lab', event => {
  if (event.background) { event.cancel('productivity_bar'); return }
  event.fill(120, 4, 40, 8, 0xFF203040)
  event.fill(121, 5, Math.round(38 * event.progress), 6, 0xFF55FFFF)
})
ResearchLibEvents.guiTooltip('mypack:advanced_lab', event => {
  if (event.isHovering(120, 4, 40, 8)) event.add(Text.of(Math.round(event.progress * 100) + '%'))
})
```

The same values are Painter variables while the GUI is open (`$research_progress`, `$research_energy`, ...). Datapacks: `research_bench` takes `accepted_conversions` and `pack_slots`; `research_lab_tier` takes `pack_slots`.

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

Install on **both server and client**.

## Installation

1. Install Forge.
2. Put ResearchLib and WhoPutItThere into `mods`.
3. Add a research tree.

## Known Limitations

- Machines use their placer's research. With per-player or team progress, machines with no known placer (village furnaces, dispenser-placed) stay locked; place them again.
- Machines of mods not in the table above may remember that they found no recipe. After the research is done, such a machine starts once its inputs change (add or take out an item).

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

**Beta版です。** 使う前にワールドのバックアップを取ってください。データ形式(データパック・KubeJS スクリプト・保存された進捗)の互換性は今後の版でも維持します。例外: 0.2.0 で旧方式の通貨コストを廃止し、`getNodeProgress` / `getCurrentResearchProgress` の通貨の引数をなくしました。

## これは何をするMODですか?

Factorio のような研究を追加します。サイエンスパックで研究し、レシピ・アイテム・行動を解禁します。

**ライブラリ**です。研究ツリーは同梱していません。データパック・KubeJS・他MODで追加します。ツリーが無ければ何もロックされません。

## 対応している Mod

機械がレシピのロックに従う Mod:

| Mod | レシピがロックされる場所 |
|---|---|
| Minecraft | 作業台とインベントリのクラフト欄(どの Mod のクラフトレシピも)、かまど、溶鉱炉、燻製器、焚き火、鍛冶台、石切台、醸造台 |
| [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2) 15.x | 自動クラフト、クラフト端末、インスクライバー、チャージャー、エントロピー操作器、水中クラフト |
| [Create](https://www.curseforge.com/minecraft/mc-mods/create) 6.0 | 石臼(ほかの機械は未確認) |
| [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) 1.3 | 調理鍋、まな板 |

**ほかの Mod**: Minecraft 標準の方法でレシピを探す機械や作業台も、レシピのロックに従います(サーバー設定 `enable_generic_machine_lock`、既定でオン)。機械は置いたプレイヤーの研究、手で作るとき(右クリック・GUI)はそのプレイヤーの研究で判定します。対象から外したい Mod は `generic_lock_excluded_mods` に、ブロックはブロックタグ `research_lib:generic_lock_exempt` に入れてください。独自の方法でレシピを探す機械には効きません。

**対応予定**(時期は未定):

- [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism): 機械(基本機械・ファクトリー・化学処理の機械)と QIO の自動クラフトでのレシピのロック。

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
- **ロック**: レシピ(「対応している Mod」を参照)、アイテム、ブロック、組み込みの41行動。
- **報酬**: 属性ボーナス、スクリプトへのイベント。
- **ゲーム内エディタ**(OP、データパックのノード)。
- **ツリー選択**: ワールド作成時、後から `/research tree`。
- **進捗**: サーバー全体(既定)、プレイヤー別、FTB Teams のチーム別。
- **コマンド**: `/research grant`・`revoke`・`reset`・`query`・`tree`・`locks`(権限2)。
- **独自のパック・機械**: KubeJS でサイエンスパック・研究所・研究台(2ブロック以上も可)を追加し、GUI の配置を変え、client スクリプトで GUI に描き足せます。`config/research_lib-common.toml` で ResearchLib のレシピ(`disable_default_recipes`)やアイテム(`disable_default_items`)を無効にできます。

## ツリーの書き方

### KubeJS(`kubejs/server_scripts`)

```js
ResearchLibEvents.define(event => {
  event.tree('mypack:my_tree').name('My Tree').icon('minecraft:book')

  event.node('mypack:blast_furnace')
    .tree('mypack:my_tree')
    .name('溶鉱炉')
    .description('鉱石を2倍の速さで製錬する。')
    .icon('minecraft:blast_furnace')
    .cost('research_lib:primitive_pack', 10, 5) // パック, 1回の秒数, 回数
    .lockRecipes('minecraft:blast_furnace')

  event.node('mypack:beds')
    .tree('mypack:my_tree')
    .name('ベッド')
    .icon('minecraft:red_bed')
    .requires('mypack:blast_furnace')
    .cost('research_lib:primitive_pack', 10, 3)
    .lockRecipes({ output: '#minecraft:beds' })
    .lockActions('research_lib:villager_trading')
    .fireEvent('beds_done')
})

// mypack:beds の研究が終わったときに動く
ResearchLibEvents.fireEvent('beds_done', event => {
  event.players.forEach(p => p.tell('ベッドが作れるようになった!'))
})
```

`/reload` で反映。`event.remove(id)`・`event.removeTree(id)` でデータパックのノード・ツリーを除けます。

### データパック

`data/mypack/research_tree/my_tree.json`

```json
{ "name": "My Tree", "icon": "minecraft:book" }
```

`data/mypack/research_node/blast_furnace.json`

```json
{
  "tree": "mypack:my_tree",
  "name": "Blast Furnace",
  "description": "Smelt ores twice as fast.",
  "icon": "minecraft:blast_furnace",
  "cost": { "packs": ["research_lib:primitive_pack"], "seconds": 10, "times": 5 },
  "locks": { "recipes": ["minecraft:blast_furnace"] }
}
```

研究が終わるまで溶鉱炉を作れません。原始パック5個、1個10秒。

### レシピ・アイテム・ブロックの指定(KubeJS と同じ書き方)

- **レシピ**: ID、正規表現(`'/_stairs$/'`)、またはフィルタ(`output`・`input`・`type`・`mod`・`id`・`group`・`not`・`or`・`and`)。オブジェクトはすべて一致、リストはどれか一致。`and: [...]` で条件を重ねられます(例: `{ and: [{ output: '#minecraft:planks' }, { not: { output: 'minecraft:oak_planks' } }] }`)。`{ type: '...' }` は機械1種類の全レシピ。
- **アイテム・ブロック**: `'minecraft:stone'`、`'#forge:ingots'`、`'@create'`、`'/_ore$/'`。

### ノードの項目

| KubeJS | JSON | |
|---|---|---|
| `.tree(id)` | `tree` | 所属するツリー |
| `.name(文字)` `.description(文字)` `.icon(アイテム)` | `name` `description` `icon` | 文字列か翻訳キー |
| `.requires(ID)` | `requires` | 前提 |
| `.cost(パック, 秒, 回数)` | `cost: { packs, seconds, times }` | パックは1回ごとに1組ずつ同時に使う |
| `.trigger(種類, 対象)` | `trigger: { type, item/block/entity/dimension }` | `craft_item` `pickup_item` `smelt_item` `mine_block` `place_block` `kill_entity` `enter_dimension` |
| `.levels({...})` | `levels` | レベル制・無限研究 |
| `.lockRecipes(...)` | `locks: { recipes }` | |
| `.lockItems(アイテム, 種類?)` | `locks: { items: ['ID', { item, kinds }] }` | 種類: `use`(右クリック)・`pickup`(拾う)・`equip`(防具・盾)・`tool`(攻撃・採掘)。省略時は `pickup` 以外すべて |
| `.lockBlocks(ブロック, 種類?)` | `locks: { blocks: ['ID', { block, kinds }] }` | 種類: `place`(置く)・`break`(壊す)・`use`(開く・操作)。省略時は `place` |
| `.hideFromJei()` | `locks: { hide_from_jei: true }` | ロック中のアイテム・ブロックを JEI から隠す |
| `.lockActions(ID)` | `locks: { actions }` | 例: `research_lib:elytra_flight` |
| `.lockBrewing(材料, 元, 結果)` | `locks: { brewing: [{ ingredient, input, output }] }` | |
| `.fireEvent(名前)` | `events` | `ResearchLibEvents.fireEvent` へ送る名前 |
| `.effect({...})` | `effects` | 例: `{ type: 'research_lib:attribute_bonus', ... }` |
| `.sort(n)` `.silent()` `.tags(一覧)` `.position(x, y)` | `sort` `silent` `tags` `position` | |

ツリー: `.name()` `.icon()` `.enabled(false)` `.dependencies(ID)` / `name` `icon` `enabled` `dependencies`。

イベント: `fireEvent`・`nodeUnlocked`・`nodeSelected`・`queueChanged`・`treeSelectionFinalized`。`ResearchLib` バインディングで解禁状況を確認できます。

## サイエンスパック・研究所・研究台の追加(KubeJS)

`kubejs/startup_scripts`(反映は再起動):

```js
StartupEvents.registry('item', e => {
  e.create('mypack:alien_pack', 'research_lib:science_pack').tier(3)
})
StartupEvents.registry('block', e => {
  e.create('mypack:advanced_lab', 'research_lib:lab')
    .moduleSlots(4).maxPackTier(5).powerUsage(40).powerCapacity(50000)
    .packSlots('generic', 6)
  e.create('mypack:big_bench', 'research_lib:bench')
    .packs(['research_lib:primitive_pack', 'mypack:alien_pack'])
    .parts([[0, 0, 0], [1, 0, 0]])
    .partModel([0, 0, 0], 'mypack:block/big_bench_left')
    .partModel([1, 0, 0], 'mypack:block/big_bench_right')
})
```

- **サイエンスパック**: アイテムと同じ ID のパックも登録されます。`.cost()` ではその ID を使います。
- **研究所・研究台**: ここの値が既定値です。テクスチャは KubeJS の普通のブロックと同じく用意してください(`front`・`side`・`top`・`bottom`、研究中は `front_active`)。`model(...)` や `partModel(位置, モデル, 研究中のモデル)` も使えます。
- **パックのスロット**: `'dedicated'`(パックごとに1つ、既定)、`('generic', 個数)`(受け付けるパックならどれでも入る)、またはパックの ID と `'generic'` を並べた一覧。
- **大きな機械**: `.parts([[右, 上, 奥], ...])` で置いた位置からの相対位置を指定します。全部の位置が空いているときだけ置け、どのブロックからでも GUI を開けて搬入・給電でき(`.ports(...)` で制限)、1つ壊すと全体が壊れます。モデルは北向きで作ります(正面から見て右のブロックは -X 側)。
- **GUI**: `.gui(g => g.size(幅, 高さ).background('mypack:textures/gui/lab.png').packSlots(x, y, 1行の数).moduleSlots(...).fuelSlot(...).inventory(...).move(部品, x, y).color(部品, 0xFF3FA0FF).hide(部品))`。ResearchLib 自身の機械は `ResearchLibEvents.modifyGui('research_lib:research_lab', g => ...)` で変えます。
- **GUI の部品**: 研究所 `title`・`help`・`card`・`research_title`・`research_bar`・`research_percent`・`no_selection`・`productivity_bar`・`energy_bar`・`fuel_bar`、研究台 `title`・`help`・`card`・`research_title`・`progress_bar`・`progress_percent`・`no_selection`・`qte_bar`・`qte_button`・`unsupported_band`。スロットを動かしても、ほかの部品は動きません。

`kubejs/server_scripts`(`/reload` で反映、指定した値だけ変わります):

```js
ResearchLibEvents.define(event => {
  event.lab('mypack:advanced_lab').moduleSlots(6)
  event.bench('research_lib:research_bench').packs(['research_lib:primitive_pack', 'research_lib:processed_pack'])
  event.sciencePack('mypack:alien_pack').tier(4)
  event.sciencePack('mypack:other_pack').item('othermod:thing').tier(2)
})
```

`kubejs/client_scripts`:

```js
ResearchLibEvents.drawGui('mypack:advanced_lab', event => {
  if (event.background) { event.cancel('productivity_bar'); return }
  event.fill(120, 4, 40, 8, 0xFF203040)
  event.fill(121, 5, Math.round(38 * event.progress), 6, 0xFF55FFFF)
})
ResearchLibEvents.guiTooltip('mypack:advanced_lab', event => {
  if (event.isHovering(120, 4, 40, 8)) event.add(Text.of(Math.round(event.progress * 100) + '%'))
})
```

GUI を開いている間は同じ値を Painter の変数(`$research_progress`・`$research_energy` など)としても使えます。データパックでは `research_bench` に `accepted_conversions` と `pack_slots`、`research_lab_tier` に `pack_slots` が書けます。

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

**サーバーとクライアントの両方**に入れてください。

## 導入方法

1. Forge を導入。
2. ResearchLib と WhoPutItThere を `mods` に入れる。
3. 研究ツリーを追加する。

## 既知の制限

- 機械は設置者の研究で判定します。個人別・チーム別の進捗では、設置者不明の機械(村のかまど、ディスペンサー設置など)はロックされたままです。置き直してください。
- 上の表にない Mod の機械には、「レシピが見つからなかった」ことを覚えておくものがあります。研究が終わったあと、そうした機械は中身が変わったとき(アイテムを足す・取り出す)に動き出します。

## 不具合の報告

このページのコメント欄でお知らせください。

## クレジット

- 開発: yuhhamu

## ライセンス

本MODは MIT ライセンスの下で公開されています。

Copyright (c) 2026 yuhhamu
