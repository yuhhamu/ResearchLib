# 機械系Modのロック(Iron Furnaces / Mystical Agriculture / Mekanism / Ender IO / Industrial Foregoing)

install ロックは `element` ロックで `"kinds": ["install"]` を指定する(`kinds` を省略した場合も install が含まれる)。

## Iron Furnaces
- Augment はアイテム ID ごとに install ロックする: `ironfurnaces:augment_blasting` `augment_smoking` `augment_speed` `augment_fuel` `augment_factory` `augment_generator`
  - かまどの GUI の Augment 枠と、設置済みかまどへの右クリックの両方を止める。
- Upgrade Kit(`ironfurnaces:upgrade_iron` など)は次のどれかで止まる: Kit の install ロック、Kit の use ロック、できあがるかまどの place ロック。

## Mystical Agriculture
- Augment はアイテム ID ごとに install ロックする(例 `mysticalagriculture:flight_i_augment`)。Tinkering Table の Augment 枠に入れられなくなる。
- すでに装備に付いている Augment は効き続ける。取り外しはできる。

## Mekanism
- 1個目: モジュールのアイテム ID の install ロック(例 `mekanism:module_radiation_shielding_unit`)。
- 2個目以降: 仮想 ID `<モジュールのアイテムID>/<段階>`(例 `mekanism:module_radiation_shielding_unit/2`)。
  `/N` をロックすると N 個目以降を差せない。
- Modification Station への投入は操作したプレイヤー、取り付けの進行は Station を置いた人の研究で判定する。
  置いた人が解禁していても、未解禁の別の人は投入できない。

## Ender IO
- コンデンサーはアイテム ID ごとに install ロックする: `enderio:basic_capacitor` `double_layer_capacitor` `octadic_capacitor` `loot_capacitor`
  - 機械のコンデンサー枠だけを止める。素材として使う・別の枠に入れるのは止めない。
  - `loot_capacitor` は能力が NBT 違いでも ID は1つ。
- 行動 `enderio:warp`: Staff of Travelling(短距離ワープとアンカーへの移動)、Travel Anchor 間の移動と昇降。
- 行動 `enderio:glide`: Glider Wing の滑空。ロック中は落下ダメージも通常どおり。

## Industrial Foregoing(Infinity 系の道具)
- 仮想 ID `<アイテムID>/<段階>` の install ロック。段階は `common` `uncommon` `rare` `epic` `legendary` `artifact`。
  例 `industrialforegoing:infinity_drill/epic`
- アイテム ID: `infinity_drill` `infinity_saw` `infinity_hammer` `infinity_trident` `infinity_launcher` `infinity_backpack` `infinity_nuke`
- ロックした段階とそれより上の段階は、道具がその段階として扱われない(範囲・性能・バックパックの容量)。
  蓄えたエネルギーは減らず、研究を終えると自動で本来の段階に戻る。
- 判定は道具を持っている人の研究(インベントリ・装備・Curios を 0.25 秒ごとに確認し、上限をアイテムの NBT に書く)。
  チェストや機械の中では、最後に持っていた人の上限が残る。
- ロック中は、ツールチップの蓄電量の表示も上限の手前の値になる。
