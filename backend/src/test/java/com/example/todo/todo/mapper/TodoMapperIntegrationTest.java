package com.example.todo.todo.mapper;

import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;

/** The SQL in TodoMapper.xml against H2 with schema.sql. */
@MybatisTest
class TodoMapperIntegrationTest extends TodoMapperContract {

    @Autowired
    TodoMapper mapper;

    @Override
    TodoMapper mapper() {
        return mapper;
    }
}
