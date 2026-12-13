# 研究ツリーの書き方

[English](trees.md) | [README](../README.md)

## KubeJS(`kubejs/server_scripts`)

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

## データパック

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

## レシピ・アイテム・ブロックの指定(KubeJS と同じ書き方)

- **レシピ**: ID、正規表現(`'/_stairs$/'`)、またはフィルタ(`output`・`input`・`type`・`mod`・`id`・`group`・`not`・`or`・`and`)。オブジェクトはすべて一致、リストはどれか一致。`and: [...]` で条件を重ねられます(例: `{ and: [{ output: '#minecraft:planks' }, { not: { output: 'minecraft:oak_planks' } }] }`)。`{ type: '...' }` は機械1種類の全レシピ。
- **アイテム・ブロック**: `'minecraft:stone'`、`'#forge:ingots'`、`'@create'`、`'/_ore$/'`。

## ノードの項目

| KubeJS | JSON | |
|---|---|---|
| `.tree(id)` | `tree` | 所属するツリー |
| `.name(文字)` `.description(文字)` `.icon(アイテム)` | `name` `description` `icon` | 文字列か翻訳キー |
| `.requires(ID)` | `requires` | 前提 |
| `.cost(パック, 秒, 回数)` | `cost: { packs, seconds, times }` | パックは1回ごとに1組ずつ同時に使う |
| `.trigger(種類, 対象)` | `trigger: { type, item/block/entity/dimension }` | `craft_item` `pickup_item` `smelt_item` `mine_block` `place_block` `kill_entity` `enter_dimension` |
| `.levels({...})` | `levels` | レベル制・無限研究 |
| `.lockRecipes(...)` | `locks: { recipes }` | |
| `.lockItems(アイテム, 種類?)` | `locks: { items: ['ID', { item, kinds }] }` | 種類: `use`(右クリック)・`pickup`(拾う)・`equip`(防具・盾・Curios)・`tool`(攻撃・採掘)・`install`(機械や道具への取り付け)。省略時は `pickup` 以外すべて |
| `.lockBlocks(ブロック, 種類?)` | `locks: { blocks: ['ID', { block, kinds }] }` | 種類: `place`(置く)・`break`(壊す)・`use`(開く・操作)。省略時は `place` |
| `.hideFromJei()` | `locks: { hide_from_jei: true }` | ロック中のアイテム・ブロックを JEI から隠す |
| `.lockActions(ID)` | `locks: { actions }` | 例: `research_lib:elytra_flight` |
| `.lockBrewing(材料, 元, 結果)` | `locks: { brewing: [{ ingredient, input, output }] }` | |
| `.fireEvent(名前)` | `events` | `ResearchLibEvents.fireEvent` へ送る名前 |
| `.effect({...})` | `effects` | 例: `{ type: 'research_lib:attribute_bonus', ... }` |
| `.sort(n)` `.silent()` `.tags(一覧)` `.position(x, y)` | `sort` `silent` `tags` `position` | |

`install` の対象は、Mekanism のアップグレードとモジュール、Thermal の増幅器(機械とティンカーベンチ)、Industrial Foregoing のアドオン、Refined Storage のアップグレード、AE2 のカード、Immersive Engineering の工具アップグレードです。取り付け済みのものはそのまま使えます。

機械が置くブロック(Create のデプロイヤー・概略砲などの疑似プレイヤー)は、その機械を置いたプレイヤーの `place` ロックに従います。Immersive Engineering のマルチブロックのブロック(`immersiveengineering:coke_oven` など)に `place` ロックを掛けると、エンジニアのハンマーで組み立てられなくなります。

ツリー: `.name()` `.icon()` `.enabled(false)` `.dependencies(ID)` / `name` `icon` `enabled` `dependencies`。

イベント: `fireEvent`・`nodeUnlocked`・`nodeSelected`・`queueChanged`・`treeSelectionFinalized`。`ResearchLib` バインディングで解禁状況を確認できます。
