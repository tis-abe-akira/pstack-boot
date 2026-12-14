package com.example.todo.todo.domain;

import com.example.todo.todo.exception.TodoTitleInvalidException;

/**
 * A todo title (TODO-R1): 1 to {@value #MAX_CODE_POINTS} code points, no ISO control characters, no
 * surrounding whitespace. A value of this type is always valid; build one from user input with
 * {@link #parse(String)}.
 */
public record TodoTitle(String value) {

    public static final int MAX_CODE_POINTS = 100;

    public TodoTitle {
        if (value == null || !isValid(value)) {
            throw new TodoTitleInvalidException();
        }
    }

    /** Strips surrounding Unicode whitespace (full-width spaces included), then validates. */
    public static TodoTitle parse(String raw) {
        return new TodoTitle(raw == null ? null : raw.strip());
    }

    private static boolean isValid(String value) {
        int length = value.codePointCount(0, value.length());
        return length >= 1
                && length <= MAX_CODE_POINTS
                && value.strip().equals(value)
                && value.codePoints().noneMatch(Character::isISOControl);
    }
}
