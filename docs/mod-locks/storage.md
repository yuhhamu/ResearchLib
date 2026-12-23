# 収納系 Mod のアップグレードのロック

確認した版: Storage Drawers 12.15.1、Functional Storage 1.2.14、Sophisticated Storage 1.5.32、
Sophisticated Backpacks 3.26.27(Sophisticated Core 1.5.47)。

アップグレードはアイテム 1 個が 1 種類なので、仮想 ID はありません。実アイテム ID に `install` をかけます。

```js
locks: { items: [{ item: 'storagedrawers:void_upgrade', kinds: ['install'] }] }
```

取り付け済みのアップグレードはそのまま使えます。

## 止まる操作

| Mod | 止まる操作 |
|---|---|
| Storage Drawers | 画面での差し込み(クリック・シフトクリック・ドラッグ・数字キー)、差してあるものとの入れ替え、手持ちでの右クリック、作業台で引き出しアイテムにアップグレードを足すレシピ |
| Functional Storage | 画面での差し込み、手持ちでの右クリック(上位への差し替えを含む) |
| Sophisticated Storage / Backpacks | 画面での差し込みと入れ替え、手持ちでの右クリック、スタックアップグレードの変換アイテムでの引き上げ |

ロック中のアップグレードを手に持って収納 Mod のブロックを右クリックすると、操作全体を取り消します
(画面を開くには別の物を持つか素手にします)。

## 段階

- Sophisticated Storage の Tier Upgrade は `install` でも `use` でも止まります。設置済みの収納、
  コントローラーからの一括適用、トロッコやボートの収納が対象です。
  `use` ロックだけではコントローラーの一括適用がすり抜けていたため、ここで塞いでいます。
- バックパックの階級はクラフトで上げるので、レシピロックかアイテムロックを使います。手で当てる段階アイテムはありません。
- スタックアップグレードの変換アイテムは、変換先の段階か変換アイテム自体の `install` ロックで止まります。

## Storage Drawers の鍵

鍵は引き出し・コントローラーの右クリック処理の中や、引き出しを置くとき(左手に持つ)にも働くため、
従来のアイテム使用ロックだけではすり抜けました。`use` ロックをかけると次も止まります。

- 鍵、または Drawer Puller を持って Storage Drawers のブロックを右クリックする操作(コントローラーを含む)
- 鍵束(keyring)が今持っている鍵がロック中のときの操作
- 左手に鍵を持って引き出しを置いたときの適用(引き出しは置けて、鍵だけ効きません)

## ID

`install` をかける ID(名前空間ごと)。

- `storagedrawers:` `obsidian_storage_upgrade` `copper_storage_upgrade` `iron_storage_upgrade` `gold_storage_upgrade`
  `emerald_storage_upgrade` `diamond_storage_upgrade` `netherite_storage_upgrade` `creative_storage_upgrade`
  `creative_vending_upgrade` `one_stack_upgrade` `void_upgrade` `conversion_upgrade` `redstone_upgrade`
  `min_redstone_upgrade` `max_redstone_upgrade` `fill_level_upgrade` `balance_fill_upgrade` `illumination_upgrade`
  `portability_upgrade` `hopper_upgrade` `magnet_upgrade`(`_2` `_3`) `push_upgrade`(`_2` `_3`)
  `pull_upgrade`(`_2` `_3`) `remote_upgrade` `remote_group_upgrade`
- `functionalstorage:` `copper_upgrade` `gold_upgrade` `diamond_upgrade` `netherite_upgrade` `iron_downgrade`
  `max_storage_upgrade` `creative_vending_upgrade` `collector_upgrade` `puller_upgrade` `pusher_upgrade`
  `void_upgrade` `redstone_upgrade`
- `sophisticatedstorage:` / `sophisticatedbackpacks:` 各 Mod の `*_upgrade`、`stack_upgrade_*`、
  `stack_downgrade_*`。Sophisticated Storage の Tier Upgrade は `basic_tier_upgrade`、`basic_to_iron_tier_upgrade` など。

## 止まらないもの

- 自動クラフト(プレイヤーのいない作業台)で引き出しにアップグレードを足すこと。
  `storagedrawers` の追加レシピもレシピロックしてください。
- ロック前に取り付けたもの、アップグレードを付けたまま持ち運んだ引き出し・バックパック。
- クリエイティブのアイテム配置や、コマンドでの NBT 書き換え。
