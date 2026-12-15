package com.example.todo.todo.mapper;

import java.time.Instant;

public record TodoRow(long id, String title, String status, long version, Instant createdAt, Instant updatedAt) {}
