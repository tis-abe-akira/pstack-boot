package com.example.todo.todo.exception;

import com.example.todo.core.error.DomainException;
import com.example.todo.core.error.ErrorCode;
import com.example.todo.todo.domain.TodoId;

public class TodoNotFoundException extends DomainException {

    public TodoNotFoundException(TodoId id) {
        super(ErrorCode.TODO_NOT_FOUND, id.value());
    }
}
