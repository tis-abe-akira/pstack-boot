package com.example.todo.todo.exception;

import com.example.todo.core.error.DomainException;
import com.example.todo.core.error.ErrorCode;

/** TODO-R5, R6: the version the client read is not the Todo's current version. */
public class TodoVersionConflictException extends DomainException {

    public TodoVersionConflictException(long id, long expectedVersion) {
        super(ErrorCode.TODO_VERSION_CONFLICT, id, expectedVersion);
    }
}
