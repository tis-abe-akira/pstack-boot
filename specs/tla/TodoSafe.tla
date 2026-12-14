------------------------------- MODULE TodoSafe -------------------------------
\* Todo の楽観ロック (version CAS) モデル。仕様の出典は specs/todo/requirements.md。
\* 複数のクライアントが同じ 1 件の Todo を読み、タイトル変更・状態切替・削除を同時に試みる。
\* サーバの 1 リクエストは次の 2 つの原子単位に分かれる (ラベルと 1 対 1 で対応する)。
\*   Check : TodoMapper.findById の SELECT と、純粋関数 Decide / Apply による判定
\*   Write : TodoMapper.updateIfVersion / deleteIfVersion の
\*           UPDATE / DELETE ... WHERE id = ? AND version = ? (CAS) 1 文
\* SELECT は行ロックを取らないので、Check と Write の間に他のクライアントの書き込みが割り込める。
\* その割り込みを全インターリーブで調べ、更新の消失が起きないことを TLC で検証する。

EXTENDS Naturals, Sequences, FiniteSets

\* Clients: 同時に操作するクライアント (ブラウザのタブ) の集合。値は TodoSafe.cfg で与える。
CONSTANTS Clients

ASSUME
    /\ IsFiniteSet(Clients)
    /\ Cardinality(Clients) >= 2
    /\ \A c \in Clients : c \notin {"t0", "none"}

\* 操作の種類。retitle はタイトル変更、toggle は状態切替 (OPEN <-> DONE)、delete は削除。
Ops == {"retitle", "toggle", "delete"}
Statuses == {"OPEN", "DONE"}
\* タイトルは初期値 "t0" か、変更したクライアントの名前にする (誰の変更が残ったかを追える)。
InitTitle == "t0"
Titles == {InitTitle} \cup Clients
\* リクエストで変更しない項目の値 (PATCH で省略した title / status に当たる)
NoValue == "none"

Flip(s) == IF s = "OPEN" THEN "DONE" ELSE "OPEN"

\* todo テーブルの 1 行。exists = FALSE は DELETE 済みを表す (行は戻らない)。
Row == [exists : BOOLEAN, version : Nat, title : Titles, status : Statuses]
InitRow == [exists |-> TRUE, version |-> 0, title |-> InitTitle, status |-> "OPEN"]

\* クライアントが送るリクエスト。expected は最後に読んだ version。
Request == [op : Ops \cup {"none"}, expected : Nat,
            title : Titles \cup {NoValue}, status : Statuses \cup {NoValue}]
NoRequest == [op |-> "none", expected |-> 0, title |-> NoValue, status |-> NoValue]

\* 受理された書き込みの記録。basedOn はサーバが判定に使った行の version。
WriteRecord == [client : Clients, req : Request, basedOn : Nat]

Outcomes == {"pending", "accepted", "conflict", "notfound", "gone"}

(*--fair algorithm TodoSafe
variables
    \* DB の todo テーブルの対象行
    row = InitRow,
    \* 受理された書き込みのコミット順の記録 (不変条件の検査用。実装には存在しない)
    writes = << >>;

define
    \* 純粋関数 (実装: backend の todo.domain)。変数を読まず、引数だけで値が決まる。

    \* クライアントが読んだ行 r から送るリクエストを作る (実装: frontend が PATCH / DELETE の本文を組み立てる)
    MakeRequest(op, c, r) ==
        [op |-> op,
         expected |-> r.version,
         title |-> IF op = "retitle" THEN c ELSE NoValue,
         status |-> IF op = "toggle" THEN Flip(r.status) ELSE NoValue]

    \* Check の判定 (実装: TodoWritePolicy.requireWritable)。
    \* 行がなければ 404、version が違えば 409、一致すれば受理する。
    Decide(r, q) ==
        IF ~r.exists THEN "notfound"
        ELSE IF r.version # q.expected THEN "conflict"
        ELSE "accept"

    \* Write の CAS 条件 (実装: mapper/TodoMapper.xml の WHERE id = #{id} AND version = #{expectedVersion})。
    \* DELETE 済みの行は WHERE id = ? に一致しないので exists も条件に入る。
    CasMatches(r, q) == r.exists /\ r.version = q.expected

    \* 受理された書き込みを適用した次の行 (実装: Todo.apply、削除は TodoMapper.deleteIfVersion)。
    \* 更新は version を 1 増やす。削除は行を消し、version は増やさない。
    Apply(r, q) ==
        CASE q.op = "retitle" -> [r EXCEPT !.title = q.title, !.version = r.version + 1]
          [] q.op = "toggle"  -> [r EXCEPT !.status = q.status, !.version = r.version + 1]
          [] q.op = "delete"  -> [r EXCEPT !.exists = FALSE]
end define;

process client \in Clients
variables
    \* 送ったリクエスト
    req = NoRequest,
    \* Check で計算した書き込み後の行と、判定に使った行の version (Write の後に初期値へ戻す)
    next = InitRow,
    base = 0,
    \* このクライアントの直近の結果
    outcome = "pending";
begin
    \* Read: クライアントが一覧を読む (GET /api/todos、TodoMapper.findAll の SELECT 1 文)。
    \* 行が消えていれば書き込むものがないので終わる。あれば操作を 1 つ選んでリクエストを作る。
    Read:
        if row.exists then
            with op \in Ops do
                req := MakeRequest(op, self, row);
            end with;
            outcome := "pending";
        else
            outcome := "gone";
            goto Done;
        end if;

    \* Check: サーバが行を読み (TodoMapper.findById の SELECT 1 文)、純粋関数で判定する。
    \* 拒否ならここで 404 / 409 を返す。受理なら書き込む値を計算して Write へ進む。
    Check:
        if Decide(row, req) = "accept" then
            next := Apply(row, req);
            base := row.version;
        else
            outcome := Decide(row, req);
            goto Finish;
        end if;

    \* Write: CAS の UPDATE / DELETE 1 文。Check の後に他の書き込みが入っていれば 0 行で 409。
    Write:
        if CasMatches(row, req) then
            row := next;
            writes := Append(writes, [client |-> self, req |-> req, basedOn |-> base]);
            outcome := "accepted";
        else
            outcome := "conflict";
        end if;
        next := InitRow;
        base := 0;

    \* Finish: 409 を受けたクライアントは一覧を読み直して再試行する (UC-5)。
    Finish:
        if outcome = "conflict" then
            goto Read;
        end if;
end process;

end algorithm; *)
\* BEGIN TRANSLATION
VARIABLES pc, row, writes

(* define statement *)
MakeRequest(op, c, r) ==
    [op |-> op,
     expected |-> r.version,
     title |-> IF op = "retitle" THEN c ELSE NoValue,
     status |-> IF op = "toggle" THEN Flip(r.status) ELSE NoValue]



Decide(r, q) ==
    IF ~r.exists THEN "notfound"
    ELSE IF r.version # q.expected THEN "conflict"
    ELSE "accept"



CasMatches(r, q) == r.exists /\ r.version = q.expected



Apply(r, q) ==
    CASE q.op = "retitle" -> [r EXCEPT !.title = q.title, !.version = r.version + 1]
      [] q.op = "toggle"  -> [r EXCEPT !.status = q.status, !.version = r.version + 1]
      [] q.op = "delete"  -> [r EXCEPT !.exists = FALSE]

VARIABLES req, next, base, outcome

vars == << pc, row, writes, req, next, base, outcome >>

ProcSet == (Clients)

Init == (* Global variables *)
        /\ row = InitRow
        /\ writes = << >>
        (* Process client *)
        /\ req = [self \in Clients |-> NoRequest]
        /\ next = [self \in Clients |-> InitRow]
        /\ base = [self \in Clients |-> 0]
        /\ outcome = [self \in Clients |-> "pending"]
        /\ pc = [self \in ProcSet |-> "Read"]

Read(self) == /\ pc[self] = "Read"
              /\ IF row.exists
                    THEN /\ \E op \in Ops:
                              req' = [req EXCEPT ![self] = MakeRequest(op, self, row)]
                         /\ outcome' = [outcome EXCEPT ![self] = "pending"]
                         /\ pc' = [pc EXCEPT ![self] = "Check"]
                    ELSE /\ outcome' = [outcome EXCEPT ![self] = "gone"]
                         /\ pc' = [pc EXCEPT ![self] = "Done"]
                         /\ req' = req
              /\ UNCHANGED << row, writes, next, base >>

Check(self) == /\ pc[self] = "Check"
               /\ IF Decide(row, req[self]) = "accept"
                     THEN /\ next' = [next EXCEPT ![self] = Apply(row, req[self])]
                          /\ base' = [base EXCEPT ![self] = row.version]
                          /\ pc' = [pc EXCEPT ![self] = "Write"]
                          /\ UNCHANGED outcome
                     ELSE /\ outcome' = [outcome EXCEPT ![self] = Decide(row, req[self])]
                          /\ pc' = [pc EXCEPT ![self] = "Finish"]
                          /\ UNCHANGED << next, base >>
               /\ UNCHANGED << row, writes, req >>

Write(self) == /\ pc[self] = "Write"
               /\ IF CasMatches(row, req[self])
                     THEN /\ row' = next[self]
                          /\ writes' = Append(writes, [client |-> self, req |-> req[self], basedOn |-> base[self]])
                          /\ outcome' = [outcome EXCEPT ![self] = "accepted"]
                     ELSE /\ outcome' = [outcome EXCEPT ![self] = "conflict"]
                          /\ UNCHANGED << row, writes >>
               /\ next' = [next EXCEPT ![self] = InitRow]
               /\ base' = [base EXCEPT ![self] = 0]
               /\ pc' = [pc EXCEPT ![self] = "Finish"]
               /\ req' = req

Finish(self) == /\ pc[self] = "Finish"
                /\ IF outcome[self] = "conflict"
                      THEN /\ pc' = [pc EXCEPT ![self] = "Read"]
                      ELSE /\ pc' = [pc EXCEPT ![self] = "Done"]
                /\ UNCHANGED << row, writes, req, next, base, outcome >>

client(self) == Read(self) \/ Check(self) \/ Write(self) \/ Finish(self)

(* Allow infinite stuttering to prevent deadlock on termination. *)
Terminating == /\ \A self \in ProcSet: pc[self] = "Done"
               /\ UNCHANGED vars

Next == (\E self \in Clients: client(self))
           \/ Terminating

Spec == /\ Init /\ [][Next]_vars
        /\ WF_vars(Next)

Termination == <>(\A self \in ProcSet: pc[self] = "Done")

\* END TRANSLATION

\* 型不変条件。version と書き込み記録の長さは、各クライアントが高々 1 回しか受理されないことから
\* Cardinality(Clients) で抑えられる。
TypeOK ==
    /\ row \in [exists : BOOLEAN, version : 0..Cardinality(Clients), title : Titles, status : Statuses]
    /\ Len(writes) <= Cardinality(Clients)
    /\ \A i \in 1..Len(writes) : writes[i] \in WriteRecord
    /\ req \in [Clients -> Request]
    /\ next \in [Clients -> Row]
    /\ base \in [Clients -> 0..Cardinality(Clients)]
    /\ outcome \in [Clients -> Outcomes]

\* TODO-R4 (更新の消失なし): i 番目に受理された書き込みは、それより前に受理された i - 1 件を
\* すべて見た行 (version = i - 1) を元に計算されている。古い行を元にした上書きは受理されない。
NoLostUpdate ==
    \A i \in 1..Len(writes) : writes[i].basedOn = i - 1

\* TODO-R5 (version は受理された更新の数): 削除を除く受理済み書き込みの件数と version が等しい。
UpdateCount(ws) == Cardinality({i \in 1..Len(ws) : ws[i].req.op # "delete"})

VersionCountsAcceptedWrites ==
    row.version = UpdateCount(writes)

\* TODO-R7 (削除は最終): 削除が受理されたら、それが最後の受理済み書き込みであり、行は消えている。
DeletedIsFinal ==
    /\ \A i \in 1..Len(writes) : writes[i].req.op = "delete" => i = Len(writes)
    /\ (~row.exists) <=> (\E i \in 1..Len(writes) : writes[i].req.op = "delete")

\* TODO-R6 (拒否は何も変えない): 行は、初期行に受理済みの書き込みだけをコミット順に適用したものと等しい。
\* 拒否された書き込みや古い行から計算した値は、行のどこにも残らない。
RECURSIVE Replay(_, _)
Replay(r, ws) == IF ws = << >> THEN r ELSE Replay(Apply(r, Head(ws).req), Tail(ws))

RejectedChangesNothing ==
    row = Replay(InitRow, writes)

\* TODO-R8 (拒否は本物): 404 は行が本当に消えているときだけ、409 は送った version が本当に古いか
\* 行が消えているときだけ返す。すべてを拒否する実装は他の安全性を満たしてしまうので、この条件で除く。
RejectionIsGenuine ==
    \A c \in Clients :
        /\ outcome[c] = "notfound" => ~row.exists
        /\ outcome[c] = "conflict" => (~row.exists \/ row.version # req[c].expected)

=============================================================================
