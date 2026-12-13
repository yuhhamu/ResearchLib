# Science packs, labs and benches (KubeJS)

[日本語](machines.ja.md) | [README](../README.md)

A copy-ready example with models and textures is in [`examples/kubejs`](../examples/kubejs).

## Registering (`kubejs/startup_scripts`)

Needs a restart.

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

## Changing them (`kubejs/server_scripts`)

Applied on `/reload`. Only the values you set change.

```js
ResearchLibEvents.define(event => {
  event.lab('mypack:advanced_lab').moduleSlots(6)
  event.bench('research_lib:research_bench').packs(['research_lib:primitive_pack', 'research_lib:processed_pack'])
  event.sciencePack('mypack:alien_pack').tier(4)
  event.sciencePack('mypack:other_pack').item('othermod:thing').tier(2)
})
```

## Drawing on the GUI (`kubejs/client_scripts`)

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
