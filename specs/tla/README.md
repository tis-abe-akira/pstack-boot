# TLA+ モデル

Todo の楽観ロック (TODO-R4 から TODO-R9) を PlusCal で書いたモデルと、TLC で検査した結果を置く。ルールの出典は [../todo/requirements.md](../todo/requirements.md)、実装との対応は [../formal-binding.md](../formal-binding.md) にある。

| ファイル | 内容 |
|---|---|
| `TodoSafe.tla`, `TodoSafe.cfg` | 実装どおりのモデル。違反がないことを TLC が全状態で確かめる。 |
| `TodoBug.tla`, `TodoBug.cfg` | `TodoSafe` から version の比較だけを取り除いたモデル。TLC が `NoLostUpdate` の違反を見つける。 |
| `run-tlc.sh` | tla2tools v1.8.0 を `.cache/` に取得し、PlusCal を変換してから TLC を実行する。 |
| `expect-violation.sh` | バグモデルのゲート。指定した不変条件の違反 (終了コード 12) を確かめる。 |
| `red-check.mjs` | 不変条件ごとに、守っている箇所を 1 か所壊したコピーを TLC にかけ、その不変条件が赤になることを確かめる。 |

## モデルの中身

1 件の Todo を 3 つのクライアント (`c1`、`c2`、`c3`) が同時に操作する。各クライアントは次の順に進む。

1. `Read`。一覧を読み、タイトル変更、状態の切り替え、削除のどれかを選んでリクエストを作る。Todo が消えていれば終わる。
2. `Check`。サーバが Todo を読み (`findById`)、純粋関数 `Decide` で受理か 404 か 409 かを決める。受理なら書き込む値を `Apply` で計算する。
3. `Write`。CAS の `UPDATE` か `DELETE` を 1 文実行する。`Check` の後にほかの書き込みが入っていれば 0 行になり、409 を返す。
4. `Finish`。409 を受けたクライアントは `Read` からやり直す。

`Check` の `SELECT` は行ロックを取らないので、`Check` と `Write` の間にほかのクライアントの書き込みが入れる。TLC はその割り込みをすべての順番で試す。

不変条件と時相性質は次のとおり。

| 名前 | ルール | 内容 |
|---|---|---|
| `TypeOK` | | 変数の型 |
| `NoLostUpdate` | TODO-R4 | i 番目に受理された書き込みは、バージョン i - 1 の内容から計算されている |
| `VersionCountsAcceptedWrites` | TODO-R5 | バージョンは、受理された削除以外の書き込みの数と等しい |
| `RejectedChangesNothing` | TODO-R6 | 保存されている行は、初期の行に受理された書き込みだけを順に適用したものと等しい |
| `DeletedIsFinal` | TODO-R7 | 削除が受理されたら、それが最後の受理であり、行は消えている |
| `RejectionIsGenuine` | TODO-R8 | 404 は行がないときだけ、409 はバージョンが古いか行がないときだけ |
| `Termination` | TODO-R9 | 再試行を続けても、すべてのクライアントがいつか終わる |

## 実行

```sh
mise run tlc:safe        # TodoSafe: 違反なし (終了コード 0)
mise run tlc:bug         # TodoBug: NoLostUpdate 違反 (TLC の終了コード 12 を確かめて 0 で終わる)
mise run tlc:red-check   # 全不変条件の赤確認
```

`run-tlc.sh` は実行のたびに PlusCal を変換し直して `.tla` の `BEGIN TRANSLATION` から `END TRANSLATION` までを書き換える。PlusCal を変えたら、変換後の `.tla` もコミットする。CI は `git diff --exit-code -- specs/tla/` で確かめる。

## 検査結果 (2026-12-15、tla2tools v1.8.0、8 ワーカー)

| モデル | 結果 | 生成した状態 | 異なる状態 | 深さ |
|---|---|---|---|---|
| `TodoSafe` | 違反なし (終了コード 0)、`Termination` も成立 | 33,940 | 13,513 | 15 |
| `TodoBug` | `NoLostUpdate` 違反 (終了コード 12) | 1,682 | 1,047 | 7 |

`TodoBug` の状態数は TLC が反例を見つけて止まった時点の数で、ワーカーの並列実行によって実行ごとに変わる (別の実行では 1,203 と 748)。反例はどの実行でも 7 状態である。`c1` と `c2` がバージョン 0 を読み、両方の `Check` が受理し、`c1` がタイトルを `c1` にしてバージョン 1 を書いた後、`c2` が古い行から計算した値で上書きする。`c1` の変更が消え、バージョンは 1 のままになる。

## 赤確認 (formalize-spec の手順 6.2)

`mise run tlc:red-check` の結果。各行は、`TodoSafe.tla` のコピーに 1 か所の変更を入れ、その不変条件か時相性質だけを検査したものである。状態数は違反を見つけた時点の数で、実行ごとに変わる。

| 対象 | 入れた変更 | 結果 | 生成した状態 / 異なる状態 |
|---|---|---|---|
| `NoLostUpdate` | `CasMatches` から version の比較を外す (`UPDATE ... WHERE id = ?`) | 赤 (終了コード 12) | 1,529 / 946 |
| `VersionCountsAcceptedWrites` | `Apply` のタイトル変更でバージョンを増やさない | 赤 (終了コード 12) | 308 / 203 |
| `DeletedIsFinal` | `CasMatches` から `r.exists` を外す (論理削除のフラグを `WHERE` に入れ忘れた状態) | 赤 (終了コード 12) | 2,209 / 1,422 |
| `RejectedChangesNothing` | CAS が失敗しても計算済みの行を保存する | 赤 (終了コード 12) | 1,424 / 881 |
| `RejectionIsGenuine` | `Decide` が受理せず常に 409 を返す | 赤 (終了コード 12) | 33 / 33 |
| `Termination` | 公平性を外す (`--fair algorithm` を `--algorithm` にする) | 赤 (終了コード 13) | 33,940 / 13,513 |

もう 1 つ確かめたことがある。`Decide` から version の比較を外し、CAS は残したモデルでは、すべての不変条件が成り立った (40,222 / 15,997 状態)。更新の消失を防いでいるのは `Write` の `WHERE version = ?` だけで、`Check` の比較は 404 と 409 を早く返すためのものである。実装でも CAS を外してはいけない。

## 検査の範囲

モデルは Todo 1 件とクライアント 3 つに限っている。クライアントを増やしても、競合の形 (同じバージョンを読んだ 2 つの書き込み) は変わらない。行が複数あっても、書き込みは行ごとに独立しているので、1 行のモデルで足りる。作成 (TODO-R2) は新しい id を使うので、モデルに入れていない。
