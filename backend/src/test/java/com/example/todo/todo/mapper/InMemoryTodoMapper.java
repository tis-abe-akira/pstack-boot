package com.example.todo.todo.mapper;

import java.util.List;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * The todo table in memory, with the CAS semantics of TodoMapper.xml. {@link TodoMapperContract} runs the same
 * cases against this class and against H2, so tests built on it stand in for the real SQL.
 */
public class InMemoryTodoMapper implements TodoMapper {

    private final SortedMap<Long, TodoRow> rows = new TreeMap<>();
    private long sequence;
    private Runnable beforeNextWrite = () -> {};

    /** Runs {@code race} once, right before the next CAS statement: the window between Check and Write. */
    public void raceBeforeNextWrite(Runnable race) {
        beforeNextWrite = race;
    }

    @Override
    public List<TodoRow> findAll() {
        return List.copyOf(rows.values());
    }

    @Override
    public Optional<TodoRow> findById(long id) {
        return Optional.ofNullable(rows.get(id));
    }

    @Override
    public long nextId() {
        return ++sequence;
    }

    @Override
    public void insert(TodoRow row) {
        rows.put(row.id(), row);
    }

    @Override
    public int updateIfVersion(TodoRow next, long expectedVersion) {
        runRace();
        if (!casMatches(next.id(), expectedVersion)) {
            return 0;
        }
        rows.put(next.id(), next);
        return 1;
    }

    @Override
    public int deleteIfVersion(long id, long expectedVersion) {
        runRace();
        if (!casMatches(id, expectedVersion)) {
            return 0;
        }
        rows.remove(id);
        return 1;
    }

    /** TodoSafe.tla CasMatches: WHERE id = ? AND version = ?. */
    private boolean casMatches(long id, long expectedVersion) {
        TodoRow current = rows.get(id);
        return current != null && current.version() == expectedVersion;
    }

    private void runRace() {
        Runnable race = beforeNextWrite;
        beforeNextWrite = () -> {};
        race.run();
    }
}
