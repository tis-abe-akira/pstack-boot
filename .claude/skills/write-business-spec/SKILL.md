---
name: write-business-spec
description: Write or update a Japanese business spec in specs/<feature>/requirements.md (use cases, numbered rules with one home each, error catalog) from a memo, a request, or existing code. Use when a feature starts, when a business rule is added or changed, or when code and spec disagree.
---

# Write a business spec

The spec is the first step of the flow in `specs/README.md`. People who decide the rules read it, and so do `formalize-spec` and `implement-from-spec`. When `specs/<feature>/requirements.md` or `specs/todo/requirements.md` exists, follow its layout. When none exists, the section list in step 2 is the whole layout; nothing else is needed.

The project this template comes from generated specs from code with a fact extractor, snapshot hashes, `human-freeze` blocks, and screen manuals. None of that exists here. The spec is written first, and the flow keeps it current: spec, then model, then code.

## Steps

### 1. Gather the rules

Read the memo or request, the existing `requirements.md` if there is one, and, when code already exists, `todo.domain`, `core.error.ErrorCode`, `messages.properties`, and the controllers. When code and spec disagree, decide which one states the intended behaviour, change that side, and say which in the hand-off.

Done when you can list every request the feature accepts and every rejection with its HTTP status and error code.

Writing the model often shows a rule the memo left open (for example, whether a delete raises the version). When `formalize-spec` or `implement-from-spec` sends you back, add the decision to section 6, change the affected rows, and keep every ID.

### 2. Write the document

Write plain business Japanese. Put code, SQL, and TLA+ names only in backticks, mostly in the 置き場所 and 実装 columns. Use these sections in this order:

1. はじめに: the business and why the rules exist, what this document decides, who reads it and the related documents, what is out of scope.
2. 用語
3. ユースケース (`UC-n`), with success and rejection for each.
4. 業務ルール: a table of ID, ルール, 置き場所, 実装. One rule per row, with every number it depends on (lengths, limits, statuses) and the error code a violation returns. IDs are stable: never renumber, and mark a retired rule 廃止.
5. エラーカタログ: `code`, HTTP status, when it is returned, related rules.
6. 設計契約に書かれていなかったので決めたこと: each decision made where the contract or request was silent, so a reviewer can overrule it.

Write it so a person who has not seen the code can read it from the top. Open the はじめに with one concrete scene (two browser tabs editing the same item) before any rule, and give each use case its request, its success and each rejection in one short list. The 実装 column names classes and methods; fill it with the names the code really uses once `implement-from-spec` is done, and leave it as the planned names until then.

### 3. Give each rule one home

Use the criteria in `specs/README.md`. A rule about concurrency, ordering, retries, or a state machine with shared state goes in the model: name the invariant, temporal property, or guard operator. Every other rule is out of model with its reason (input validation, a read that changes nothing, a new id that cannot conflict).

Done when every row has a home and every code in the error catalog is returned by at least one rule.

### 4. Hand off

List the new or changed rules whose home is in the model and run `formalize-spec` for them. Rules that are out of model go to `implement-from-spec` directly, tested by unit and property tests.
