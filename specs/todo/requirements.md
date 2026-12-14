# Todo 業務要件

## はじめに

この文書は Todo アプリの業務ルールを定める。利用者は Todo を作り、タイトルを変え、完了と未完了を切り替え、削除する。同じ Todo を複数のブラウザのタブで同時に操作できるので、あるタブの変更が別のタブの古い画面からの操作で上書きされないことを、このアプリが守る中心のルールとする。

読者は仕様を決める人と実装する人である。HTTP の形 (パス、JSON、ステータス) は設計契約で決まっており、この文書はその裏にある業務ルールを番号付きで書く。各ルールの検査方法は「置き場所」の列に書く。モデルと実装の対応は [../formal-binding.md](../formal-binding.md) にある。

利用者の認証、Todo の並べ替えや検索、期限の管理は対象外とする。

## 用語

| 用語 | 意味 |
|---|---|
| Todo | 利用者のやること 1 件。id、タイトル、状態、バージョン、作成日時、更新日時を持つ。 |
| 状態 | `OPEN` (未完了) か `DONE` (完了)。 |
| バージョン | Todo が受理した更新の回数。作成時は 0。 |
| クライアント | Todo を操作するブラウザのタブ 1 つ。 |
| 書き込み | タイトル変更、状態変更、削除のどれか。 |

## ユースケース

| ID | ユースケース | 正常時 | 拒否されるとき |
|---|---|---|---|
| UC-1 | 一覧を見る (`GET /api/todos`) | 200 と、id の昇順の一覧 | なし |
| UC-2 | 作る (`POST /api/todos`) | 201 と、作った Todo (状態 `OPEN`、バージョン 0) | 400 |
| UC-3 | タイトルを変える、状態を切り替える (`PATCH /api/todos/{id}`) | 200 と、更新後の Todo | 400、404、409 |
| UC-4 | 削除する (`DELETE /api/todos/{id}?version=N`) | 204 | 400、404、409 |
| UC-5 | 409 を受けたら一覧を読み直して、もう一度操作する | UC-3 か UC-4 の結果 | UC-3 か UC-4 と同じ |

UC-3 と UC-4 では、クライアントは一覧で最後に読んだバージョンを送る。

## 業務ルール

置き場所の列は次のどれかである。

- **不変条件。** `specs/tla/TodoSafe.cfg` の `INVARIANTS` に入り、TLC がすべての実行順で検査する。
- **時相性質。** `TodoSafe.cfg` の `PROPERTIES` に入る。
- **ガード。** モデルのアクションの中の判定で、実装では純粋関数か SQL の条件になる。
- **モデル外。** TLA+ では扱わない。理由を書き、単体テストかプロパティテストで確かめる。

| ID | ルール | 置き場所 | 実装 |
|---|---|---|---|
| TODO-R1 | タイトルは前後の空白を除いてから検証する。空白には全角スペースなど Unicode の空白を含める。除いた後のタイトルは 1 文字以上 100 文字以下で、ISO 制御文字 (改行やタブを含む) を含まない。文字数は Unicode のコードポイントで数えるので、絵文字も 1 文字になる。違反は 400 `TODO_TITLE_INVALID`。 | モデル外 (入力検証。1 件の入力だけで決まる) | `TodoTitle.parse` |
| TODO-R2 | 作った Todo は状態 `OPEN`、バージョン 0 で、作成日時と更新日時は同じ時刻になる。 | モデル外 (新しい id を作るので、ほかの書き込みと競合しない) | `Todo.create` |
| TODO-R3 | 状態は `OPEN` と `DONE` の 2 つで、`OPEN` から `DONE`、`DONE` から `OPEN` のどちらへも変えられる。 | モデル外 (遷移に条件がない。切り替えの競合は TodoSafe の `toggle` 操作として TODO-R4 で検査する) | `TodoStatus` |
| TODO-R4 | 書き込みには、クライアントが最後に読んだバージョンを付ける。保存されているバージョンと違えば 409 `TODO_VERSION_CONFLICT` で拒否する。古い内容を元にした上書きは受理しない。 | ガード `Decide` (Check) と `CasMatches` (Write)、不変条件 `NoLostUpdate` | `TodoWritePolicy.requireWritable`、`mapper/TodoMapper.xml` の `WHERE id = ? AND version = ?` |
| TODO-R5 | 受理した更新はバージョンを 1 増やす。バージョンは受理した更新の数と常に等しい。削除はバージョンを変えない。 | 不変条件 `VersionCountsAcceptedWrites` | `Todo.apply` |
| TODO-R6 | 拒否した書き込みは何も変えない。保存されている Todo は、作成時の内容に受理した書き込みだけを順に適用したものと等しい。 | 不変条件 `RejectedChangesNothing` | `TodoService.update`、`TodoService.delete` |
| TODO-R7 | 削除した Todo は戻らない。削除の後の書き込みは受理しない。 | 不変条件 `DeletedIsFinal` | `mapper/TodoMapper.xml` の `DELETE` |
| TODO-R8 | 存在しない id への書き込みは 404 `TODO_NOT_FOUND`。404 は Todo が本当にないときだけ返す。409 は送ったバージョンが本当に古いか、Todo が消えているときだけ返す。 | ガード `Decide`、不変条件 `RejectionIsGenuine` | `TodoWritePolicy.requireWritable` |
| TODO-R9 | 409 を受けたクライアントは一覧を読み直してから再試行できる。再試行を続けても必ず終わる。いつかは受理されるか、Todo が消えていると分かる。 | 時相性質 `Termination` | 再試行はフロントエンドと利用者が行う |
| TODO-R10 | 一覧は id の昇順で返す。 | モデル外 (読み取りだけで、共有状態を変えない) | `mapper/TodoMapper.xml` の `findAll` |
| TODO-R11 | リクエストの形式を検証する。PATCH の `version` は必須の整数で、`title` と `status` の少なくとも一方が必要。`status` は `OPEN` か `DONE`。DELETE の `version` は必須の整数。id は正の整数。本文は正しい JSON。違反は 400 `REQUEST_INVALID`。 | モデル外 (入力検証) | `UpdateTodoRequest`、`TodoChange`、`TodoId`、`core.error.GlobalExceptionHandler` |
| TODO-R12 | 日時はすべてアプリケーションの時計から取る。更新日時は受理した更新の時刻で、作成日時は変わらない。 | モデル外 (時刻はどの判定にも使わない) | `core.time.ClockConfig`、ArchUnit の `timeComesFromTheClock` |

## エラーカタログ

エラーは RFC 9457 の `application/problem+json` で返し、`code` に次のどれかが入る。表示文言は `backend/src/main/resources/messages.properties` にある。

| `code` | HTTP | 返すとき | 関係するルール |
|---|---|---|---|
| `TODO_NOT_FOUND` | 404 | 書き込み先の Todo がない | TODO-R7、TODO-R8 |
| `TODO_VERSION_CONFLICT` | 409 | 送ったバージョンが保存されているバージョンと違う | TODO-R4、TODO-R8 |
| `TODO_TITLE_INVALID` | 400 | タイトルが TODO-R1 を満たさない | TODO-R1 |
| `REQUEST_INVALID` | 400 | リクエストの形式が TODO-R11 を満たさない | TODO-R11 |

## 設計契約に書かれていなかったので決めたこと

- **空白の除き方。** Java の `String.strip()` と同じく Unicode の空白を除く。全角スペースだけのタイトルは空とみなして拒否する。
- **変更のない PATCH。** `title` も `status` もない PATCH は書き込みではないので、400 `REQUEST_INVALID` にする。バージョンも増やさない。
- **0 以下の id。** id は正の整数なので、`/api/todos/0` は 400 `REQUEST_INVALID` にする。`/api/todos/abc` も同じ。
- **負のバージョン。** 形式は正しいので 400 にはしない。どの Todo のバージョンとも一致しないので 409 `TODO_VERSION_CONFLICT` になる。
- **書き込みの途中で削除されたとき。** サーバが Todo を読んで受理と判定した後、書き込む前に別のクライアントが削除すると、書き込みは 409 になる (404 ではない)。読み直すと Todo は消えている。TODO-R8 はこの場合の 409 を許している。
