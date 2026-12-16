package com.example.todo.todo.domain;

import java.time.Instant;
import java.util.Optional;

/** The pure operators of {@code specs/tla/TodoSafe.tla}: {@code Decide} and {@code Apply}. */
public final class TodoWritePolicy {

    private TodoWritePolicy() {}

    /** TODO-R4, R5, R13: a missing Todo is not found before its version is compared. Used for a delete. */
    public static WriteDecision decide(Optional<Todo> current, long expectedVersion) {
        if (current.isEmpty()) {
            return WriteDecision.NOT_FOUND;
        }
        if (current.get().version() != expectedVersion) {
            return WriteDecision.CONFLICT;
        }
        return WriteDecision.ACCEPT;
    }

    /** TODO-R15, R13: a title change on a done Todo is locked, after the checks of the delete. */
    public static WriteDecision decide(Optional<Todo> current, long expectedVersion, TodoChange change) {
        WriteDecision decision = decide(current, expectedVersion);
        if (decision == WriteDecision.ACCEPT
                && change instanceof TodoChange.Retitle
                && current.orElseThrow().status() == TodoStatus.DONE) {
            return WriteDecision.LOCKED;
        }
        return decision;
    }

    /** TODO-R7: the Todo after an accepted change; the version rises by one. */
    public static Todo apply(Todo current, TodoChange change, Instant now) {
        long nextVersion = current.version() + 1;
        return switch (change) {
            case TodoChange.Retitle retitle ->
                new Todo(current.id(), retitle.title(), current.status(), nextVersion, current.createdAt(), now);
            case TodoChange.SetStatus setStatus ->
                new Todo(current.id(), current.title(), setStatus.status(), nextVersion, current.createdAt(), now);
        };
    }
}
