package com.example.todo.todo.exception;

import com.example.todo.core.error.DomainException;
import com.example.todo.core.error.ErrorCode;

public class TodoTitleInvalidException extends DomainException {

    public TodoTitleInvalidException() {
        super(ErrorCode.TODO_TITLE_INVALID);
    }
}
