# Changelog

このプロジェクトの変更点は [Keep a Changelog](https://keepachangelog.com/ja/1.0.0/) 形式で記録し、[Semantic Versioning](https://semver.org/lang/ja/) に従う。

## [Unreleased]

### Added

- Locks for mods' own content: upgrades, augments, modules, capacitors, gems, materials, tiers, spells, glyphs, drone programs, operators and actions such as warping, carrying, vein mining, train driving and chunk claiming. See [the list of ids](docs/mod-locks.md) (Japanese).
- Unlock effect `research_lib:claim_bonus` adds Open Parties and Claims claim and forceload limit.
- Jade shows that a block or machine is locked by research, and which research unlocks it (vanilla furnaces, campfires, brewing stands and many modded machines).
- EMI marks locked recipes, with a button that opens the research, with or without JEI.
- Recipe locks work in Apotheosis, Cooking for Blockheads, ExtendedAE, Flux Networks, Functional Storage, Iron Furnaces, Iron's Spells 'n Spellbooks, Occultism, Rechiseled, Sophisticated Storage and Storage Drawers. Things without a recipe id (gem cutting, scroll forge, alchemist cauldron, arcane anvil, Flux Dust) are locked with the ids in the recipe lock guide.
- With Carry On, a block with a `place` lock cannot be picked up. Right-click actions of FTB Ultimine follow locks. The `equip` lock covers Accessories slots.
- With Open Parties and Claims (and no FTB Teams team), a party shares its research. In an existing world, players in a party start from the party's progress, not the server-wide one.
- FTB Quests: a "Research Unlocked" task and an "Unlock Research" reward.
- A `place` lock on an Immersive Engineering multiblock's block, such as `immersiveengineering:coke_oven`, stops forming it with the Engineer's Hammer.
- Recipe locks work in FastWorkbench, Polymorph, Tom's Simple Storage (Crafting Terminal), Sophisticated Backpacks (crafting, compacting and smelting upgrades), Ender IO (including the Alloy Smelter's furnace mode), PneumaticCraft: Repressurized (machines, Heat Frames, drones and explosion crafting), Powah (Energizing Orb) and Integrated Dynamics (Squeezer and Drying Basin). Machines start as soon as the research is done, without touching their inputs.

### Fixed

- With FastSuite installed, other mods' machines and menus could use locked recipes of recipe types with 100 or more recipes.
- With FastFurnace installed, a furnace could stay idle after the research was done.
- The AE2 Molecular Assembler could craft a locked recipe from a pattern put into it by hand.
- Picking up a block with Carry On counted as mining it for unlock triggers.
- Tinkers' Construct's Part Builder, Tinker Station and Modifier Worktable no longer show the result of a locked recipe. The result appears as soon as the research is done, without putting the items in again.
- With per-player or team progress, brewing locks now follow the research of the player who placed the brewing stand. Before, they never lifted. Brewing stands placed before this update need to be placed again.
- A locked crafting result can no longer be taken from any crafting grid, including other mods' grids, even when it is still shown (for example, after the research was undone).
- In some mods, such as PneumaticCraft, a locked recipe could stay unavailable to everyone until `/reload`, even after the research was done.

---

- Mod 独自の内容をロックできるようにしました。アップグレード、オーグメント、モジュール、コンデンサー、ジェム、素材、段階、呪文、グリフ、ドローンのプログラム部品、演算子、ワープ・持ち上げ・一括採掘・列車の運転・チャンクの保護などの操作が対象です。ID は[一覧](docs/mod-locks.md)にあります。
- 解放効果 `research_lib:claim_bonus` で、Open Parties and Claims の保護と強制読み込みの上限を増やせます。
- Jade で、研究でロックされているブロックや止まっている機械(バニラのかまど系・焚き火・醸造台と、多くの Mod の機械)に、解禁する研究が表示されるようになりました。
- EMI に対応しました。ロック中のレシピに印と研究を開くボタンが出ます。JEI がなくても使えます。
- Apotheosis、Cooking for Blockheads、ExtendedAE、Flux Networks、Functional Storage、Iron Furnaces、Iron's Spells 'n Spellbooks、Occultism、Rechiseled、Sophisticated Storage、Storage Drawers でレシピのロックが効くようになりました。レシピ ID の無いもの(宝石の加工、巻物の鍛造台、錬金術師の大釜、秘術の金床、Flux Dust)は、レシピのロックの説明にある ID でロックします。
- Carry On で、`place` ロック中のブロックを持ち上げられなくなりました。FTB Ultimine の右クリック操作もロックに従います。`equip` ロックが Accessories の枠にも効きます。
- Open Parties and Claims を入れていて FTB Teams のチームが無いとき、パーティーで研究を共有します。既存のワールドでは、パーティーに入っているプレイヤーはサーバー全体の進捗ではなくパーティーの進捗から始まります。
- FTB Quests にタスク「研究の完了」と報酬「研究の解禁」を追加しました。
- Immersive Engineering のマルチブロックのブロック(`immersiveengineering:coke_oven` など)に `place` ロックを掛けると、エンジニアのハンマーで組み立てられなくなりました。
- FastWorkbench、Polymorph、Tom's Simple Storage(クラフト端末)、Sophisticated Backpacks(クラフト・圧縮・かまど系のアップグレード)、Ender IO(合金炉のかまどモードを含む)、PneumaticCraft: Repressurized(機械、ヒートフレーム、ドローン、爆発クラフト)、Powah(エナジャイジングオーブ)、Integrated Dynamics(圧搾機、乾燥槽)でレシピのロックが効くようになりました。研究が終わると、中身を触らなくても機械が動き出します。
- FastSuite を入れていると、レシピが100件以上ある種類では、他の Mod の機械やメニューでロック中のレシピが使えることがありました。
- FastFurnace を入れていると、研究が終わってもかまどが動かないままになることがありました。
- AE2 の分子組立機に手でパターンを入れると、ロック中のレシピを作れることがありました。
- Carry On でブロックを持ち上げると、解禁条件の「掘った」に数えられていました。
- Tinkers' Construct の部品作成台・ティンカー台・モディファイア作業台で、ロック中のレシピの完成品が表示されなくなりました。研究が終わると、材料を入れ直さなくても完成品が表示されます。
- 個人別・チーム別の進捗で、醸造のロックが醸造台を置いたプレイヤーの研究に従うようになりました。以前は解禁しても解けませんでした。この更新より前に置いた醸造台は、置き直してください。
- どのクラフト欄でも(ほかの Mod のものを含む)、ロック中の完成品を取り出せなくなりました。研究を取り消した後などで、完成品が表示されたままのときも同じです。
- PneumaticCraft などの一部の Mod で、ロック中のレシピが研究後も `/reload` するまで全員使えなくなることがありました。

## [0.3.0] - 2026-12-13

### Added

- Science packs, research labs and research benches can be added with KubeJS startup scripts (`research_lib:science_pack`, `research_lib:lab`, `research_lib:bench`), with their own textures or models. Labs and benches can be bigger than one block, like a bed: any of their blocks opens the GUI, and breaking one breaks the whole machine.
- A research bench can take several science packs, so research that needs more than one pack can be done by hand.
- Labs and benches can have generic pack slots that take any pack the machine accepts.
- Server scripts can change labs, benches and science packs (`event.lab`, `event.bench`, `event.sciencePack`), and the change applies on `/reload`.
- The lab and bench GUIs can be rearranged and given a background image, and client scripts can draw on them or add hover text.
- Recipe locks work in Create, Farmer's Delight, Mekanism, Thermal Series, Immersive Engineering, Tinkers' Construct, Botania, Ars Nouveau, Industrial Foregoing, Refined Storage, Mystical Agriculture and Extended Crafting (including Ars Nouveau's Scribe's Table and Tinkers' Construct's Part Builder, Tinker Station and Modifier Worktable), and in many other mods' machines. Machines start as soon as the research is done, without touching their inputs. Opt out per mod with `generic_lock_excluded_mods` in the server config.
- A new item lock kind, `install`, keeps upgrades, augments, modules and cards out of machines and tools until the research is done (Mekanism, Thermal Series, Industrial Foregoing, Refined Storage, AE2, Immersive Engineering). Ones already installed keep working.
- The `equip` lock also covers Curios slots.
- The guides moved to GitHub: https://github.com/yuhhamu/ResearchLib

### Changed

- `.lockItems` without kinds now also locks `install`. Existing scripts that lock an upgrade, augment, module or card this way now also keep it out of machines and tools.
- Blocks placed by machines, such as Create's Deployer, follow the `place` lock of the player who placed the machine.
- The research bench's red warning now appears when the bench does not take a pack the research needs. Before, it appeared whenever a research needed more than one pack.

---

- KubeJS の startup スクリプトでサイエンスパック・研究所・研究台を追加できるようになりました(`research_lib:science_pack`・`research_lib:lab`・`research_lib:bench`)。テクスチャやモデルは自由に用意できます。研究所・研究台はベッドのように2ブロック以上にもでき、どのブロックからでも GUI を開け、1つ壊すと全体が壊れます。
- 研究台で複数のサイエンスパックを受け付けられるようになり、複数のパックが必要な研究も手で進められるようになりました。
- 研究所・研究台に、受け付けるパックならどれでも入る汎用スロットを作れるようになりました。
- server スクリプトで研究所・研究台・サイエンスパックを変えられるようになりました(`event.lab`・`event.bench`・`event.sciencePack`)。`/reload` で反映されます。
- 研究所・研究台の GUI の配置を変えたり背景画像を付けたりでき、client スクリプトから描き足したりホバーの説明を足したりできるようになりました。
- Create・Farmer's Delight・Mekanism・Thermal Series・Immersive Engineering・Tinkers' Construct・Botania・Ars Nouveau・Industrial Foregoing・Refined Storage・Mystical Agriculture・Extended Crafting(Ars Nouveau のスクライブテーブル、Tinkers' Construct の部品作成台・ティンカー台・モディファイア作業台を含む)と、ほかの多くの Mod の機械でレシピのロックが効くようになりました。研究が終わると、中身を触らなくても機械が動き出します。Mod 単位で外すにはサーバー設定の `generic_lock_excluded_mods` を使います。
- アイテムロックに新しい種類 `install` を追加しました。研究が終わるまで、アップグレード・増幅器・モジュール・カードを機械や道具に取り付けられません(Mekanism・Thermal Series・Industrial Foregoing・Refined Storage・AE2・Immersive Engineering)。取り付け済みのものはそのまま使えます。
- `equip` のロックが Curios のスロットにも効くようになりました。
- 説明書を GitHub に移しました: https://github.com/yuhhamu/ResearchLib
- 種類を指定しない `.lockItems` で `install` もロックするようになりました。既存のスクリプトでアップグレード・増幅器・モジュール・カードをこの書き方でロックしている場合、機械や道具への取り付けもできなくなります。
- Create のデプロイヤーなど、機械が置くブロックは、その機械を置いたプレイヤーの `place` ロックに従うようになりました。
- 研究台の赤い警告は、その研究台が研究に必要なパックを受け付けないときに出るようになりました。以前は、複数のパックが必要な研究ならいつも出ていました。

## [0.2.3] - 2026-12-11

### Added

- Item and block locks can name what they stop. Items: `use` (right-click), `pickup`, `equip` (armor, shield) and `tool` (attacking and mining with it). Blocks: `place`, `break` and `use` (opening or operating it). KubeJS: `.lockItems('minecraft:elytra', ['equip'])`, `.lockBlocks('minecraft:chest', 'use')`; datapacks: `{ "item": "...", "kinds": [...] }`.
- Recipe filters take `and: [...]` to combine filters.

### Fixed

- The in-game editor offers all 41 built-in actions. Before, it listed only 5, plus the actions other nodes already used.

### Changed

- An item lock without kinds no longer stops picking the item up. It stops using, equipping, and attacking or mining with it. A block lock without kinds still stops placing only.

---

- アイテムとブロックのロックで、止める動作を選べるようになりました。アイテム: `use`(右クリックで使う)・`pickup`(拾う)・`equip`(防具・盾として装備)・`tool`(攻撃・採掘に使う)。ブロック: `place`(置く)・`break`(壊す)・`use`(開く・操作する)。KubeJS は `.lockItems('minecraft:elytra', ['equip'])`・`.lockBlocks('minecraft:chest', 'use')`、データパックは `{ "item": "...", "kinds": [...] }`。
- レシピのフィルタで `and: [...]` を使って条件を重ねられるようになりました。
- ゲーム内エディタの行動の選択肢に、組み込みの41種類がすべて出るようになりました。以前は5種類と、ほかのノードで使っている行動しか出ませんでした。
- 種類を指定しないアイテムのロックは、拾うのを止めなくなりました。使う・装備する・攻撃や採掘に使うのを止めます。種類を指定しないブロックのロックは、今までどおり置くのだけを止めます。

## [0.2.2] - 2026-12-11

### Added

- `config/research_lib-common.toml` can turn off ResearchLib's own recipes (`disable_default_recipes`) or its own items (`disable_default_items`). With the items off, they are hidden from the creative tab and JEI, their recipes are removed, and the Research Bench and Research Lab cannot be placed, opened or run.

### Changed

- The Primitive Science Pack now takes cobblestone. Before, it took stone (`#forge:stone`), which does not include cobblestone, so you needed stone, granite, diorite or andesite.

---

- `config/research_lib-common.toml` で ResearchLib のレシピ(`disable_default_recipes`)やアイテム(`disable_default_items`)を無効にできるようになりました。アイテムを無効にすると、クリエイティブタブと JEI から消え、レシピもなくなり、研究台と研究所は置くことも開くことも動かすこともできなくなります。
- 原始サイエンスパックの材料を丸石にしました。以前は石の類(`#forge:stone`)で丸石が含まれず、石・花崗岩・閃緑岩・安山岩が必要でした。

## [0.2.1] - 2026-12-09

### Fixed

- The Primitive Science Pack can now be crafted. Its recipe takes any log (`#minecraft:logs`); before, it asked for a log tag that does not exist, so no log was accepted.

---

- 原始サイエンスパックのレシピが作れるようになりました。原木は `#minecraft:logs` のどれでも使えます。以前は存在しない原木のタグを指定していたため、どの原木も受け付けませんでした。

## [0.2.0] - 2026-12-07

### Changed

- KubeJS `ResearchLib.getNodeProgress(player, nodeId)` and `ResearchLib.getCurrentResearchProgress(player)` now return the science-pack cycles finished on the current level. Before, they always returned 0 for science-pack research. The currency argument is gone.

### Removed

- The old currency cost (`currency_cost` and `research_currency`). Research costs science packs only. An old file that still has the field loads with a warning and the field is ignored.

---

- KubeJS の `ResearchLib.getNodeProgress(player, nodeId)` と `ResearchLib.getCurrentResearchProgress(player)` が、今のレベルで終えたサイエンスパックのサイクル数を返すようになりました。以前はサイエンスパック式の研究では常に 0 でした。通貨の引数はなくなりました。
- 旧方式の通貨コスト(`currency_cost` と `research_currency`)を廃止しました。研究のコストはサイエンスパックだけです。この項目が残っている古いファイルは警告を出して読み込まれ、その項目は無視されます。

## [0.1.1] - 2026-12-04

### Fixed

- With FTB Teams installed, each team now has its own research progress. Before, everyone shared one server-wide progress.

---

- FTB Teams を入れたとき、チームごとに研究の進捗が分かれるようになりました。以前は全員がサーバー全体で同じ進捗を共有していました。

## [0.1.0] - 2026-12-03

### Added

- First Beta release for Forge 1.20.1.
- Research Tree screen, Research Bench (with timing bonus), Research Lab (FE or redstone fuel, speed/productivity/efficiency modules) and 5 science packs.
- Research trees can be written in a KubeJS server script (`ResearchLibEvents.define`) or as datapack JSON, with the same names. Recipes, items and blocks are picked the KubeJS way (recipe filters such as `{ output: '#minecraft:beds' }`, `#tags`, `@mod`, regexes).
- Science pack costs, triggers, and levelled/infinite research.
- Locks for recipes (crafting table, furnaces, stonecutter, smithing table, brewing stand), machine recipe types, items and blocks, and 41 built-in actions.
- In-game editor for operators, tree selection at world creation, and `/research` admin commands.
- KubeJS `ResearchLibEvents.fireEvent('name', event => ...)` runs a script when a research completes; the editor can set the event names.
- Optional support for JEI, FTB Teams, KubeJS and AE2.
- Brewing locks use the research of the player who placed the brewing stand, can name the result potion, and take item selectors (`#tag`, `@mod`).
- AE2: autocrafting jobs are refused if any recipe in the plan is locked, for terminal and automated requests alike. The Crafting Terminal, Inscriber, Charger, Entropy Manipulator and in-water crafting follow the locks too.
- ProbeJS (6.x / 7.x) typings: autocompletion for selectors, recipe filters, action ids, packs, trees and nodes in `ResearchLibEvents.define`, with method descriptions.
- Requires [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere).
- No research tree is included. Add one with a datapack, KubeJS or another mod.

---

- Forge 1.20.1 向けの最初の Beta 版です。
- 研究ツリー画面、研究台(タイミングボーナス付き)、研究所(FE またはレッドストーン燃料、速度・生産力・効率モジュール)、サイエンスパック5種。
- 研究ツリーは KubeJS のサーバースクリプト(`ResearchLibEvents.define`)でも、データパックの JSON でも同じ名前で書けます。レシピ・アイテム・ブロックは KubeJS と同じ書き方で指定します(`{ output: '#minecraft:beds' }` のようなレシピフィルタ、`#タグ`、`@MOD`、正規表現)。
- サイエンスパックのコスト、トリガー、レベル制・無限研究。
- レシピ(作業台・かまど類・石切台・鍛冶台・醸造台)、機械のレシピの種類、アイテムとブロック、組み込みの41種類の行動のロック。
- OP 向けのゲーム内エディタ、ワールド作成時のツリー選択、管理者コマンド `/research`。
- KubeJS の `ResearchLibEvents.fireEvent('名前', event => ...)` で、研究完了時にスクリプトを動かせます。イベント名はエディタで設定できます。
- 醸造のロックは醸造台を設置したプレイヤーの研究で判定し、結果のポーションも指定でき、材料に `#タグ`・`@MOD` も使えます。
- AE2: 自動クラフトの計画にロック中のレシピが1つでもあれば、端末からでも自動要求でも開始しません。クラフト端末・インスクライバー・チャージャー・エントロピー操作器・水中クラフトもロックに従います。
- ProbeJS(6.x / 7.x)の型定義: `ResearchLibEvents.define` で指定・レシピフィルタ・行動ID・パック・ツリー・ノードが補完され、メソッドの説明も表示されます。
- JEI・FTB Teams・KubeJS・AE2 との任意連携。
- 前提MOD: [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)。
- 研究ツリーは同梱していません。データパック・KubeJS・他のMODで追加してください。
