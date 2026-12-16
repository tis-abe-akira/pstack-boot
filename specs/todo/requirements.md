# Todo 業務要件

## 1. はじめに

### 1.1 業務と、ルールがある理由

Todo アプリは、利用者がやることを一覧にして、追加し、直し、完了にし、消すための小さな業務である。扱うデータは Todo だけで、同じ Todo を複数のタブや端末から開ける。次の場面が、ルールの出発点になる。

ある朝、利用者の田中さんがブラウザのタブを 2 つ開き、どちらにも同じ「牛乳を買う」という Todo を出しています。

| 時刻 | タブ A | タブ B | Todo の中身 |
|---|---|---|---|
| 9:00 | 一覧を読む (version 0) | 一覧を読む (version 0) | 牛乳を買う / 未完了 / version 0 |
| 9:01 | 題名を「牛乳と卵を買う」に直す | | 牛乳と卵を買う / 未完了 / **version 1** |
| 9:02 | | 「完了」にする (読んだ version は 0) | |

9:02 のタブ B の操作を、そのまま受け付けるとどうなるか。タブ B は題名が「牛乳を買う」だった時点の Todo を土台に「完了」の Todo を作るので、9:01 に直した題名が黙って消えてしまう。誰にも知らされないまま変更が 1 つなくなる。これを lost update という。

そこで Todo に version を持たせる。変更と削除のリクエストには「自分が最後に読んだ version」を添えてもらい、それが最新の version と同じときだけ受け付ける。9:02 のタブ B の version は 0、最新は 1 で食い違うので、タブ B は断られる。タブ B は「ほかの操作で Todo が変わっています」と知らされ、一覧を読み直してから、最新の version で操作し直す。

```mermaid
sequenceDiagram
	participant A as タブ A
	participant S as サーバ
	participant B as タブ B
	A->>S: 題名を変える (読んだ version 0)
	S-->>A: 200 (version 1)
	B->>S: 完了にする (読んだ version 0)
	S-->>B: 409 TODO_VERSION_CONFLICT
	B->>S: 一覧を読み直す
	S-->>B: 牛乳と卵を買う (version 1)
	B->>S: 完了にする (読んだ version 1)
	S-->>B: 200 (version 2)
```

2 つのリクエストが本当に同時に届く場合もある。サーバは「いまの Todo を読む」と「書き込む」を別々の手順で行うので、その間に別のリクエストが書き込むことがある。それでも、片方の変更が黙って消えないこと (TODO-R6) が、この文書でいちばん大事なルールである。ほかのルールは、それを支えるか、入力の形を決めるためにある。

### 1.2 この文書で決めること

- Todo に対して利用者ができる操作と、それぞれの成功と拒否。
- 操作を受け付ける条件、拒否したときのエラー、受け付けたあとの Todo の値。
- 同時に操作が来たときに守る性質。

### 1.3 読む人と関連文書

- 業務ルールを決める人は、この文書だけを読む。
- モデルを書く人は、「置き場所」が「モデル」のルールを `specs/tla/` で検査する (手順は `.claude/skills/formalize-spec/SKILL.md`)。
- 実装する人は、`.claude/skills/implement-from-spec/SKILL.md` に従う。
- 仕様の流れと置き場所の判定基準は `specs/README.md`。

### 1.4 この文書の範囲外

- 利用者の認証と、Todo の持ち主の区別 (全員が同じ一覧を見る)。
- 一覧のページ分けと検索。
- 画面の見た目 (`frontend/` が決める)。

## 2. 用語

| 用語 | 意味 |
|---|---|
| Todo | やることを 1 件表す記録。id、title、status、version、createdAt、updatedAt を持つ。 |
| title | Todo の題名。 |
| status | `OPEN` (未完了) か `DONE` (完了)。 |
| version | その Todo が受け付けた変更の回数。0 から始まる。 |
| 変更 | 受け付けた PATCH。title を変える、または status を変える。 |
| 読んだ version | 利用者の画面が最後に読み込んだ Todo の version。変更と削除のリクエストに添える。 |
| 競合 | 読んだ version が、Todo の最新の version と違うこと。 |
| 削除済み | 削除を受け付けた Todo。一覧に出ず、以後どの操作も `TODO_NOT_FOUND` になる。 |
| 完了済み | status が `DONE` の Todo。title は変えられない (TODO-R15)。status を `OPEN` に戻せば、また変えられる。 |

## 3. ユースケース

### UC-1 一覧を見る

`GET /api/todos`。

- 成功: 200。削除済みでない Todo をすべて id の昇順で返す。1 件もなければ空の配列。
- 拒否: なし。

### UC-2 追加する

`POST /api/todos` 本文 `{ "title": "..." }`。

- 成功: 201。status が `OPEN`、version が 0 の新しい Todo を返す。
- 拒否: title が条件を満たさない (400 `TODO_TITLE_INVALID`)。本文の形が正しくない (400 `REQUEST_INVALID`)。
- 例: `{ "title": "  牛乳を買う " }` を送ると、title が `牛乳を買う` (前後の空白を除いた値) の Todo が返る。`{ "title": "   " }` は 400 `TODO_TITLE_INVALID`、`{}` は 400 `REQUEST_INVALID`。

### UC-3 タイトルを変える

`PATCH /api/todos/{id}` 本文 `{ "version": n, "title": "..." }`。

- 成功: 200。title を新しい値にし、version を 1 増やした Todo を返す。
- 拒否: 本文または id の形が正しくない (400 `REQUEST_INVALID`)。title が条件を満たさない (400 `TODO_TITLE_INVALID`)。Todo がない (404 `TODO_NOT_FOUND`)。競合 (409 `TODO_VERSION_CONFLICT`)。Todo が完了済み (`DONE`) (409 `TODO_ALREADY_DONE`)。
- 例: 完了にした Todo の題名は直せない。直したいときは、先に status を `OPEN` に戻す (UC-4)。

### UC-4 完了にする、未完了に戻す

`PATCH /api/todos/{id}` 本文 `{ "version": n, "status": "DONE" }` (または `"OPEN"`)。

- 成功: 200。status を新しい値にし、version を 1 増やした Todo を返す。
- 拒否: UC-3 のうち title に関するものを除いた 3 つ (`REQUEST_INVALID`、`TODO_NOT_FOUND`、`TODO_VERSION_CONFLICT`)。完了済みでも、status の変更は受け付ける (`DONE` を `OPEN` に戻せる)。
- 例: version 1 の Todo に `{ "version": 1, "status": "DONE" }` を送ると、status が `DONE`、version が 2 の Todo が返る。同じ操作をもう一度 `{ "version": 1, ... }` で送ると、version は 2 に進んでいるので 409 になる。

### UC-5 削除する

`DELETE /api/todos/{id}?version=n`。

- 成功: 204。Todo は削除済みになる。
- 拒否: id または version の形が正しくない (400 `REQUEST_INVALID`)。Todo がない (404 `TODO_NOT_FOUND`)。競合 (409 `TODO_VERSION_CONFLICT`)。
- 例: 削除は version を増やさない。version 1 の Todo は `?version=1` で削除できる。削除したあとの同じリクエストは 404 になる。

## 4. 業務ルール

置き場所の意味は `specs/README.md` による。「モデル」は `specs/tla/` のモデルで検査するもの、「モデル外」は理由を添えて単体テストとプロパティテストで確かめるもの。

| ID | ルール | 置き場所 | 実装 |
|---|---|---|---|
| TODO-R1 | title は、前後の空白を除いた (Java の `String.strip()` と同じ) 結果が 1〜100 文字 (code point) で、制御文字 (Unicode の Cc) を含まない。満たさなければ `TODO_TITLE_INVALID` で断る。追加と title の変更の両方に適用する。保存する値は、空白を除いたあとの title。 | モデル外 (入力検証: 1 件の入力だけで合否が決まる) | `TodoTitle.of`、`TodoTitleInvalidException` |
| TODO-R2 | リクエストの形は次のとおり。違えば `REQUEST_INVALID` で断る。id は 1 以上の整数。version は 0 以上の整数。PATCH の本文は `version` と、`title` か `status` のちょうど 1 つを持つ。status は `OPEN` か `DONE`。DELETE は `version` を持つ。 | モデル外 (入力検証) | `TodoController` (`requireVersion`、`toChange`)、`CreateTodoRequest`、`UpdateTodoRequest`、`TodoId`、`GlobalExceptionHandler` |
| TODO-R3 | 追加した Todo は、status が `OPEN`、version が 0、createdAt と updatedAt が追加した時刻になる。id は 1 から順に新しく付け、過去に付けた id を再び使わない。 | モデル外 (新しい id は既存の Todo と衝突しない) | `TodoService.create`、`TodoMapper.nextId`、`TodoMapper.insert` |
| TODO-R4 | 変更と削除は、Todo がなければ (存在しない id も、削除済みも) `TODO_NOT_FOUND` で断る。このとき version は比べない。 | モデル (ガード `Decide`) | `TodoWritePolicy.decide` (`NOT_FOUND`)。`TodoService.update` と `delete` が `TodoNotFoundException` にする |
| TODO-R5 | 変更と削除は、読んだ version が最新の version と違えば `TODO_VERSION_CONFLICT` で断る。 | モデル (ガード `Decide`) | `TodoWritePolicy.decide` (`CONFLICT`)。`TodoVersionConflictException` |
| TODO-R6 | 受け付けた変更は、受け付けた時点の Todo を土台にしている。つまり、i 番目に受け付けた変更の読んだ version は、それまでに受け付けた変更の数 (i - 1。削除は数えない) と同じである。別の変更が割り込んでいたら受け付けない。判定から書き込みまでの間に別のリクエストが割り込んでも同じ。 | モデル (不変条件 `NoLostUpdate`。守る箇所は書き込みの `CasMatches`) | `TodoMapper.updateIfVersion` と `deleteIfVersion` の `WHERE ... AND version = ?`。0 行なら `TodoVersionConflictException` |
| TODO-R7 | 受け付けた変更 (title か status の PATCH) は、version をちょうど 1 増やし、updatedAt をその時刻にする。version はそれ以外では増えない。削除は version を変えない。 | モデル (不変条件 `VersionCountsAcceptedWrites`) | `TodoWritePolicy.apply` |
| TODO-R8 | 断ったリクエストは Todo を何も変えない (version も updatedAt も)。 | モデル (不変条件 `RejectedChangesNothing`) | `TodoMapper.updateIfVersion` と `deleteIfVersion` が 0 行のとき何も書かず、`TodoService` が例外にする (トランザクションはロールバック) |
| TODO-R9 | 削除を受け付けた Todo は、以後どの操作も `TODO_NOT_FOUND` になり、元に戻らない。 | モデル (不変条件 `DeletedIsFinal`) | `TodoMapper.deleteIfVersion` (行を物理削除)。`updateIfVersion` も行がなければ 0 行 |
| TODO-R10 | 断るのは、R4、R5、R15 のどれかに当たるときだけ。存在して、読んだ version が最新で、(title の変更なら) 完了済みでなければ、必ず受け付ける。 | モデル (不変条件 `RejectionIsGenuine`。何も受け付けない実装でも他の不変条件は成り立つので、それを防ぐ) | `TodoWritePolicy.decide` |
| TODO-R11 | 競合で断られた利用者が読み直して最新の version で操作し直せば、ほかに競合する操作がない限り受け付けられる。競合のたびに読み直す利用者は、いつか必ず終わる。 | モデル (時相性質 `Termination`) | 画面の再読み込み (`frontend/src/routes/index.tsx`)。サーバは状態を持たない |
| TODO-R12 | 一覧は、受け付けた変更と削除を反映した最新の状態を返し、何も変えない。 | モデル外 (読み取りだけで状態を変えない) | `TodoMapper.findAll` |
| TODO-R13 | 判定の順は、R2 (形)、R1 (title)、R4 (存在)、R5 (version)、R15 (完了済み) の順。最初に当たったものだけを返す。 | R2 と R1 はモデル外 (入力検証)。R4、R5、R15 の順はモデル (`Decide`) | `TodoController` (形、title)、`TodoService.update` と `delete` (存在、version)、`TodoWritePolicy.decide` |
| TODO-R14 | 時刻は注入された `Clock` から取る。updatedAt は createdAt より前にならない。 | モデル外 (1 件の時刻の扱いで、同時実行に依存しない) | `ClockConfig` (`core.time`)、`TodoService` |
| TODO-R15 | 完了済み (status が `DONE`) の Todo の title は変えられない。title の変更は `TODO_ALREADY_DONE` で断る。status の変更 (`OPEN` に戻す、`DONE` のまま `DONE` にする) と削除は、完了済みでも受け付ける。判定は R4、R5 のあとに行う。受け付けた title の変更は、必ず status が `OPEN` の Todo に対するものである。 | モデル (ガード `Decide`、不変条件 `NoTitleChangeWhenDone`) | `TodoWritePolicy.decide` (`LOCKED`)、`TodoAlreadyDoneException` |

## 5. エラーカタログ

| code | HTTP | 返す場面 | 関連ルール |
|---|---|---|---|
| `TODO_NOT_FOUND` | 404 | 変更または削除の対象の Todo がない (存在しない、削除済み)。 | TODO-R4、TODO-R9 |
| `TODO_VERSION_CONFLICT` | 409 | 読んだ version が最新と違う。判定と書き込みの間に別の変更が入った場合も含む。 | TODO-R5、TODO-R6 |
| `TODO_ALREADY_DONE` | 409 | 完了済み (`DONE`) の Todo の title を変えようとした。 | TODO-R15 |
| `TODO_TITLE_INVALID` | 400 | title が空、101 文字以上、または制御文字を含む。 | TODO-R1 |
| `REQUEST_INVALID` | 400 | 本文、id、version、status の形が正しくない。 | TODO-R2 |

エラーの応答は RFC 9457 の problem 形式で、`code` と `detail` を持つ。たとえば競合 (409) は次の形で返る。

```json
{
  "type": "urn:problem-type:todo-version-conflict",
  "title": "ほかの操作で Todo が変わっています",
  "status": 409,
  "detail": "Todo 1 はバージョン 0 を読んだ後に変更されました。一覧を読み直してから、もう一度操作してください。",
  "code": "TODO_VERSION_CONFLICT"
}
```

## 6. 設計契約に書かれていなかったので決めたこと

依頼メモが何も言っていなかったことを、次のとおり決めた。違う考えがあれば、このリストを直してから進める。

1. 一覧は id の昇順で返す。
2. 削除は物理削除とし、削除済みの Todo は一覧にも出ない。id は連番で、削除しても再利用しない。
3. PATCH で `title` と `status` が両方来た、またはどちらも来なかったときは、`REQUEST_INVALID` で断る。
4. 現在と同じ値への変更 (title を同じにする、すでに `DONE` のものを `DONE` にする) も、通常の変更として受け付け、version を 1 増やす。
5. `REQUEST_INVALID` の `detail` には、問題のあった項目の名前を入れる。
6. 本文に未知の項目があっても無視する。
7. 判定の順は R13 のとおり。404 と 409 では、404 を先にする。存在しない Todo の version は比べない。
8. 競合した利用者を自動で再試行はさせない。読み直して操作し直すのは利用者 (画面) に任せる。
9. 削除は「変更」ではないので version を増やさない。削除のあとに同じ version で来たリクエストを断るのは、行がないこと (TODO-R4) と、書き込みの条件に行の有無を入れること (TODO-R6) の役目になる。モデル化の途中で、この扱いを決めないと R6 と R9 が決まらないと分かったので追加した。
10. 判定のあと、書き込みまでの間に Todo が削除されていたときは、書き込みが何も更新しないので `TODO_VERSION_CONFLICT` (409) を返す。読み直すと次は `TODO_NOT_FOUND` になる。
11. `status` は大文字の `OPEN` と `DONE` だけを受け付ける。数値でない id や version、`long` に収まらない数は `REQUEST_INVALID` にする。
12. 実装したコードと突き合わせて、このメモとの食い違いがないことを確かめた (ルール R1〜R15 と、上の 1〜15)。
13. 完了済みの Todo の title は、status を `OPEN` に戻してから直す。`DONE` の Todo に同じ title を送る変更も、title の変更なので `TODO_ALREADY_DONE` で断る。
14. `TODO_ALREADY_DONE` は HTTP 409 にする。競合と同じ 409 だが、読み直しても直らないので、画面は別のエラーとして扱える。判定は version の比較のあとに行う。古い画面の利用者には、まず「読み直してください」と伝えるため。画面 (`frontend/`) は、完了済みの Todo の「編集」ボタンを押せなくし、サーバから `TODO_ALREADY_DONE` が返ったときは一覧を読み直して編集フォームを閉じる。
15. 判定のあと、書き込みまでの間に別の操作が Todo を `DONE` にしたときは、version が変わっているので `TODO_VERSION_CONFLICT` になる (`TODO_ALREADY_DONE` にはならない)。読み直すと、次は `TODO_ALREADY_DONE` になる。
