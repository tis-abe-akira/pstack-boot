package com.example.todo.todo.domain;

/** Both transitions, OPEN to DONE and DONE to OPEN, are allowed (TODO-R3). */
public enum TodoStatus {
    OPEN,
    DONE
}
