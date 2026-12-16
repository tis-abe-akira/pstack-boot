package com.example.todo.core.error;

import java.net.URI;
import java.util.Locale;

/**
 * The catalog of every error the API returns. An entry fixes the HTTP status; its name is the {@code code}
 * property of the problem response, and the problem type URI and message keys derive from the name.
 * Adding an error means adding an entry here and its {@code .title} / {@code .detail} keys to
 * messages.properties.
 */
public enum ErrorCode {
    TODO_NOT_FOUND(404),
    TODO_VERSION_CONFLICT(409),
    TODO_ALREADY_DONE(409),
    TODO_TITLE_INVALID(400),
    REQUEST_INVALID(400);

    private final int httpStatus;

    ErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }

    /** RFC 9457 problem type, e.g. {@code urn:problem-type:todo-not-found}. */
    public URI type() {
        return URI.create("urn:problem-type:" + name().toLowerCase(Locale.ROOT).replace('_', '-'));
    }

    public String titleKey() {
        return messageKey() + ".title";
    }

    public String detailKey() {
        return messageKey() + ".detail";
    }

    private String messageKey() {
        return "error." + name().toLowerCase(Locale.ROOT);
    }
}
