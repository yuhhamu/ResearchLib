# 行動ロック: Carry On / FTB Ultimine / Flux Networks / Cooking for Blockheads

書き方はどれも `{"type":"research_lib:action","action":"<id>"}`。

## Carry On
| 行動 ID | 止まる操作 |
|---|---|
| `carryon:carry_block` | ブロックを持ち上げる |
| `carryon:carry_mob` | プレイヤー以外のエンティティを持ち上げる |
| `carryon:carry_player` | プレイヤーを持ち上げる |
| `<namespace>:carry/<path>` | 指定した種類のエンティティを持ち上げる(例 `minecraft:carry/villager`) |

- ブロックの種類ごとの指定は、今ある place / break の要素ロックを使う。
- 種類ごとの ID の表示名は、パック側の lang に `gui.research_lib.action_name.<namespace>.carry/<path>` を足す(無ければ ID がそのまま出る)。

## FTB Ultimine
| 行動 ID | 止まる操作 |
|---|---|
| `ftbultimine:ultimine_break` | 一括採掘 |
| `ftbultimine:ultimine_rightclick` | 皮剥ぎ・道・耕地・収穫の一括操作 |
| `ftbultimine:shape/<形状id>` | その形状での一括採掘と一括操作 |

- 形状 ID: `shapeless`, `small_tunnel`, `small_square`, `large_tunnel`, `mining_tunnel`, `escape_tunnel`。
- ロック中は一括にならず、狙った1ブロックだけを普通に壊す・使う。選択範囲の枠表示は残る。

## Flux Networks
| 行動 ID | 止まるもの | 判定する人 |
|---|---|---|
| `fluxnetworks:create_network` | ネットワークの作成 | 作成する人 |
| `fluxnetworks:chunk_loading` | チャンク読み込みの ON。ON 済みのものは約1秒で OFF になる | 装置の設置者と、ネットワークの所有者 |
| `fluxnetworks:wireless_charging` | 無線充電(ON 済みのものも数秒で止まる) | コントローラーの設置者、ネットワークの所有者、充電される人 |

- どれか1人でもロック中なら止まる。
- 解禁しても、OFF にされたチャンク読み込みは自動では戻らない。

## Cooking for Blockheads
| 行動 ID | 止まる操作 |
|---|---|
| `cookingforblockheads:compress_cow` | 金床を牛に落として Cow in a Jar を作る |

- 金床には持ち主がないので、Milk Jar の設置者で判定する。ロック中は Cow in a Jar にならず、牛が金床のダメージを受けるだけ。
- Milk Jar は WhoPutItThere の記録対象に加えた。この版より前に置いた Milk Jar は設置者が不明になり、全員共有でない限りロック扱い(置き直せば記録される)。
