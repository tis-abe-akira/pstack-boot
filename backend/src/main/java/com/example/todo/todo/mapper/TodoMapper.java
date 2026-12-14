package com.example.todo.todo.mapper;

import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** SQL lives in src/main/resources/mapper/TodoMapper.xml. Each method is one statement. */
@Mapper
public interface TodoMapper {

    List<TodoRow> findAll();

    Optional<TodoRow> findById(@Param("id") long id);

    long nextId();

    void insert(TodoRow row);

    /** CAS: writes {@code next} only if the row still has {@code expectedVersion}. Returns the rows updated, 0 or 1. */
    int updateIfVersion(@Param("next") TodoRow next, @Param("expectedVersion") long expectedVersion);

    /** CAS: deletes the row only if it still has {@code expectedVersion}. Returns the rows deleted, 0 or 1. */
    int deleteIfVersion(@Param("id") long id, @Param("expectedVersion") long expectedVersion);
}
