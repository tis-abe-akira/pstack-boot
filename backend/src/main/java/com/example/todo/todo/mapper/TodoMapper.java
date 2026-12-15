package com.example.todo.todo.mapper;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * One method is one SQL statement, and so one atomic unit of {@code specs/tla/TodoSafe.tla} (see
 * specs/formal-binding.md). {@code updateIfVersion} and {@code deleteIfVersion} are the compare-and-set of
 * the model's {@code Write} label: they touch a row only when it exists with the expected version.
 */
@Mapper
public interface TodoMapper {

    /** The model's {@code Read}: every Todo, by id. */
    List<TodoRow> findAll();

    /** The SELECT of the model's {@code Check}; it takes no lock. */
    Optional<TodoRow> findById(@Param("id") long id);

    long nextId();

    void insert(@Param("row") TodoRow row);

    /** The model's {@code Write} for a change. Returns the number of rows updated: 1, or 0 when the CAS failed. */
    int updateIfVersion(@Param("next") TodoRow next, @Param("expectedVersion") long expectedVersion);

    /** The model's {@code Write} for a delete. Returns the number of rows deleted: 1, or 0 when the CAS failed. */
    int deleteIfVersion(@Param("id") long id, @Param("expectedVersion") long expectedVersion);
}
