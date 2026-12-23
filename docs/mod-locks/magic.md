# 魔法系 Mod のロック

## Iron's Spells 'n Spellbooks

行動ロック。呪文か系統のどちらかがロックされていれば止まる。

| 行動 ID | 例 |
|---|---|
| `<呪文のnamespace>:spell/<path>` | `irons_spellbooks:spell/firebolt` |
| `<系統のnamespace>:school/<path>` | `irons_spellbooks:school/fire` |

```json
{ "type": "research_lib:action", "action": "irons_spellbooks:school/fire" }
```

- 詠唱: 呪文書(キー操作・クイックキャスト)、巻物、杖、呪文を込めた武器・装備。プレイヤーの詠唱だけを止め、モブは止めない。
- 書き込み: Inscription Table、秘術の金床(巻物の呪文を装備・呪文書に込める、巻物どうしの合成)。
- 巻物の鍛造台は従来どおりレシピロック `irons_spellbooks:scroll_forge/<呪文>`。
- すでに呪文書や装備に入っている呪文は残るが、詠唱できない。

## Ars Nouveau

グリフのアイテム ID の `use` 要素ロックが、そのグリフを含む呪文の詠唱も止める。

```json
{ "type": "research_lib:element", "items": [ { "item": "ars_nouveau:glyph_break", "kinds": ["use"] } ] }
```

- KubeJS では `.lockItems('ars_nouveau:glyph_break', ['use'])`。
- 呪文書などの道具、呪文を込めた弓・クロスボウ、ルーン、呪文タレット。タレットは設置者、ルーンは置いた人の研究で判定する。モブは止めない。
- 弓・クロスボウとタレットの飛翔体は、撃てるが着弾時の効果が出ない(マナや Source は消費される)。
- Annotated Codex で写すときは、上の `use` ロックに加え、スクライブテーブルのグリフのレシピロックにも従う。
  ロック中のグリフは覚えない。覚えるものが 1 つも無ければ本は消費されない。
