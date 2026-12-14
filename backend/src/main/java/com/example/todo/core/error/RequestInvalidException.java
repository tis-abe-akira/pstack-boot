package com.example.todo.core.error;

/** The request is malformed: a missing or mistyped field, parameter or body. */
public class RequestInvalidException extends DomainException {

    public RequestInvalidException(String field) {
        super(ErrorCode.REQUEST_INVALID, field);
    }
}
