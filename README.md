# ResearchLib

Factorio-style research for Minecraft Forge 1.20.1: put science packs into a lab, finish research, unlock recipes, items and actions.

A **library**: no research tree is included. Add trees with datapacks, KubeJS or other mods.

- Download: [CurseForge](https://www.curseforge.com/minecraft/mc-mods/researchlib)
- Requires [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)
- Report issues: [GitHub Issues](https://github.com/yuhhamu/ResearchLib/issues) or the CurseForge comments

## Documentation

- [Writing a research tree](docs/trees.md) — KubeJS and datapacks, picking recipes, node reference
- [Science packs, labs and benches](docs/machines.md) — adding your own with KubeJS, GUI layout
- [Recipe locks](docs/recipe-locks.md) — supported mods, whose research counts, server config
- [Mod content locks](docs/mod-locks.md) — ids for upgrades and other mods' actions (Japanese)

## Supported mods

Recipe locks work in Minecraft's workstations, [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2), [Create](https://www.curseforge.com/minecraft/mc-mods/create), [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight), [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism), Thermal Series, Immersive Engineering, Tinkers' Construct, Botania, Ars Nouveau, Industrial Foregoing, Refined Storage, Mystical Agriculture, Extended Crafting, FastWorkbench, Polymorph, Tom's Simple Storage, Sophisticated Backpacks, Ender IO, PneumaticCraft: Repressurized, Powah, Integrated Dynamics and many other mods' machines. See [Recipe locks](docs/recipe-locks.md).

## Building

Java 17 and Gradle 8.14 (`gradle build`). Some optional integrations compile against jars that are not in this repository. Put them in `libs/` first:

- `probejs-7.0.0-forge.jar` and `probejs-6.0.1-forge.jar` ([ProbeJS](https://www.curseforge.com/minecraft/mc-mods/probejs))
- `create-1.20.1-6.0.8.jar` ([Create](https://modrinth.com/mod/create))

Folders: `src/main` (the mod), `examples/kubejs` (KubeJS examples), `devpacks` (test trees, not in the jar). Developer notes in Japanese: [docs/development.md](docs/development.md).

## License

[MIT](LICENSE). Developed with the help of Anthropic's AI assistant Claude.

---

# ResearchLib(日本語)

Minecraft Forge 1.20.1 に Factorio のような研究を追加します。サイエンスパックで研究し、レシピ・アイテム・行動を解禁します。

**ライブラリ**です。研究ツリーは同梱していません。データパック・KubeJS・他MODで追加します。

- ダウンロード: [CurseForge](https://www.curseforge.com/minecraft/mc-mods/researchlib)
- 前提MOD: [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)
- 不具合の報告: [GitHub Issues](https://github.com/yuhhamu/ResearchLib/issues) か CurseForge のコメント欄

## 説明書

- [研究ツリーの書き方](docs/trees.ja.md) — KubeJS とデータパック、レシピの指定、ノードの項目
- [サイエンスパック・研究所・研究台](docs/machines.ja.md) — KubeJS での追加、GUI の配置
- [レシピのロック](docs/recipe-locks.ja.md) — 対応している Mod、だれの研究で判定するか、サーバー設定
- [Mod 独自コンテンツのロック](docs/mod-locks.md) — アップグレードや Mod の操作をロックする ID

## 対応している Mod

Minecraft の作業台など、[Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2)、[Create](https://www.curseforge.com/minecraft/mc-mods/create)、[Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight)、[Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism)、Thermal Series、Immersive Engineering、Tinkers' Construct、Botania、Ars Nouveau、Industrial Foregoing、Refined Storage、Mystical Agriculture、Extended Crafting、FastWorkbench、Polymorph、Tom's Simple Storage、Sophisticated Backpacks、Ender IO、PneumaticCraft: Repressurized、Powah、Integrated Dynamics、ほかの多くの Mod の機械でレシピのロックが効きます。詳しくは[レシピのロック](docs/recipe-locks.ja.md)。

## ライセンス

[MIT](LICENSE)。開発には Anthropic の AI アシスタント「Claude」を活用しています。
