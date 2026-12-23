# PneumaticCraft / Integrated Dynamics / Applied Energistics 2 のロック

## PneumaticCraft: アップグレードを差す(install)

アップグレードの実アイテム ID を要素ロックに書きます。段階つきのものは段階ごとに別アイテムです
(`pneumaticcraft:jet_boots_upgrade_1` 〜 `_5`、`pneumaticcraft:jumping_upgrade_1` 〜 `_4`)。

```json
{"type": "research_lib:element", "items": [{"item": "pneumaticcraft:speed_upgrade", "kinds": ["install"]}]}
```

対象は、機械のアップグレード枠と、Charging Station のアップグレード画面(空気圧アーマー・ドローン・道具)です。
手で差すときはそのプレイヤー、自動で入るときは機械の設置者で判定します。差し済みのものはそのまま使えます。

## PneumaticCraft: ドローンのプログラム部品

仮想 ID は `<namespace>:progwidget/<部品名>` です。

```json
{"type": "research_lib:element", "items": [{"item": "pneumaticcraft:progwidget/dig", "kinds": ["install"]}]}
```

部品名: `comment` `start` `area` `text` `item_filter` `item_assign` `liquid_filter` `coordinate`
`coordinate_operator` `entity_attack` `dig` `harvest` `place` `block_right_click` `entity_right_click`
`pickup_item` `drop_item` `void_item` `void_liquid` `inventory_export` `inventory_import` `liquid_export`
`liquid_import` `entity_export` `entity_import` `rf_import` `rf_export` `goto` `teleport` `emit_redstone`
`label` `jump` `jump_sub` `wait` `rename` `suicide` `external_program` `crafting` `standby` `logistics`
`for_each_coordinate` `for_each_item` `edit_sign` `computer_control` と、`condition_*` / `drone_condition_*`。

- Programmer: ロック中の部品を含むプログラムは、ドローンなどへ書き込めません(画面上で組むことと取り込みはできます)。
- ドローン: 持ち主が解禁していない部品を含むプログラムは、丸ごと動きません(他人が書いたドローンも同じ)。
- Programmable Controller: 設置者で判定します。External Program で読み込むプログラムも同じ判定です。
- 収穫ドローンなどの単機能ドローンと Amadrone は対象外です(単機能ドローンはアイテムのロックで止めてください)。
- ComputerCraft から直接出す命令は部品ごとには止まりません。`computer_control` をロックしてください。

## Integrated Dynamics: ロジックプログラマーの演算子

仮想 ID は `<namespace>:operator/<分類>_<名前>` です。言語キー `operator.integrateddynamics.<分類>.<名前>` に
対応します(例: `integrateddynamics:operator/arithmetic_addition`、`integrateddynamics:operator/logical_and`)。

例外は parse と cast の11個で、演算子自体の名前がそのまま ID になります。

- parse: `integrateddynamics:operator/operator.integrateddynamics.parse.valuetype.integrateddynamics.<型>`
  (型は `boolean` `integer` `long` `double` `nbt`)
- cast: `integrateddynamics:operator/operator.integrateddynamics.castintegrateddynamics_<元>__integrateddynamics_<先>`
  (元と先は `integer` `long` `double` の異なる2つ。例: `..._integer__integrateddynamics_long`)

```json
{"type": "research_lib:element", "items": [{"item": "integrateddynamics:operator/arithmetic_addition", "kinds": ["install"]}]}
```

据え置き型と携帯型のロジックプログラマーで、演算子を適用したカードと、演算子を値として書いたカード
(リスト内を含む)を作れなくなります。作成済みのカード(他人が作ったもの、クラフトでの複製、
Materializer の出力)は使えます。

## Applied Energistics 2: P2P トンネルの種類の切り替え(行動)

行動 ID は、切り替え先のトンネルのアイテム ID を使った `<namespace>:p2p_attune/<アイテム名>` です。

```json
{"type": "research_lib:action", "action": "ae2:p2p_attune/fluid_p2p_tunnel"}
```

`me_p2p_tunnel` `redstone_p2p_tunnel` `item_p2p_tunnel` `fluid_p2p_tunnel` `fe_p2p_tunnel` `light_p2p_tunnel`
(アドオンのトンネルも同じ形)。アイテムを持っての右クリックと、メモリーカードでの貼り付けの両方を止めます。
トンネルのアイテム自体の設置は、アイテムやブロックのロックで止めてください。

## ExtendedAE

アップグレード枠は AE2 の枠をそのまま使うので、AE2 のカードの install ロックがそのまま効きます。
