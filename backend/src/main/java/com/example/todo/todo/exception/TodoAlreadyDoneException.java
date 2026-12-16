package com.example.todo.todo.exception;

import com.example.todo.core.error.DomainException;
import com.example.todo.core.error.ErrorCode;

/** TODO-R15: the title of a done Todo cannot be changed. */
public class TodoAlreadyDoneException extends DomainException {

    public TodoAlreadyDoneException(long id) {
        super(ErrorCode.TODO_ALREADY_DONE, id);
    }
}
