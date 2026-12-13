# サイエンスパック・研究所・研究台(KubeJS)

[English](machines.md) | [README](../README.md)

モデル・テクスチャ付きでそのままコピーできる見本は [`examples/kubejs`](../examples/kubejs) にあります。

## 登録(`kubejs/startup_scripts`)

反映は再起動です。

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

## 変更(`kubejs/server_scripts`)

`/reload` で反映され、指定した値だけ変わります。

```js
ResearchLibEvents.define(event => {
  event.lab('mypack:advanced_lab').moduleSlots(6)
  event.bench('research_lib:research_bench').packs(['research_lib:primitive_pack', 'research_lib:processed_pack'])
  event.sciencePack('mypack:alien_pack').tier(4)
  event.sciencePack('mypack:other_pack').item('othermod:thing').tier(2)
})
```

## GUI への描き足し(`kubejs/client_scripts`)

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
