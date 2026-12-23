# 開発メモ

[README](../README.md)

- mod_id: `research_lib` / package: `com.yuhhamu.researchlib` / License: MIT
- 必須依存: WhoPutItThere(`libs/whoputitthere-0.1.0.jar` を compileOnly で参照)
- 任意連携: JEI 15.x、FTB Teams 2001.x、KubeJS 2001.x、AE2 15.x、ProbeJS 6.x/7.x(補完のみ)、Create 6.0.x、Farmer's Delight 1.3.x、Mekanism 10.4.x、Thermal Expansion 11.0.x、Immersive Engineering 10.2.x、Tinkers' Construct 3.11.x / 3.12.x、Botania 456、Ars Nouveau 4.12.x、Industrial Foregoing 3.5.x、Refined Storage 1.12.x、Mystical Agriculture 7.0.x、Extended Crafting 6.0.x、FastFurnace 8.0.x、FastSuite 5.0.x、Jade 11.x、EMI 1.1.x、FTB Quests 2001.x
- 設計書は非公開(Claude Project「MCMod開発」の `claude/ResearchLib-design.md`)。コード中の「§番号」はこの設計書の節。

## ビルド

Java 17、Gradle 8.14(`gradle build`)。次の jar は git に入れていないので、`libs/` に置いてからビルドする。

- `probejs-7.0.0-forge.jar`・`probejs-6.0.1-forge.jar`(GPLv3。Modrinth / CurseForge から取得)
- `create-1.20.1-6.0.8.jar`(Create の Mixin 用。Modrinth から取得)
- 各 Mod の Mixin 用(CurseForge / Modrinth から取得。ファイル名は build.gradle の `blank:` の行に合わせる)
  - `cofh_core-1.20.1-11.0.2.56.jar`、`thermal_core-1.20.1-11.0.6.24.jar`(thermal_foundation の jar 内 `META-INF/jarjar` から取り出す)、`thermal_expansion-1.20.1-11.0.1.29.jar`
  - `ImmersiveEngineering-1.20.1-10.2.0-183.jar`
  - `TConstruct-1.20.1-3.11.2.166.jar`、`Mantle-1.20.1-1.11.128.jar`
  - `Botania-1.20.1-456-FORGE.jar`
  - `ars_nouveau-1.20.1-4.12.7-all.jar`
  - `industrial-foregoing-1.20.1-3.5.28.jar`、`titanium-1.20.1-3.8.35.jar`
  - `refinedstorage-1.12.4.jar`
  - `Cucumber-1.20.1-7.0.16.jar`、`ExtendedCrafting-1.20.1-6.0.10.jar`
  - `FastFurnace-1.20.1-8.0.2.jar`、`FastSuite-1.20.1-5.0.1.jar`、`Jade-1.20.1-Forge-11.13.3.jar`、`emi-1.1.13+1.20.1+forge.jar`
  - `ftb-quests-forge-2001.4.8.jar`、`ftb-library-forge-2001.2.4.jar`、`ftb-teams-forge-2001.3.0.jar`
  - `irons_spellbooks-1.20.1-3.16.3.jar`

Mekanism・JEI・KubeJS などは build.gradle の Maven から取得する。

## 書式

研究ツリーとノードは KubeJS(`ResearchLibEvents.define`)かデータパックの JSON で書く。JSON の形は
`core/spec/NodeFormat` が公開形式 ⇔ 内部形式(コーデックが読む形)を変換する。レシピ・アイテムの指定は
KubeJS と同じ(`core/spec/RecipeFilter`・`ItemSpec`)。ProbeJS 用の型定義は `core/compat/probejs`。

## 他 Mod の機械のレシピロック

- 汎用: `core/compat/generic/GenericCraftGate`。ブロックエンティティの tick・プレイヤー操作・エンティティの tick の間だけ
  「だれの研究で判定するか」を持ち、`RecipeManager` の `getRecipeFor`・`getRecipesFor` がロック中のレシピを飛ばす。
  `getAllRecipesFor` は Mod がキャッシュすることが多いので、通常は絞らない(Create の組立ライン・手での適用の中だけ絞る)。
- 個別: 前回のレシピを覚える機械や、`RecipeManager` を通らない機械は Mixin で対応
  (`research_lib_<mod>.mixins.json`。`build.gradle` の `runs` の `-mixin.config` と `mixin { config }` の両方に足す)。
  compileOnly の依存が無い Mod を対象にする Mixin には `@Pseudo` を付ける。`@Shadow` には `remap = false` を書く
  (抜けると適用時に失敗し、ビルドでは分からない)。
- EMI は開発者向け設定 `show-recipe-decorators` が有効なときしか `EmiRecipeDecorator` を呼ばないので、
  `RecipeDisplay` への Mixin でロック表示を足している。
- 進捗がチーム・パーティー単位のとき、設置者のいない機械(コマンドで置いたもの)は解禁後もロックされる。
- 設置者は WhoPutItThere の `#whoputitthere:tracked` タグで記録する。組み込みデータパック `research_lib_modded_machines` が
  ほかの Mod のブロックエンティティ付きブロックをこのタグに足す。

## フォルダ

- `src/main` — 本体。公開用 jar に入るのはここだけ。
- `devpacks/` — jar に入れない研究ツリーのデータパック(バニラ進行ツリー・AE2 ツリー・検証用ツリー)。
  テストワールドの `datapacks/` にコピーして使う。詳しくは `devpacks/README.md`。
- `examples/kubejs/` — サイエンスパック・研究所・研究台を KubeJS で追加するひな型と、横2ブロックの「大きな研究台」の見本。
- `local-libs/` — コンパイル用の Rhino(KubeJS のスクリプトエンジン)。

公開用の説明文は `CURSEFORGE.md`、プロジェクトアイコンは `logo.png`(400x400、jar には `research_lib_logo.png` として同梱)。
