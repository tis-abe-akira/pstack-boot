package com.example.todo.todo.domain;

import java.time.Instant;

public record Todo(TodoId id, TodoTitle title, TodoStatus status, long version, Instant createdAt, Instant updatedAt) {}
