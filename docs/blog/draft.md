# Todoアプリをフル装備（TLA+、ArchUnit、PITest）で実装してみた！

![images](https://raw.githubusercontent.com/tis-abe-akira/pstack-boot/main/docs/blog/images/Gemini_Generated_Image_eyecatch.jpeg)

:::note info
忙しい人向けの 3 行まとめ (キーワードだけ覚えて帰ってね！)

- **Prove It Works** (pstack の原則): エージェントの「全部緑です」を鵜呑みにせず全ゲートを再実行したら、2 つのズレが見つかった
- **TLA+**: 同時実行・並行処理のように、普段は検証しづらい部分に効く。lost update を反例で確認でき、防いでいるのは SQL だけだと分かった
- **ミューテーションテスト**: PITest は 46 ミュータント中 46 を検出 (スコア 100%)。テストが本当に効いているかを数字で確かめられた
:::

## リポジトリ

https://github.com/tis-abe-akira/pstack-boot/

## この記事で書いていること

業務アプリの土台を強固にするため、以下の4つが有効かどうかを試してみました。

- 要件と仕様を 1 か所 (`specs/`) に置く。
- 並行処理のように頭で追い切れないルールは TLA+ で書き、TLC で全状態を検査する
- 「この共通部品を使え」という約束を ArchUnit のテストにして、破ったらビルドを落とす
- テストの強さを PITest のミューテーションスコアと jqwik のプロパティテストで測る

これを Spring Boot 4.1.2 + MyBatis と React + Vite + TanStack Router の構成に入れたくて、Claude Code に pstack プラグインの `/pstack:poteto-mode` で頼みました。動作確認の題材は小さな Todo アプリです。

試した結果、1 セッションで次のところまで進みました。

| ゲート | 結果 |
|---|---|
| `./gradlew :backend:check` | 95 テストすべて成功。ArchUnit 9 ルール、jqwik、H2 の結合テストを含む |
| `./gradlew :backend:pitest` | 46 ミュータント中 46 を検出。スコア 100% (しきい値 85%) |
| TLC `TodoSafe` | 違反なし。33,940 状態 (異なる状態 13,513)、深さ 15 |
| TLC `TodoBug` | 終了コード 12。`NoLostUpdate` 違反の反例 7 状態 |
| frontend | `tsc --noEmit` 成功、vitest 30 テスト成功 |

![完成した Todo 画面](https://raw.githubusercontent.com/tis-abe-akira/pstack-boot/main/docs/blog/images/01-todo-list.jpg)

## 準備は 3 行

pstack は Cursor のプラグインマーケットプレイスで配られています。Claude Code からも入れられます。

```bash
claude plugin marketplace add cursor/plugins
claude plugin install pstack@cursor-plugins --scope project
```

`--scope project` で入れると `.claude/settings.json` に `enabledPlugins` が書かれます。ただし、マーケットプレイスの場所は書かれません。チームの人がリポジトリを開いたときに pstack を見つけられるように、`extraKnownMarketplaces` も足しました。

```json
{
	"extraKnownMarketplaces": {
		"cursor-plugins": {
			"source": { "source": "github", "repo": "cursor/plugins" }
		}
	},
	"enabledPlugins": {
		"pstack@cursor-plugins": true
	}
}
```

## 全体の流れ

`specs/` に書いたルールは、性質によって行き先が分かれます。複雑なルールは TLA+ に、単純な入力チェックは「モデル外」として理由つきで記録します。

```mermaid
flowchart LR
	memo["specs/todo/requirements.md<br/>ルール TODO-R1..R12"] --> q{"並行・順序・再試行・<br/>共有状態がある?"}
	q -- はい --> tla["specs/tla/TodoSafe.tla<br/>不変条件・時相性質"]
	q -- いいえ --> out["モデル外<br/>(理由を書く)"]
	tla --> tlc["TLC で全状態を検査<br/>+ TodoBug で反例を確認"]
	tlc --> impl["backend 実装<br/>(純粋関数は TLA+ の演算子と対応)"]
	out --> impl
	impl --> gates["ArchUnit / jqwik / PITest<br/>/ 結合テスト"]
	gates --> ui["frontend<br/>(同じルールを境界で検証)"]
```

要件メモでは、ルールの 1 つ 1 つに「どこで守るか」を書かせました。抜粋です。

| ルール | 守る場所 |
|---|---|
| R1 タイトルは前後の空白を除いて 1〜100 文字、制御文字なし | モデル外 (入力チェック)。`TodoTitle.parse` |
| R4 書き込みには読んだ version を付ける。違えば 409 | ガード `Decide` と `CasMatches`、不変条件 `NoLostUpdate` |
| R5 version は受理された更新の数 | 不変条件 `VersionCountsAcceptedWrites` |
| R7 削除は取り消せない | 不変条件 `DeletedIsFinal` |
| R9 409 の後に再試行すれば必ず終わる | 時相性質 `Termination` |
| R12 時刻はすべてアプリの `Clock` から取る | モデル外。ArchUnit で強制 |

## Todo のどこが「複雑」なのか

Todo アプリに TLA+ は大げさに見えます。でも、2 つのタブで同じ Todo を同時に編集すると、話が変わります。片方の変更が黙って消える、いわゆる lost update が起きるかどうかは、リクエストの割り込み順で決まります。人がテストで全部の順番を試すのは無理です。

そこで、サーバの 1 リクエストを実装の原子単位で 2 つに分け、PlusCal のラベルと 1 対 1 で対応させました。

| ラベル | 実装の原子単位 |
|---|---|
| `Read` | クライアントの `GET /api/todos` (`TodoMapper.findAll`) |
| `Check` | `TodoMapper.findById` の SELECT と純粋関数 `Decide`、`Apply` |
| `Write` | `UPDATE ... WHERE id = ? AND version = ?` 1 文 |
| `Finish` | 409 を受けたクライアントの再試行 |

`Check` の SELECT は行ロックを取らないので、`Check` と `Write` の間にほかのクライアントが割り込めます。TLC はこの割り込みをすべての順番で試します。

判定は `define` ブロックの純粋な演算子にしました。Java 側の `TodoWritePolicy` と対応させるためです。

```tla
Decide(r, q) ==
	IF ~r.exists THEN "notfound"
	ELSE IF r.version # q.expected THEN "conflict"
	ELSE "accept"

CasMatches(r, q) == r.exists /\ r.version = q.expected

NoLostUpdate ==
	\A i \in 1..Len(writes) : writes[i].basedOn = i - 1
```

実装側の CAS は MyBatis の XML に 1 文で書いています。

```xml
<update id="updateIfVersion">
	UPDATE todo
	   SET title = #{next.title}, status = #{next.status}, version = #{next.version}, updated_at = #{next.updatedAt}
	 WHERE id = #{next.id} AND version = #{expectedVersion}
</update>
```

### version の比較を外すと何が起きるか

`TodoBug.tla` は `TodoSafe.tla` から version の比較だけを外したモデルです。TLC は 7 状態の反例を出しました。

```mermaid
sequenceDiagram
	participant c1 as クライアント c1
	participant DB as todo 行
	participant c2 as クライアント c2
	c1->>DB: Read (version 0, title t0)
	c1->>DB: Check: タイトルを c1 にする → 受理
	c2->>DB: Read (version 0, title t0)
	c2->>DB: Check: 完了にする → 受理
	c1->>DB: Write: title = c1, version = 1
	c2->>DB: Write: 古い行から計算した値で上書き
	Note over DB: title = t0, status = DONE, version = 1<br/>c1 のタイトル変更が消えた
```

最後の行は `title = "t0"` に戻り、version は 1 のままです。c1 の変更は 409 にもならず、黙って消えました。`NoLostUpdate` は「i 番目に受理された書き込みは version i - 1 から計算されている」という不変条件なので、2 つ目の書き込みで違反になります。

### 不変条件が本当に効いているかを確かめる

緑になった不変条件が、実は何も検査していないことがあります。参考リポジトリの `formalize-spec` スキルにある「赤確認」をスクリプト (`mise run tlc:red-check`) にさせました。不変条件ごとに、守っている箇所を 1 か所だけ壊したコピーを TLC にかけます。

| 対象 | 入れた変更 | 結果 |
|---|---|---|
| `NoLostUpdate` | CAS から version の比較を外す | 赤 (終了コード 12) |
| `VersionCountsAcceptedWrites` | タイトル変更で version を増やさない | 赤 (終了コード 12) |
| `DeletedIsFinal` | CAS から `r.exists` を外す | 赤 (終了コード 12) |
| `RejectedChangesNothing` | CAS が失敗しても行を保存する | 赤 (終了コード 12) |
| `RejectionIsGenuine` | 常に 409 を返す | 赤 (終了コード 12) |
| `Termination` | 公平性を外す | 赤 (終了コード 13) |

この作業で 1 つ発見がありました。`Decide` から version の比較を外しても、CAS が残っていればすべての不変条件が成り立ちます (40,222 状態)。lost update を防いでいるのは SQL の `WHERE version = ?` だけです。アプリ側の比較は 404 と 409 を早く返すためのものでした。コードレビューで「アプリで version を見ているから、SQL の条件は要らないのでは」という意見が出ても、この結果で反論できます。

## 「信頼される共通部品」を ArchUnit で強制する

共通部品は `core` パッケージに置いた 2 つだけです。

- `core.error` はエラーカタログ `ErrorCode` と、RFC 9457 の ProblemDetail を返す `GlobalExceptionHandler` です
- `core.time` はアプリ全体で使う `Clock` の Bean です

```mermaid
flowchart TB
	subgraph backend["com.example.todo"]
		web["todo.web<br/>Controller・リクエスト/レスポンス"] --> service["todo.service<br/>@Transactional はここだけ"]
		service --> mapper["todo.mapper<br/>MyBatis (CAS は SQL)"]
		service --> domain["todo.domain<br/>純粋 Java"]
		web --> domain
		subgraph core["core (信頼される共通部品)"]
			err["core.error<br/>ErrorCode・DomainException・ProblemDetail"]
			time["core.time<br/>Clock"]
		end
		service -.-> time
		domain -.-> err
	end
	web -. "禁止: mapper・JDBC" .-x mapper
```

ArchUnit のルールは 9 つです。どのルールにも、違反したときに何をすればよいかを `Fix:` として書かせました。AI エージェントが違反したときも、メッセージを読めば直し方がわかります。時刻のルールを例に挙げます。

```java
@ArchTest
static final ArchRule timeComesFromTheClock = noClasses()
		.that()
		.resideOutsideOfPackage("com.example.todo.core.time..")
		.should()
		.callMethodWhere(target(name("now")).and(target(owner(JavaClass.Predicates.resideInAPackage("java.time")))))
		.orShould()
		.callMethodWhere(target(nameMatching("system.*")).and(target(owner(name("java.time.Clock")))))
		.orShould()
		.callMethod(System.class, "currentTimeMillis")
		.because("\"now\" must be controllable in tests and identical within a request. "
				+ "Fix: inject java.time.Clock (bean from core.time.ClockConfig) and call clock.instant().");
```

ほかのルールは次のとおりです。

- フィールドインジェクションを禁止する
- レイヤーの依存方向を守る。web から mapper や JDBC には触らない
- `todo.domain` は Spring、MyBatis、jakarta に依存しない
- `@Transactional` は service にだけ置く
- core の外で汎用例外 (`RuntimeException`、`IllegalStateException` など) を投げない
- 例外はすべて `core.error.DomainException` を継承し、`ErrorCode` に登録する
- ProblemDetail と問題タイプの URI は `core.error` だけが作る

ルールが本当に落ちるかも確かめさせました。`TodoService` の `clock.instant()` を `Instant.now()` に書き換えると、`timeComesFromTheClock` が `TodoService.java:39` を指して失敗します。コントローラに `IllegalStateException` を入れた場合と、`TodoMapper` をコントローラに注入した場合も赤になりました。

## TLA+ の不変条件を jqwik でも検査する

TLC が検査するのはモデルです。実装が同じ性質を持つかは、別に確かめる必要があります。そこで jqwik のプロパティテストで、3 つのクライアントの読み書きをランダムな順に 2,000 通り実行し、毎ステップ後に TLA+ と同じ名前の不変条件を検査しています。

```java
@Property(tries = 2000)
void interleavedClientsKeepTheTodoSafeInvariants(@ForAll @Size(max = 40) List<@From("steps") Step> schedule) {
	World world = new World();
	for (int i = 0; i < schedule.size(); i++) {
		Step step = schedule.get(i);
		world.clients.get(step.client()).step(step.op(), T0.plusSeconds(i + 1));
		world.assertInvariants();
	}
}
```

実装をわざと壊すと、TLC が指摘したのと同じ不変条件でテストが落ちます。

- `Todo.apply` で version を増やさないと、`VersionCountsAcceptedWrites` で落ちる。
- CAS から version を外すと、`NoLostUpdate` で落ちる。
- ポリシーが常に 409 を返すと、`RejectionIsGenuine` で落ちる。

PITest は `core` と `todo.domain`、`todo.service` を対象にしました。46 個のミュータントをすべてテストが検出しています。

## 画面で同時編集を試す

最後はブラウザで確かめました。画面で編集している間に、裏から curl で同じ Todo を更新します。

```bash
curl -s -X PATCH localhost:28080/api/todos/1 \
	-H 'Content-Type: application/json' \
	-d '{"version":0,"title":"牛乳とパンを買う"}'
```

画面はまだ version 0 を持っています。その状態でタイトルを書き換えて保存します。

![古い version のまま編集している画面](https://raw.githubusercontent.com/tis-abe-akira/pstack-boot/main/docs/blog/images/02-edit-stale.jpg)

サーバは 409 と `code: TODO_VERSION_CONFLICT` を返します。画面には衝突のメッセージが出て、一覧が読み込み直されます。編集中の入力は消えずに残ります。

![409 の衝突メッセージ](https://raw.githubusercontent.com/tis-abe-akira/pstack-boot/main/docs/blog/images/03-conflict-409.jpg)

キャンセルすると、もう一方のクライアントが保存した「牛乳とパンを買う」が見えます。

![読み込み直した一覧](https://raw.githubusercontent.com/tis-abe-akira/pstack-boot/main/docs/blog/images/04-reloaded.jpg)

## 2 人のエージェントに分けて作らせた

poteto-mode では、私と話している Claude はメインエージェントです。設計とレビューを担当し、コードは別のサブエージェントに書かせます。今回は API の契約とデータの形を先に 1 ファイルにまとめ、触るディレクトリで 2 人に分けました。

```mermaid
flowchart TB
	op["メインエージェント<br/>参考リポジトリの調査<br/>ツールのバージョン確認<br/>API 契約 contract.md"]
	op --> a["サブエージェント A (Opus, xhigh)<br/>specs/・TLA+・backend/<br/>Gradle・mise・CI・skills"]
	op --> b["サブエージェント B (Opus, high)<br/>frontend/"]
	a --> v["メインエージェントが全ゲートを再実行"]
	b --> v
	v --> fix["見つかった 2 つのズレを修正"]
	fix --> e2e["ブラウザで E2E 確認"]
	e2e --> commit["5 コミットに分けて main へ"]
```

ディレクトリが重ならないので、2 人は同時に動けます。git へのコミットはメインエージェントだけが行いました。サブエージェント A は約 29 分、サブエージェント B は約 9 分で終わりました。

## 「全部緑です」の報告を信じなかったから見つかったこと

2 人とも「全部緑です」と報告しました。メインエージェントは報告をそのまま採用せず、すべてのゲートを自分で実行し直しました。pstack の Prove It Works という原則です。その結果、2 つのズレが見つかりました。

1 つ目は、タイトルの空白除去のルールです。バックエンドは Java の `String.strip()` を使います。フロントエンドは JavaScript の `String.prototype.trim()` を使っていました。`trim()` は NBSP (U+00A0) も消しますが、`strip()` は消しません。そのため、同じ入力をフロントは受け付け、バックは別の値として保存する可能性がありました。フロントに `stripTitle` を足し、0 から U+10FFFF までのすべての code point で、Java の `Character.isWhitespace` と空白と判定する文字の集合が一致することをスクリプトで確かめました。

![空白だけの入力はその場でエラーになる](https://raw.githubusercontent.com/tis-abe-akira/pstack-boot/main/docs/blog/images/05-title-validation.jpg)

2 つ目はポートです。この PC では 8080 番を別のアプリが使っていました。Vite の proxy は 8080 番に固定されていたので、`/api` が別のアプリに届いていました。proxy の転送先を `API_PROXY_TARGET` 環境変数で変えられるようにしました。

もう 1 つ、サブエージェント A が自分で見つけて直したバグがあります。サブエージェント A の報告によると、H2 2.4.240 では文字列を比べる CHECK 制約 (`status IN ('OPEN','DONE')`) を付けると、`schema.sql` を実行した接続が閉じた後に "The database has been closed" で失敗します。開発サーバでは、Hikari が最初の接続を入れ替える 30 分後に起きる不具合です。サブエージェント A は CHECK 制約を外し、プールを使わない DataSource で `@MybatisTest` を動かして再発を防ぐテストを入れました。

## 分かったこと

- Todo のような小さなアプリでも、同時編集の正しさは TLA+ で書く価値がありました。CAS の SQL 1 行が唯一のガードだという事実は、モデルを書かなければ仕様定義の時点では検証できませんでした
- ArchUnit のメッセージに `Fix:` を書いておくと、人だけでなくエージェントも違反から自分で戻れます
- サブエージェントの「オールグリーン」は出発点にすぎません。ゲートを再実行し、本物のバックエンドにつないで画面で操作したことで、テストでは見えないズレが見つかりました

---

## 参考

- [Qiita:LLM の推論レビューだけに頼らない開発。TLA+ と Java の決定論的ゲートで並行バグを潰す実験記録](https://qiita.com/akiraabe/items/b2fec2e5ac38369d60b9)

- [ArchUnit](https://www.archunit.org/)
- [jqwik](https://jqwik.net/)
- [PITest](https://pitest.org/)
- [pstack](https://github.com/cursor/plugins/tree/main/pstack)
- [TLA+](https://lamport.azurewebsites.net/tla/tla.html)

