package com.example.todo.todo.web;

import com.example.todo.todo.domain.TodoChange;
import com.example.todo.todo.domain.TodoStatus;
import com.example.todo.todo.domain.TodoTitle;
import jakarta.validation.constraints.NotNull;
import java.util.Optional;

/** {@code version} is the version the client last read. An omitted {@code title} or {@code status} is unchanged. */
public record UpdateTodoRequest(@NotNull Long version, String title, TodoStatus status) {

    TodoChange parseChange() {
        return new TodoChange(Optional.ofNullable(title).map(TodoTitle::parse), Optional.ofNullable(status));
    }
}
