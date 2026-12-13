# ResearchLib (Forge 1.20.1)

Factorio 型の研究(テクノロジーツリー+サイエンスパック)を Minecraft に追加するライブラリMOD。
研究ツリーは同梱しない。データパック・KubeJS・他MODで定義する。

- mod_id: `research_lib` / package: `com.yuhhamu.researchlib` / License: MIT
- 必須依存: [WhoPutItThere](https://www.curseforge.com/minecraft/mc-mods/whoputitthere)(`libs/whoputitthere-0.1.0.jar` を compileOnly で参照)
- 任意連携: JEI 15.x、FTB Teams 2001.x、KubeJS 2001.x、AE2 15.x、ProbeJS 6.x/7.x(補完のみ)
- 対応予定: Mekanism(機械と QIO のレシピロック、設計書 §12.8・§16.1 項目4、実装保留中)。対応 Mod の一覧は `CURSEFORGE.md` の「Supported mods」
- 設計書: Claude Project「MCMod開発」の `claude/ResearchLib-design.md`

## 書式

研究ツリーとノードは KubeJS(`ResearchLibEvents.define`)かデータパックの JSON で書く。JSON の形は
`core/spec/NodeFormat` が公開形式 ⇔ 内部形式(コーデックが読む形)を変換する。レシピ・アイテムの指定は
KubeJS と同じ(`core/spec/RecipeFilter`・`ItemSpec`)。詳しくは `CURSEFORGE.md` の「Writing a tree」と設計書 §96。
ProbeJS 用の型定義は `core/compat/probejs`(設計書 §97)。コンパイルには `libs/probejs-7.0.0-forge.jar` と
`libs/probejs-6.0.1-forge.jar` が必要(GPLv3 のため git には入れない。Modrinth / CurseForge から取得して置く)。

## フォルダ

- `src/main` — 本体。公開用 jar に入るのはここだけ。
- `devpacks/` — jar に入れない研究ツリーのデータパック(バニラ進行ツリー・AE2 ツリー・検証用ツリー)。
  テストワールドの `datapacks/` にコピーして使う。詳しくは `devpacks/README.md`。
- `libs/` — コンパイル用の jar。WhoPutItThere と、Create の石臼の Mixin 用に `create-1.20.1-6.0.8.jar`(git には入れない。Modrinth から取得して置く)。
- `examples/kubejs/` — サイエンスパック・研究所・研究台を KubeJS で追加するひな型と、横2ブロックの「大きな研究台」の見本
  (モデル・テクスチャ付き)。Modpack の `kubejs/` にそのままコピーして使える(設計書 §105)。

公開用の説明文は `CURSEFORGE.md`、プロジェクトアイコンは `logo.png`(400x400、jar には
`research_lib_logo.png` として同梱)。
