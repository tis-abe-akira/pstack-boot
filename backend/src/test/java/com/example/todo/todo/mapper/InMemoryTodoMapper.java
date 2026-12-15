package com.example.todo.todo.mapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A table with the same compare-and-set semantics as {@code TodoMapper.xml}; {@link TodoMapperContract} runs the
 * same checks against it and against H2. {@link #raceBeforeNextWrite} runs another request between the Check and
 * the Write of the request under test.
 */
public class InMemoryTodoMapper implements TodoMapper {

    private final Map<Long, TodoRow> rows = new TreeMap<>();
    private long lastId;
    private Runnable beforeNextWrite;

    @Override
    public List<TodoRow> findAll() {
        return new ArrayList<>(rows.values());
    }

    @Override
    public Optional<TodoRow> findById(long id) {
        return Optional.ofNullable(rows.get(id));
    }

    @Override
    public long nextId() {
        return ++lastId;
    }

    @Override
    public void insert(TodoRow row) {
        rows.put(row.id(), row);
    }

    @Override
    public int updateIfVersion(TodoRow next, long expectedVersion) {
        runRace();
        TodoRow current = rows.get(next.id());
        if (current == null || current.version() != expectedVersion) {
            return 0;
        }
        rows.put(next.id(), next);
        return 1;
    }

    @Override
    public int deleteIfVersion(long id, long expectedVersion) {
        runRace();
        TodoRow current = rows.get(id);
        if (current == null || current.version() != expectedVersion) {
            return 0;
        }
        rows.remove(id);
        return 1;
    }

    /** Runs {@code competingRequest} once, just before the next update or delete statement. */
    public void raceBeforeNextWrite(Runnable competingRequest) {
        this.beforeNextWrite = competingRequest;
    }

    private void runRace() {
        Runnable race = beforeNextWrite;
        beforeNextWrite = null;
        if (race != null) {
            race.run();
        }
    }
}
