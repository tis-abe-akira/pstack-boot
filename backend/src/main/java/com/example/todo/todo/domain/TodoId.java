package com.example.todo.todo.domain;

import com.example.todo.core.error.RequestInvalidException;

/** Identifier of a todo, always positive. */
public record TodoId(long value) {

    public TodoId {
        if (value <= 0) {
            throw new RequestInvalidException("id");
        }
    }
}
