package com.example.todo.todo.web;

/** The PATCH body: {@code version} and exactly one of {@code title} and {@code status} (TODO-R2). */
public record UpdateTodoRequest(Long version, String title, String status) {}
