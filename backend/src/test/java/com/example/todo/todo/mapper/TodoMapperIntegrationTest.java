package com.example.todo.todo.mapper;

import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;

/** The contract against the real SQL in {@code TodoMapper.xml} on H2 (a plain, non-pooled DataSource). */
@MybatisTest
class TodoMapperIntegrationTest extends TodoMapperContract {

    @Autowired
    private TodoMapper mapper;

    @Override
    TodoMapper mapper() {
        return mapper;
    }
}
