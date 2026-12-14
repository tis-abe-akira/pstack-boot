package com.example.todo.todo.web;

import com.example.todo.todo.domain.Todo;
import com.example.todo.todo.domain.TodoStatus;
import java.time.Instant;

public record TodoResponse(
        long id, String title, TodoStatus status, long version, Instant createdAt, Instant updatedAt) {

    static TodoResponse of(Todo todo) {
        return new TodoResponse(
                todo.id().value(),
                todo.title().value(),
                todo.status(),
                todo.version(),
                todo.createdAt(),
                todo.updatedAt());
    }
}
