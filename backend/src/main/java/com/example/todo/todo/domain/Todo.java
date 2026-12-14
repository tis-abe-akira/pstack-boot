package com.example.todo.todo.domain;

import java.time.Instant;

/** A todo as stored. {@code version} counts the accepted updates (TODO-R5). */
public record Todo(TodoId id, TodoTitle title, TodoStatus status, long version, Instant createdAt, Instant updatedAt) {

    /** A new todo is OPEN at version 0 (TODO-R2). */
    public static Todo create(TodoId id, TodoTitle title, Instant now) {
        return new Todo(id, title, TodoStatus.OPEN, 0, now, now);
    }

    /** TodoSafe.tla {@code Apply} for retitle and toggle: the change applied and the version incremented. */
    public Todo apply(TodoChange change, Instant now) {
        return new Todo(id, change.title().orElse(title), change.status().orElse(status), version + 1, createdAt, now);
    }
}
