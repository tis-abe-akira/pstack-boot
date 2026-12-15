package com.example.todo.todo.exception;

import com.example.todo.core.error.DomainException;
import com.example.todo.core.error.ErrorCode;

/** TODO-R4: the Todo does not exist or was deleted. */
public class TodoNotFoundException extends DomainException {

    public TodoNotFoundException(long id) {
        super(ErrorCode.TODO_NOT_FOUND, id);
    }
}
