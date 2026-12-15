package com.example.todo.todo.web;

import com.example.todo.todo.domain.Todo;
import java.time.Instant;

public record TodoResponse(long id, String title, String status, long version, Instant createdAt, Instant updatedAt) {

    static TodoResponse from(Todo todo) {
        return new TodoResponse(
                todo.id().value(),
                todo.title().value(),
                todo.status().name(),
                todo.version(),
                todo.createdAt(),
                todo.updatedAt());
    }
}
