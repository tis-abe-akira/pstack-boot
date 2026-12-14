package com.example.todo.todo.web;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Every endpoint and error code of the design contract, through HTTP, the service, MyBatis and H2. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TodoApiIntegrationTest.TestClock.class)
class TodoApiIntegrationTest {

    private static final Instant T0 = Instant.parse("2026-05-01T09:00:00.123456Z");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    @BeforeEach
    void emptyTable() {
        jdbc.sql("DELETE FROM todo").update();
        clock.set(T0);
    }

    @Test
    void postCreatesAnOpenTodoAtVersionZeroWithTheTitleTrimmed() throws Exception {
        send(post("/api/todos"), "{\"title\":\"　牛乳を買う \"}")
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.title").value("牛乳を買う"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdAt").value("2026-05-01T09:00:00.123456Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-05-01T09:00:00.123456Z"));
    }

    @Test
    void getListsTodosInIdOrder() throws Exception {
        long first = create("a");
        long second = create("b");
        mvc.perform(get("/api/todos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains((int) first, (int) second)))
                .andExpect(jsonPath("$[*].title").value(contains("a", "b")));
    }

    @Test
    void postWithABlankOrMissingTitleIsTitleInvalid() throws Exception {
        expectProblem(send(post("/api/todos"), "{\"title\":\"  \"}"), 400, "TODO_TITLE_INVALID");
        expectProblem(send(post("/api/todos"), "{}"), 400, "TODO_TITLE_INVALID");
        expectProblem(send(post("/api/todos"), "{\"title\":\"" + "x".repeat(101) + "\"}"), 400, "TODO_TITLE_INVALID");
    }

    @Test
    void postWithMalformedJsonIsRequestInvalid() throws Exception {
        expectProblem(send(post("/api/todos"), "{\"title\":"), 400, "REQUEST_INVALID");
    }

    @Test
    void patchWithTheReadVersionUpdatesAndGetReflectsIt() throws Exception {
        long id = create("a");
        clock.advance(Duration.ofSeconds(5));
        send(patch("/api/todos/" + id), "{\"version\":0,\"title\":\"b\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("b"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.createdAt").value("2026-05-01T09:00:00.123456Z"))
                .andExpect(jsonPath("$.updatedAt").value("2026-05-01T09:00:05.123456Z"));
        mvc.perform(get("/api/todos"))
                .andExpect(jsonPath("$[0].title").value("b"))
                .andExpect(jsonPath("$[0].version").value(1))
                .andExpect(jsonPath("$[0].updatedAt").value("2026-05-01T09:00:05.123456Z"));
    }

    @Test
    void statusMovesBothWays() throws Exception {
        long id = create("a");
        send(patch("/api/todos/" + id), "{\"version\":0,\"status\":\"DONE\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.title").value("a"));
        send(patch("/api/todos/" + id), "{\"version\":1,\"status\":\"OPEN\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void patchWithAStaleVersionIsAConflictAndChangesNothing() throws Exception {
        long id = create("a");
        send(patch("/api/todos/" + id), "{\"version\":0,\"title\":\"first\"}").andExpect(status().isOk());
        expectProblem(
                        send(patch("/api/todos/" + id), "{\"version\":0,\"title\":\"second\"}"),
                        409,
                        "TODO_VERSION_CONFLICT")
                .andExpect(
                        jsonPath("$.detail").value("Todo " + id + " はバージョン 0 を読んだ後に変更されました。一覧を読み直してから、もう一度操作してください。"));
        mvc.perform(get("/api/todos"))
                .andExpect(jsonPath("$[0].title").value("first"))
                .andExpect(jsonPath("$[0].version").value(1));
    }

    @Test
    void patchOfAMissingTodoIsNotFound() throws Exception {
        expectProblem(send(patch("/api/todos/999"), "{\"version\":0,\"title\":\"a\"}"), 404, "TODO_NOT_FOUND");
    }

    @Test
    void patchWithAnInvalidTitleIsTitleInvalid() throws Exception {
        long id = create("a");
        expectProblem(
                send(patch("/api/todos/" + id), "{\"version\":0,\"title\":\"a\\nb\"}"), 400, "TODO_TITLE_INVALID");
    }

    @Test
    void malformedPatchesAreRequestInvalid() throws Exception {
        long id = create("a");
        expectProblem(send(patch("/api/todos/" + id), "{\"title\":\"b\"}"), 400, "REQUEST_INVALID")
                .andExpect(jsonPath("$.detail").value("リクエストの version を確認してください。"));
        expectProblem(send(patch("/api/todos/" + id), "{\"version\":0}"), 400, "REQUEST_INVALID");
        expectProblem(send(patch("/api/todos/" + id), "{\"version\":0,\"status\":\"LATER\"}"), 400, "REQUEST_INVALID");
        expectProblem(send(patch("/api/todos/abc"), "{\"version\":0,\"title\":\"b\"}"), 400, "REQUEST_INVALID");
        expectProblem(send(patch("/api/todos/0"), "{\"version\":0,\"title\":\"b\"}"), 400, "REQUEST_INVALID");
    }

    @Test
    void deleteWithTheReadVersionRemovesTheTodoForGood() throws Exception {
        long id = create("a");
        mvc.perform(delete("/api/todos/" + id).param("version", "0")).andExpect(status().isNoContent());
        mvc.perform(get("/api/todos")).andExpect(jsonPath("$").value(empty()));
        expectProblem(mvc.perform(delete("/api/todos/" + id).param("version", "0")), 404, "TODO_NOT_FOUND");
        expectProblem(send(patch("/api/todos/" + id), "{\"version\":0,\"title\":\"b\"}"), 404, "TODO_NOT_FOUND");
    }

    @Test
    void deleteWithAStaleVersionIsAConflictAndKeepsTheTodo() throws Exception {
        long id = create("a");
        send(patch("/api/todos/" + id), "{\"version\":0,\"title\":\"b\"}").andExpect(status().isOk());
        expectProblem(mvc.perform(delete("/api/todos/" + id).param("version", "0")), 409, "TODO_VERSION_CONFLICT");
        mvc.perform(get("/api/todos")).andExpect(jsonPath("$[0].title").value("b"));
    }

    @Test
    void deleteWithoutAVersionIsRequestInvalid() throws Exception {
        long id = create("a");
        expectProblem(mvc.perform(delete("/api/todos/" + id)), 400, "REQUEST_INVALID")
                .andExpect(jsonPath("$.detail").value("リクエストの version を確認してください。"));
    }

    private long create(String title) throws Exception {
        String body = send(post("/api/todos"), "{\"title\":\"" + title + "\"}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static ResultActions expectProblem(ResultActions result, int status, String code) throws Exception {
        String type = "urn:problem-type:" + code.toLowerCase().replace('_', '-');
        return result.andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value(type))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.code").value(code));
    }

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock();
        }
    }

    static final class MutableClock extends Clock {
        private Instant now = T0;

        void set(Instant instant) {
            now = instant;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
