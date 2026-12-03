# devpacks

公開用 jar に入れない研究ツリーのデータパック。2026-12-03(設計書 §94)に `src/main/resources` から移した
(ユーザー判断「全てのツリーをなくしてください」。ResearchLib はツリーを同梱しないライブラリとして公開する)。

- `research_lib_vanilla/`: `vanilla_progress`(バニラ進行、129 ノード、既定で有効)と
  `ae2_automation`(AE2 導入時、7 ノード)。
  - **このままでは序盤で詰む**: 作業台と木の道具が「原始的な道具」でロックされているが、
    研究台のレシピは作業台を使う 3x3、原始サイエンスパックの材料 `#forge:stone` はツルハシが無いと
    手に入らない。配布するなら序盤を直すこと。
- `research_lib_dev/`: `debug_test`(検証用 26 ノード)と `main`(ロック種類の見本 8 ノード)。どちらも既定で無効。

使うとき: テストワールドの `datapacks/` にフォルダごとコピーし、`/reload` する。既定で無効のツリーは
`/research tree enable <id>` で有効にする。表示名・説明の翻訳キーは jar 側の lang に残してある。
