package com.example.todo.todo.domain;

/** What a PATCH asks for: a new title or a new status, never both (TODO-R2). */
public sealed interface TodoChange {

    record Retitle(TodoTitle title) implements TodoChange {}

    record SetStatus(TodoStatus status) implements TodoChange {}
}
