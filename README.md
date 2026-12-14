# pstack-boot

業務仕様を先に書き、複雑なルールを TLA+ で検査してから Spring Boot で実装するためのテンプレート。小さな Todo アプリで、仕様からビルドのガードまでの流れが動くことを示す。

- 業務仕様は `specs/` に日本語で書く。
- 並行実行や再試行を含むルールは TLA+ でモデル化し、TLC で全状態を検査する。
- バックエンド (Spring Boot 4.1.2、MyBatis、H2) は ArchUnit、jqwik、PITest がビルドで検査する。
- フロントエンド (React、Vite、TanStack Router) は `frontend/` にある。

## 構成

```
specs/                 業務仕様、TLA+ モデル、TLC の実行スクリプト (specs/README.md に流れ)
backend/               Spring Boot アプリ (Gradle サブプロジェクト :backend)
frontend/              React アプリ (開発サーバは /api を http://localhost:8080 へ転送する)
.claude/skills/        仕様から実装までの手順をエージェント向けに書いたスキル
mise.toml              ツールのバージョンとタスク
.github/workflows/     CI (backend、mutation、frontend、spec の 4 ジョブ)
```

## 準備

[mise](https://mise.jdx.dev/) で Java 25 (Temurin) と Node 24 を入れる。

```sh
mise install
mise run setup:tla                       # tla2tools.jar を specs/tla/.cache/ に取得する
(cd frontend && npm ci)
```

## コマンド

| やること | コマンド |
|---|---|
| バックエンドを起動する (http://localhost:8080) | `mise run dev:backend` |
| フロントエンドを起動する | `mise run dev:frontend` |
| バックエンドを検査する (Spotless、ArchUnit、jqwik、テスト) | `mise run test:backend` |
| ミューテーションテスト (しきい値 85%) | `mise run mutation:backend` |
| フロントエンドを検査する | `mise run test:frontend` |
| 安全なモデルを検査する | `mise run tlc:safe` |
| ガードを外したモデルが違反することを確かめる | `mise run tlc:bug` |
| 全不変条件の赤確認 | `mise run tlc:red-check` |
| コードを整形する | `./gradlew :backend:spotlessApply` |

バックエンドは H2 のインメモリ DB を使うので、止めるとデータは消える。ポート 8080 が使用中なら `./gradlew :backend:bootRun --args='--server.port=8081'` で変えられる。そのときはフロントエンドを `API_PROXY_TARGET=http://localhost:8081 mise run dev:frontend` で起動して、転送先を合わせる。ミューテーションテストの結果は `backend/build/reports/pitest/index.html` に出る。

## 開発の流れ

1. `specs/<機能>/requirements.md` に業務ルールを番号付きで書く。
2. ルールごとに置き場所 (TLA+ の不変条件、時相性質、ガード、モデル外) を決める。
3. 並行実行、順序、再試行、共有状態を持つ状態機械に当たるルールは、`specs/tla/` でモデル化して TLC のゲートを緑にする。
4. モデルの純粋関数とラベルに合わせてバックエンドを実装する。
5. `mise run test:backend` と `mise run mutation:backend` を緑にする。

判定基準とゲートの一覧は [specs/README.md](specs/README.md)、モデルと実装の対応は [specs/formal-binding.md](specs/formal-binding.md) にある。エージェントに任せるときは `.claude/skills/` の `write-business-spec`、`formalize-spec`、`implement-from-spec` がこの順に手順を示す。

## バックエンドの構成

パッケージは `com.example.todo` の下にある。

| パッケージ | 役割 |
|---|---|
| `core.error` | エラーの共通部品。`ErrorCode` がすべてのエラー (HTTP ステータス、problem type、メッセージキー) の一覧で、`GlobalExceptionHandler` が RFC 9457 の応答を作る。文言は `messages.properties`。 |
| `core.time` | アプリケーションの時計 (`Clock`)。現在時刻はここからだけ取る。 |
| `todo.domain` | フレームワークに依存しない型と純粋関数。`TodoWritePolicy` と `Todo.apply` は TLA+ の `Decide` と `Apply` に当たる。 |
| `todo.exception` | `core.error.DomainException` を継承した Todo のエラー。 |
| `todo.service` | ユースケース。`@Transactional` はここにだけ置く。 |
| `todo.mapper` | MyBatis のマッパー。SQL は `src/main/resources/mapper/TodoMapper.xml` にあり、楽観ロックの CAS も SQL の中にある。 |
| `todo.web` | コントローラとリクエスト、レスポンスの型。 |

`ArchitectureTest` は次のことを強制する。違反したときのメッセージには直し方が書いてある。

- フィールドインジェクションを使わない。
- 依存は web、service、mapper の順に流れる。web は mapper、MyBatis、JDBC に触れない。
- `todo.domain` は Spring、MyBatis、Jakarta に依存しない。
- `@Transactional` は service にだけ置く。
- `core` の外で `RuntimeException`、`IllegalArgumentException`、`IllegalStateException` などを投げない。
- 例外はすべて `DomainException` を継承し、`exception` パッケージか `core` に置く。
- `core.time` の外で `Instant.now()`、`Clock.systemUTC()`、`System.currentTimeMillis()` などを呼ばない。
- `core.error` の外で `ProblemDetail` や problem type の URI を作らず、`@RestControllerAdvice` も置かない。

## API

| メソッド | パス | 成功 | エラー |
|---|---|---|---|
| GET | `/api/todos` | 200 (id の昇順) | |
| POST | `/api/todos` | 201 | 400 |
| PATCH | `/api/todos/{id}` | 200 | 400、404、409 |
| DELETE | `/api/todos/{id}?version=N` | 204 | 400、404、409 |

PATCH と DELETE には、最後に読んだ `version` を付ける。保存されている version と違えば 409 `TODO_VERSION_CONFLICT` になる。エラーの `code` と業務ルールは [specs/todo/requirements.md](specs/todo/requirements.md) にある。

```sh
curl -s -X POST localhost:8080/api/todos -H 'Content-Type: application/json' -d '{"title":"牛乳を買う"}'
curl -s -X PATCH localhost:8080/api/todos/1 -H 'Content-Type: application/json' -d '{"version":0,"status":"DONE"}'
curl -s -X DELETE 'localhost:8080/api/todos/1?version=1' -o /dev/null -w '%{http_code}\n'
```
