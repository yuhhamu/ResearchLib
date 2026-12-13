# Writing a research tree

[日本語](trees.ja.md) | [README](../README.md)

## KubeJS (`kubejs/server_scripts`)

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

## Datapack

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

## Picking recipes, items and blocks (KubeJS style)

- **Recipes**: an id, a regex (`'/_stairs$/'`), or a filter: `output`, `input`, `type`, `mod`, `id`, `group`, `not`, `or`, `and`. All keys in an object must match; a list matches any. `and: [...]` combines filters, e.g. `{ and: [{ output: '#minecraft:planks' }, { not: { output: 'minecraft:oak_planks' } }] }`. `{ type: '...' }` locks a whole machine.
- **Items and blocks**: `'minecraft:stone'`, `'#forge:ingots'`, `'@create'`, `'/_ore$/'`.

## Node reference

| KubeJS | JSON | |
|---|---|---|
| `.tree(id)` | `tree` | tree the node belongs to |
| `.name(text)` `.description(text)` `.icon(item)` | `name` `description` `icon` | text or translation key |
| `.requires(ids)` | `requires` | prerequisites |
| `.cost(packs, seconds, times)` | `cost: { packs, seconds, times }` | packs are used together, one set per cycle |
| `.trigger(type, target)` | `trigger: { type, item/block/entity/dimension }` | `craft_item` `pickup_item` `smelt_item` `mine_block` `place_block` `kill_entity` `enter_dimension` |
| `.levels({...})` | `levels` | levelled / infinite research |
| `.lockRecipes(...)` | `locks: { recipes }` | |
| `.lockItems(items, kinds?)` | `locks: { items: ['id', { item, kinds }] }` | kinds: `use` (right-click), `pickup`, `equip` (armor, shield, Curios), `tool` (attack, mining), `install` (into a machine or tool). Default: all but `pickup` |
| `.lockBlocks(blocks, kinds?)` | `locks: { blocks: ['id', { block, kinds }] }` | kinds: `place`, `break`, `use` (open, operate). Default: `place` |
| `.hideFromJei()` | `locks: { hide_from_jei: true }` | hide the locked items/blocks in JEI |
| `.lockActions(ids)` | `locks: { actions }` | e.g. `research_lib:elytra_flight` |
| `.lockBrewing(ingredient, input, output)` | `locks: { brewing: [{ ingredient, input, output }] }` | |
| `.fireEvent(names)` | `events` | names for `ResearchLibEvents.fireEvent` |
| `.effect({...})` | `effects` | e.g. `{ type: 'research_lib:attribute_bonus', ... }` |
| `.sort(n)` `.silent()` `.tags(list)` `.position(x, y)` | `sort` `silent` `tags` `position` | |

`install` covers Mekanism upgrades and modules, Thermal augments (machines and Tinker's Bench), Industrial Foregoing addons, Refined Storage upgrades, AE2 cards and Immersive Engineering tool upgrades. Items already installed keep working.

Blocks placed by machines (Create's Deployer and Schematicannon, other fake players) follow the `place` lock of the player who placed the machine. A `place` lock on an Immersive Engineering multiblock's block, such as `immersiveengineering:coke_oven`, stops forming it with the Engineer's Hammer.

Trees: `.name()` `.icon()` `.enabled(false)` `.dependencies(ids)` / `name` `icon` `enabled` `dependencies`.

Events: `fireEvent`, `nodeUnlocked`, `nodeSelected`, `queueChanged`, `treeSelectionFinalized`. The `ResearchLib` binding checks unlock state.
