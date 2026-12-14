package com.example.todo.todo.domain;

import com.example.todo.todo.exception.TodoNotFoundException;
import com.example.todo.todo.exception.TodoVersionConflictException;
import java.util.Optional;

/** Pure decisions for writes, mirroring the operators of specs/tla/TodoSafe.tla. */
public final class TodoWritePolicy {

    private TodoWritePolicy() {}

    /**
     * TodoSafe.tla {@code Decide}: a write goes ahead only when the todo exists (else TODO_NOT_FOUND) and still has
     * the version the client read (else TODO_VERSION_CONFLICT). This check picks the precise error early; the CAS
     * in TodoMapper.xml is what prevents lost updates between this read and the write.
     */
    public static Todo requireWritable(Optional<Todo> current, TodoId id, long expectedVersion) {
        Todo todo = current.orElseThrow(() -> new TodoNotFoundException(id));
        if (todo.version() != expectedVersion) {
            throw new TodoVersionConflictException(id, expectedVersion);
        }
        return todo;
    }
}
