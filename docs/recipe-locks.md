# Recipe locks

[日本語](recipe-locks.ja.md) | [README](../README.md)

A locked recipe cannot be made until its research is done.

## Whose research counts

- **Crafting by hand** (a workstation's GUI, right-clicking, an item in hand): the player doing it.
- **Machines**: the player who placed the machine, as recorded by [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere).
- **Moving machines and helpers** (Create contraptions, Mekanism's Robit): their owner when the mod records one.
- **No known placer or owner**: with server-wide progress (the default), the server's research. With per-player or team progress, locked recipes stay locked; place the machine again.

## Supported mods

| Mod | Where locks work |
|---|---|
| Minecraft | Crafting table and inventory grid, furnace, blast furnace, smoker, campfire (off by default), smithing table, stonecutter, brewing stand |
| [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2) | Autocrafting (every recipe in the plan), Crafting Terminal, Inscriber, Charger, Entropy Manipulator, in-world transforms |
| [Ars Nouveau](https://www.curseforge.com/minecraft/mc-mods/ars-nouveau) | Imbuement Chamber, Enchanting Apparatus, Scribe's Table (glyphs) |
| [Botania](https://www.curseforge.com/minecraft/mc-mods/botania) | Mana Pool, Petal Apothecary, Runic Altar, Botanical Brewery, Pure Daisy, Alfheim Portal, Terrestrial Agglomeration Plate |
| [Create](https://www.curseforge.com/minecraft/mc-mods/create) | Millstone, Crushing Wheels, Mechanical Press, Mechanical Mixer and Basin, Mechanical Saw, Encased Fan (washing, haunting, smoking, blasting), Deployer, Spout, Item Drain, Mechanical Crafter, Sequenced Assembly, Sandpaper, applying items by hand, contraptions |
| [Ender IO](https://www.curseforge.com/minecraft/mc-mods/ender-io) | Recipe machines, including the Alloy Smelter's furnace mode |
| [Extended Crafting](https://www.curseforge.com/minecraft/mc-mods/extended-crafting) | Crafting tables and Auto Crafting Tables, Ender Crafter, Flux Crafter, Crafting Core, Quantum Compressor |
| [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) | Cooking Pot, Cutting Board, Skillet (placed and in hand), Stove |
| [FastWorkbench](https://www.curseforge.com/minecraft/mc-mods/fastworkbench) | Crafting table and inventory grid |
| [Immersive Engineering](https://www.curseforge.com/minecraft/mc-mods/immersive-engineering) | Coke Oven, Blast Furnace (both), Alloy Kiln, Crusher, Metal Press, Arc Furnace, Mixer, Squeezer, Fermenter, Refinery, Bottling Machine, Sawmill, Garden Cloche |
| [Industrial Foregoing](https://www.curseforge.com/minecraft/mc-mods/industrial-foregoing) | Dissolution Chamber, Fluid Extractor, Resourceful Furnace |
| [Integrated Dynamics](https://www.curseforge.com/minecraft/mc-mods/integrated-dynamics) | Squeezer, Drying Basin and their mechanical versions |
| [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism) | Every recipe machine and factory, Formulaic Assemblicator, QIO crafting, Robit |
| [Mystical Agriculture](https://www.curseforge.com/minecraft/mc-mods/mystical-agriculture) | Seed Reprocessor, Infusion Altar, Awakening Altar, Soul Extractor, Soulium Spawner |
| [PneumaticCraft: Repressurized](https://www.curseforge.com/minecraft/mc-mods/pneumaticcraft-repressurized) | Pressure Chamber, Thermopneumatic Processing Plant, Refinery, Fluid Mixer, Assembly, Heat Frame, drones, explosion crafting |
| [Polymorph](https://www.curseforge.com/minecraft/mc-mods/polymorph) | Recipe choice (locked recipes cannot be chosen) |
| [Powah](https://www.curseforge.com/minecraft/mc-mods/powah-rearchitected) | Energizing Orb |
| [Refined Storage](https://www.curseforge.com/minecraft/mc-mods/refined-storage) | Crafting Grid, autocrafting (a locked step waits for the research) |
| [Sophisticated Backpacks](https://www.curseforge.com/minecraft/mc-mods/sophisticated-backpacks) | Crafting, compacting and smelting upgrades |
| [Thermal Series](https://www.curseforge.com/minecraft/mc-mods/thermal-expansion) | Every recipe machine (Redstone Furnace, Pulverizer, Sawmill, Induction Smelter, Phytogenic Insolator, Centrifugal Separator, Multiservo Press, Magma Crucible, Blast Chiller, Fractionating Still, Pyrolyzer, Fluid Encapsulator, Alchemical Imbuer, Crystallizer, Sequential Fabricator) |
| [Tinkers' Construct](https://www.curseforge.com/minecraft/mc-mods/tinkers-construct) | Melter and Smeltery/Foundry melting, Casting Table and Basin, Alloyer and Smeltery/Foundry alloying, Part Builder, Tinker Station, Modifier Worktable |
| [Tom's Simple Storage](https://www.curseforge.com/minecraft/mc-mods/toms-storage) | Crafting Terminal |

Machines start as soon as the research is done, without touching their inputs, and stop at the next recipe once the research is revoked (some also stop the one in progress).

In any crafting grid, including other mods' grids, a locked result cannot be taken, even if it is still shown.

Explosion crafting follows the player who lit the explosive. Other explosions, such as creepers, count as having no known owner.

In Botania's Petal Apothecary, a seed thrown in while the recipe is locked is not taken in; it is used once the research is done.

## Other mods

Machines that look up recipes the standard way follow locks too. Some of them remember their last recipe and start only after their inputs change, once the research is done.

## Server config

`serverconfig/research_lib-server.toml`, section `[crafting_lock]`:

| Key | Default | |
|---|---|---|
| `enable_vanilla_crafting_table_lock` | `true` | crafting table and inventory grid |
| `enable_vanilla_furnace_family_lock` | `true` | furnace, blast furnace, smoker |
| `enable_vanilla_campfire_lock` | `false` | campfire |
| `enable_vanilla_stonecutter_lock` | `true` | stonecutter |
| `enable_vanilla_smithing_table_lock` | `true` | smithing table |
| `enable_ae2_crafting_terminal_lock` | `true` | AE2 |
| `enable_brewing_lock` | `true` | brewing stand |
| `enable_generic_machine_lock` | `true` | the mods above except Minecraft and AE2, and other mods |
| `generic_lock_excluded_mods` | `[]` | mod IDs to leave alone, e.g. `["create"]` |

Blocks in the block tag `research_lib:generic_lock_exempt` are left alone too.
