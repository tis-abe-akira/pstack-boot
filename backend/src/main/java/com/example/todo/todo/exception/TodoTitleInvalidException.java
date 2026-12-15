package com.example.todo.todo.exception;

import com.example.todo.core.error.DomainException;
import com.example.todo.core.error.ErrorCode;

/** TODO-R1: the title is empty, too long, or contains a control character. */
public class TodoTitleInvalidException extends DomainException {

    public TodoTitleInvalidException() {
        super(ErrorCode.TODO_TITLE_INVALID);
    }
}
