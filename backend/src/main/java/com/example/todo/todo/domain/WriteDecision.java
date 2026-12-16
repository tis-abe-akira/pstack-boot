package com.example.todo.todo.domain;

/** The model's {@code Decide} result: {@code accept}, {@code notfound}, {@code conflict} or {@code locked}. */
public enum WriteDecision {
    ACCEPT,
    NOT_FOUND,
    CONFLICT,
    LOCKED
}
