# Open Parties and Claims

対象: Open Parties and Claims 0.34.1(Forge 1.20.1)。

## 行動ロック

| 行動 ID | 止めるもの |
| --- | --- |
| `openpartiesandclaims:claim` | チャンクの保護(コマンド・地図画面・API) |
| `openpartiesandclaims:forceload` | 新しい強制読み込み(同上) |

```json
"locks": { "actions": ["openpartiesandclaims:claim", "openpartiesandclaims:forceload"] }
```

- 保護の移譲(`/oclaims transfer`)は、受け取る側で `claim` がロック中なら始まりません。移す分に強制読み込みがあるときは `forceload` も見ます(管理者モードの移譲は対象外)。
- 解除(unclaim / unforceload)は止めません。すでにある保護と強制読み込みもそのままです。
- OPAC の管理者モード(claims admin mode)で行う操作と、サーバー所有の保護は対象外です。
- 判定するのは保護の持ち主の研究です。パーティー所有の保護では、パーティーの持ち主になります。

## 上限のボーナス(解放効果)

```json
"effects": [ { "type": "research_lib:claim_bonus", "claims": 10, "forceloads": 2 } ]
```

- OPAC の上限(設定・権限・運営が入れたボーナス)に上乗せします。`claims` と `forceloads` は片方だけでも書けます。
- レベル付きの研究では「値 × 完了したレベル」です。
- 解放した複数の研究のボーナスは合計します。進捗を共有するパーティーやチームでは、メンバー1人ひとりの上限が増えます。
- 何も保存しません。研究を取り消すか Mod を外すと元に戻ります。
- KubeJS: `.effect({ type: 'research_lib:claim_bonus', claims: 10, forceloads: 2 })`
- 研究画面の解放一覧には出ません(他の解放効果と同じです)。ゲーム内エディタでは編集できず、保存してもそのまま残ります。

## オフラインのプレイヤー

上限は持ち主の UUID から研究を引くので、オフラインでも効きます。オフライン中に研究が完了・取り消しになった分は、
OPAC が次に強制読み込みを計算し直すとき(その人のログインなど)に反映されます。

サーバー再起動の直後は、オフラインの人の強制読み込みは本人がログインするまで有効になりません(OPAC 0.34.1 自体の挙動で、ResearchLib が無くても同じです)。
