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
| [Create](https://www.curseforge.com/minecraft/mc-mods/create) | Millstone, Crushing Wheels, Mechanical Press, Mechanical Mixer and Basin, Mechanical Saw, Encased Fan (washing, haunting, smoking, blasting), Deployer, Spout, Item Drain, Mechanical Crafter, Sequenced Assembly, Sandpaper, applying items by hand, contraptions |
| [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) | Cooking Pot, Cutting Board, Skillet (placed and in hand), Stove |
| [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism) | Every recipe machine and factory, Formulaic Assemblicator, QIO crafting, Robit |

Machines start as soon as the research is done, without touching their inputs, and stop at the next recipe once the research is revoked.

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
| `enable_generic_machine_lock` | `true` | Create, Farmer's Delight, Mekanism and other mods |
| `generic_lock_excluded_mods` | `[]` | mod IDs to leave alone, e.g. `["create"]` |

Blocks in the block tag `research_lib:generic_lock_exempt` are left alone too.
