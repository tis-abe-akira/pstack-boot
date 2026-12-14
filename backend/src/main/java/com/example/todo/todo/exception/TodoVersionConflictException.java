package com.example.todo.todo.exception;

import com.example.todo.core.error.DomainException;
import com.example.todo.core.error.ErrorCode;
import com.example.todo.todo.domain.TodoId;

public class TodoVersionConflictException extends DomainException {

    public TodoVersionConflictException(TodoId id, long expectedVersion) {
        super(ErrorCode.TODO_VERSION_CONFLICT, id.value(), expectedVersion);
    }
}
