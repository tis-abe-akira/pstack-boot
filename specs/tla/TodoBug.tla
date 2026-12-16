---------------------------- MODULE TodoBug -----------------------------
(***************************************************************************)
(* TodoSafe with one change: the write no longer compares the version.     *)
(* TLC must find NoLostUpdate violated.                                    *)
(***************************************************************************)
EXTENDS Naturals, Sequences, FiniteSets, TLC

CONSTANT Clients

Row0 == [exists |-> TRUE, title |-> "t0", status |-> "OPEN", version |-> 0]
NoReq == [kind |-> "none", title |-> "none", status |-> "none", expected |-> 0]

\* Replays the accepted requests on the first row; used to show a rejection stored nothing.
RECURSIVE Replay(_, _)
Replay(r, s) ==
    IF s = <<>> THEN r
    ELSE Replay(IF Head(s).q.kind = "title"
                    THEN [r EXCEPT !.title = Head(s).q.title, !.version = r.version + 1]
                ELSE IF Head(s).q.kind = "status"
                    THEN [r EXCEPT !.status = Head(s).q.status, !.version = r.version + 1]
                ELSE [r EXCEPT !.exists = FALSE],
                Tail(s))

(*--fair algorithm TodoBug

variables
    row = Row0,
    writes = <<>>,
    rejections = {};

define
    Decide(r, q) ==
        IF ~r.exists THEN "notfound"
        ELSE IF r.version # q.expected THEN "conflict"
        ELSE IF q.kind = "title" /\ r.status = "DONE" THEN "locked"
        ELSE "accept"

    \* The only difference from TodoSafe: no version in the WHERE clause.
    CasMatches(r, q) == r.exists

    Apply(r, q) ==
        CASE q.kind = "title"  -> [r EXCEPT !.title = q.title, !.version = r.version + 1]
          [] q.kind = "status" -> [r EXCEPT !.status = q.status, !.version = r.version + 1]
          [] OTHER             -> [r EXCEPT !.exists = FALSE]

    IsChange(w) == w.q.kind # "delete"
    ChangeCount(s) == Len(SelectSeq(s, IsChange))

    NoLostUpdate ==
        \A i \in 1..Len(writes) : writes[i].basedOn = ChangeCount(SubSeq(writes, 1, i - 1))
end define;

process Client \in Clients
variables
    kind = "none",
    stv = "none",
    q = NoReq,
    nxt = Row0,
    outcome = "none";
begin
    Pick:
        with k \in {"title", "status", "delete"}, s \in {"OPEN", "DONE"} do
            kind := k;
            stv := s;
        end with;
    Read:
        q := [kind |-> kind, title |-> self, status |-> stv, expected |-> row.version];
    Check:
        nxt := Apply(row, q);
        outcome := Decide(row, q);
        if Decide(row, q) # "accept" then
            rejections := rejections \union
                {[reason |-> Decide(row, q), exists |-> row.exists, version |-> row.version,
                  expected |-> q.expected, status |-> row.status, kind |-> q.kind]};
        end if;
    Write:
        if outcome = "accept" then
            if CasMatches(row, q) then
                row := nxt;
                writes := Append(writes, [basedOn |-> q.expected, q |-> q, before |-> row.status]);
            else
                outcome := "conflict";
                rejections := rejections \union
                    {[reason |-> "conflict", exists |-> row.exists, version |-> row.version,
                      expected |-> q.expected, status |-> row.status, kind |-> q.kind]};
            end if;
        end if;
    Finish:
        if outcome = "conflict" then
            goto Read;
        end if;
end process;

end algorithm; *)
\* BEGIN TRANSLATION
VARIABLES pc, row, writes, rejections

(* define statement *)
Decide(r, q) ==
    IF ~r.exists THEN "notfound"
    ELSE IF r.version # q.expected THEN "conflict"
    ELSE IF q.kind = "title" /\ r.status = "DONE" THEN "locked"
    ELSE "accept"


CasMatches(r, q) == r.exists

Apply(r, q) ==
    CASE q.kind = "title"  -> [r EXCEPT !.title = q.title, !.version = r.version + 1]
      [] q.kind = "status" -> [r EXCEPT !.status = q.status, !.version = r.version + 1]
      [] OTHER             -> [r EXCEPT !.exists = FALSE]

IsChange(w) == w.q.kind # "delete"
ChangeCount(s) == Len(SelectSeq(s, IsChange))

NoLostUpdate ==
    \A i \in 1..Len(writes) : writes[i].basedOn = ChangeCount(SubSeq(writes, 1, i - 1))

VARIABLES kind, stv, q, nxt, outcome

vars == << pc, row, writes, rejections, kind, stv, q, nxt, outcome >>

ProcSet == (Clients)

Init == (* Global variables *)
        /\ row = Row0
        /\ writes = <<>>
        /\ rejections = {}
        (* Process Client *)
        /\ kind = [self \in Clients |-> "none"]
        /\ stv = [self \in Clients |-> "none"]
        /\ q = [self \in Clients |-> NoReq]
        /\ nxt = [self \in Clients |-> Row0]
        /\ outcome = [self \in Clients |-> "none"]
        /\ pc = [self \in ProcSet |-> "Pick"]

Pick(self) == /\ pc[self] = "Pick"
              /\ \E k \in {"title", "status", "delete"}:
                   \E s \in {"OPEN", "DONE"}:
                     /\ kind' = [kind EXCEPT ![self] = k]
                     /\ stv' = [stv EXCEPT ![self] = s]
              /\ pc' = [pc EXCEPT ![self] = "Read"]
              /\ UNCHANGED << row, writes, rejections, q, nxt, outcome >>

Read(self) == /\ pc[self] = "Read"
              /\ q' = [q EXCEPT ![self] = [kind |-> kind[self], title |-> self, status |-> stv[self], expected |-> row.version]]
              /\ pc' = [pc EXCEPT ![self] = "Check"]
              /\ UNCHANGED << row, writes, rejections, kind, stv, nxt, outcome >>

Check(self) == /\ pc[self] = "Check"
               /\ nxt' = [nxt EXCEPT ![self] = Apply(row, q[self])]
               /\ outcome' = [outcome EXCEPT ![self] = Decide(row, q[self])]
               /\ IF Decide(row, q[self]) # "accept"
                     THEN /\ rejections' = (          rejections \union
                                            {[reason |-> Decide(row, q[self]), exists |-> row.exists, version |-> row.version,
                                              expected |-> q[self].expected, status |-> row.status, kind |-> q[self].kind]})
                     ELSE /\ TRUE
                          /\ UNCHANGED rejections
               /\ pc' = [pc EXCEPT ![self] = "Write"]
               /\ UNCHANGED << row, writes, kind, stv, q >>

Write(self) == /\ pc[self] = "Write"
               /\ IF outcome[self] = "accept"
                     THEN /\ IF CasMatches(row, q[self])
                                THEN /\ row' = nxt[self]
                                     /\ writes' = Append(writes, [basedOn |-> q[self].expected, q |-> q[self], before |-> row'.status])
                                     /\ UNCHANGED << rejections, outcome >>
                                ELSE /\ outcome' = [outcome EXCEPT ![self] = "conflict"]
                                     /\ rejections' = (          rejections \union
                                                       {[reason |-> "conflict", exists |-> row.exists, version |-> row.version,
                                                         expected |-> q[self].expected, status |-> row.status, kind |-> q[self].kind]})
                                     /\ UNCHANGED << row, writes >>
                     ELSE /\ TRUE
                          /\ UNCHANGED << row, writes, rejections, outcome >>
               /\ pc' = [pc EXCEPT ![self] = "Finish"]
               /\ UNCHANGED << kind, stv, q, nxt >>

Finish(self) == /\ pc[self] = "Finish"
                /\ IF outcome[self] = "conflict"
                      THEN /\ pc' = [pc EXCEPT ![self] = "Read"]
                      ELSE /\ pc' = [pc EXCEPT ![self] = "Done"]
                /\ UNCHANGED << row, writes, rejections, kind, stv, q, nxt, 
                                outcome >>

Client(self) == Pick(self) \/ Read(self) \/ Check(self) \/ Write(self)
                   \/ Finish(self)

(* Allow infinite stuttering to prevent deadlock on termination. *)
Terminating == /\ \A self \in ProcSet: pc[self] = "Done"
               /\ UNCHANGED vars

Next == (\E self \in Clients: Client(self))
           \/ Terminating

Spec == /\ Init /\ [][Next]_vars
        /\ WF_vars(Next)

Termination == <>(\A self \in ProcSet: pc[self] = "Done")

\* END TRANSLATION
=============================================================================
