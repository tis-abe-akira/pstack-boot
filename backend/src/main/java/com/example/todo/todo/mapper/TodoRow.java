package com.example.todo.todo.mapper;

import com.example.todo.todo.domain.Todo;
import com.example.todo.todo.domain.TodoId;
import com.example.todo.todo.domain.TodoStatus;
import com.example.todo.todo.domain.TodoTitle;
import java.time.Instant;

/** One row of the todo table. */
public record TodoRow(long id, String title, TodoStatus status, long version, Instant createdAt, Instant updatedAt) {

    public static TodoRow of(Todo todo) {
        return new TodoRow(
                todo.id().value(),
                todo.title().value(),
                todo.status(),
                todo.version(),
                todo.createdAt(),
                todo.updatedAt());
    }

    public Todo toTodo() {
        return new Todo(new TodoId(id), new TodoTitle(title), status, version, createdAt, updatedAt);
    }
}
