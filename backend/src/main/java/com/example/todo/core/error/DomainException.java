package com.example.todo.core.error;

import java.util.Arrays;

/**
 * The only exception type the application throws. Each subclass names one {@link ErrorCode} entry and the
 * arguments of its detail message; {@link GlobalExceptionHandler} turns it into a problem response.
 */
public abstract class DomainException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Object[] messageArgs;

    protected DomainException(ErrorCode errorCode, Object... messageArgs) {
        super(errorCode.name() + Arrays.toString(messageArgs));
        this.errorCode = errorCode;
        this.messageArgs = messageArgs.clone();
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public Object[] messageArgs() {
        return messageArgs.clone();
    }
}
