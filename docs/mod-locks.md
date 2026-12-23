# Mod 独自コンテンツのロック

[README](../README.md) / [レシピのロック](recipe-locks.ja.md)

レシピ・アイテム・ブロックのロックに加えて、対応 Mod の独自の操作や差し込みをロックできる。
どれも、研究ノードの `locks` に書いた時だけ効く。

- **操作**(詠唱する、持ち上げる、ワープするなど): `{"type":"research_lib:action","action":"<行動 ID>"}`
- **差す・付けるもの、段階、素材**: `research_lib:element` の `install` ロック。1つのアイテム ID を共有するものと段階は、仮想 ID を使う。

| 対象 | ID の一覧 |
|---|---|
| Storage Drawers、Functional Storage、Sophisticated Storage / Backpacks | [storage](mod-locks/storage.md) |
| Iron Furnaces、Mystical Agriculture、Mekanism、Ender IO、Industrial Foregoing | [machines](mod-locks/machines.md) |
| PneumaticCraft、Integrated Dynamics、Applied Energistics 2 | [tech](mod-locks/tech.md) |
| Iron's Spells 'n Spellbooks、Ars Nouveau | [magic](mod-locks/magic.md) |
| Apotheosis、Tinkers' Construct、Botania、Create、Create Enchantment Industry | [gear](mod-locks/gear.md) |
| Carry On、FTB Ultimine、Flux Networks、Cooking for Blockheads | [actions](mod-locks/actions.md) |
| Open Parties and Claims(保護・強制読み込みのロックと上限のボーナス) | [opac](mod-locks/opac.md) |
