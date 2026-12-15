package com.example.todo.todo.domain;

import com.example.todo.todo.exception.TodoTitleInvalidException;

/**
 * A title that passed TODO-R1: after {@link String#strip()} it has 1 to 100 code points and no control
 * character. The stored value is the stripped one.
 */
public record TodoTitle(String value) {

    public static final int MAX_CODE_POINTS = 100;

    public TodoTitle {
        if (value == null || !isValid(value)) {
            throw new TodoTitleInvalidException();
        }
    }

    /** Strips {@code raw} and checks it; throws {@link TodoTitleInvalidException} when TODO-R1 is not met. */
    public static TodoTitle of(String raw) {
        if (raw == null) {
            throw new TodoTitleInvalidException();
        }
        return new TodoTitle(raw.strip());
    }

    private static boolean isValid(String stripped) {
        int length = stripped.codePointCount(0, stripped.length());
        return length >= 1
                && length <= MAX_CODE_POINTS
                && stripped.equals(stripped.strip())
                && stripped.codePoints().noneMatch(cp -> Character.getType(cp) == Character.CONTROL);
    }
}
