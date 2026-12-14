package com.example.todo.todo.domain;

import com.example.todo.core.error.RequestInvalidException;
import java.util.Optional;

/** What a PATCH changes: the title, the status, or both. A change of nothing is not a request (TODO-R11). */
public record TodoChange(Optional<TodoTitle> title, Optional<TodoStatus> status) {

    public TodoChange {
        if (title.isEmpty() && status.isEmpty()) {
            throw new RequestInvalidException("title, status");
        }
    }
}
