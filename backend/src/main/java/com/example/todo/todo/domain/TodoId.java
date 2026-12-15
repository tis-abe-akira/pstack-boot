package com.example.todo.todo.domain;

import com.example.todo.core.error.RequestInvalidException;

/** The id of a Todo: a positive number the server assigned (TODO-R2). */
public record TodoId(long value) {

    public TodoId {
        if (value < 1) {
            throw new RequestInvalidException("id");
        }
    }
}
