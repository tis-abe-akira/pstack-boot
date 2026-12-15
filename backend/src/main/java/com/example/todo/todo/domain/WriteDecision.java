package com.example.todo.todo.domain;

/** The model's {@code Decide} result: {@code accept}, {@code notfound} or {@code conflict}. */
public enum WriteDecision {
    ACCEPT,
    NOT_FOUND,
    CONFLICT
}
