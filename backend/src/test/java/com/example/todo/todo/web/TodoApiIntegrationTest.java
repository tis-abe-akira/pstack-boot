package com.example.todo.todo.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.todo.todo.mapper.TodoMapper;
import com.example.todo.todo.mapper.TodoRow;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Every endpoint and error code of specs/todo/requirements.md through the real stack on H2. */
@SpringBootTest
@AutoConfigureMockMvc
class TodoApiIntegrationTest {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TodoMapper mapper;

    private long create(String title) throws Exception {
        MvcResult result = mvc.perform(post("/api/todos").contentType(JSON).content("{\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    @Test
    void createReturns201WithAnOpenTodoAtVersionZero() throws Exception {
        mvc.perform(post("/api/todos").contentType(JSON).content("{\"title\":\"  hello  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("hello"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.updatedAt").isString());
    }

    @Test
    void listIncludesCreatedTodosInIdOrder() throws Exception {
        long first = create("list-a");
        long second = create("list-b");

        mvc.perform(get("/api/todos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + first + ")].title").value("list-a"))
                .andExpect(jsonPath("$[?(@.id==" + second + ")].title").value("list-b"));
        assertThat(first).isLessThan(second);
    }

    @Test
    void patchTitleReturns200WithTheNextVersion() throws Exception {
        long id = create("old");

        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"title\":\"new\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("new"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void patchStatusReturns200AndCanGoBack() throws Exception {
        long id = create("status");

        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"status\":\"DONE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":1,\"status\":\"OPEN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void staleVersionIs409WithTheConflictProblem() throws Exception {
        long id = create("stale");
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"title\":\"first\"}"))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"title\":\"second\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("TODO_VERSION_CONFLICT"))
                .andExpect(jsonPath("$.detail").isString());
    }

    @Test
    void unknownIdIs404ForPatchAndDelete() throws Exception {
        mvc.perform(patch("/api/todos/99999").contentType(JSON).content("{\"version\":0,\"title\":\"x\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TODO_NOT_FOUND"));
        mvc.perform(delete("/api/todos/99999").param("version", "0"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TODO_NOT_FOUND"));
    }

    @Test
    void deleteReturns204ThenTheTodoIsGone() throws Exception {
        long id = create("to delete");

        mvc.perform(delete("/api/todos/" + id).param("version", "0")).andExpect(status().isNoContent());

        mvc.perform(delete("/api/todos/" + id).param("version", "0"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TODO_NOT_FOUND"));
        mvc.perform(get("/api/todos")).andExpect(jsonPath("$[?(@.id==" + id + ")]", hasSize(0)));
    }

    @Test
    void deleteWithAStaleVersionIs409() throws Exception {
        long id = create("keep");
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"status\":\"DONE\"}"))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/todos/" + id).param("version", "0"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TODO_VERSION_CONFLICT"));
    }

    @Test
    void badTitlesAre400TodoTitleInvalid() throws Exception {
        for (String title : new String[] {"", "   ", "a".repeat(101), "a\\tb"}) {
            mvc.perform(post("/api/todos").contentType(JSON).content("{\"title\":\"" + title + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("TODO_TITLE_INVALID"));
        }
        long id = create("fine");
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"title\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TODO_TITLE_INVALID"));
    }

    @Test
    void malformedRequestsAre400RequestInvalid() throws Exception {
        long id = create("shape");

        for (String body : new String[] {"{}", "{\"title\":[1]}", "not json"}) {
            mvc.perform(post("/api/todos").contentType(JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("REQUEST_INVALID"));
        }
        String[] patchBodies = {
            "{\"title\":\"x\"}",
            "{\"version\":-1,\"title\":\"x\"}",
            "{\"version\":0,\"title\":\"x\",\"status\":\"DONE\"}",
            "{\"version\":0}",
            "{\"version\":0,\"status\":\"WAITING\"}",
            "{\"version\":\"zero\",\"title\":\"x\"}"
        };
        for (String body : patchBodies) {
            mvc.perform(patch("/api/todos/" + id).contentType(JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("REQUEST_INVALID"));
        }
        for (String badId : new String[] {"0", "abc"}) {
            mvc.perform(patch("/api/todos/" + badId).contentType(JSON).content("{\"version\":0,\"title\":\"x\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("REQUEST_INVALID"));
        }
        mvc.perform(delete("/api/todos/" + id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"));
        mvc.perform(delete("/api/todos/" + id).param("version", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"));
    }

    @Test
    void shapeIsCheckedBeforeTheTitleAndTheTitleBeforeExistence() throws Exception {
        mvc.perform(patch("/api/todos/99999")
                        .contentType(JSON)
                        .content("{\"version\":0,\"title\":\" \",\"status\":\"DONE\"}"))
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"));
        mvc.perform(patch("/api/todos/99999").contentType(JSON).content("{\"version\":0,\"title\":\" \"}"))
                .andExpect(jsonPath("$.code").value("TODO_TITLE_INVALID"));
    }

    @Test
    void aDoneTodoTitleIsLockedUntilItIsReopened() throws Exception {
        long id = create("lock");
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"status\":\"DONE\"}"))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":1,\"title\":\"late\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("TODO_ALREADY_DONE"))
                .andExpect(jsonPath("$.type").value("urn:problem-type:todo-already-done"));
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":1,\"status\":\"OPEN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":2,\"title\":\"on time\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("on time"));
    }

    @Test
    void theDoneLockComesAfterTheVersionAndTitleChecksAndDoesNotBlockDelete() throws Exception {
        long id = create("order");
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"status\":\"DONE\"}"))
                .andExpect(status().isOk());

        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"title\":\"x\"}"))
                .andExpect(jsonPath("$.code").value("TODO_VERSION_CONFLICT"));
        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":1,\"title\":\"  \"}"))
                .andExpect(jsonPath("$.code").value("TODO_TITLE_INVALID"));
        mvc.perform(delete("/api/todos/" + id).param("version", "1")).andExpect(status().isNoContent());
    }

    @Test
    void aChangeMovesUpdatedAtButNotCreatedAt() throws Exception {
        long id = create("times");
        TodoRow before = mapper.findById(id).orElseThrow();

        mvc.perform(patch("/api/todos/" + id).contentType(JSON).content("{\"version\":0,\"status\":\"DONE\"}"))
                .andExpect(status().isOk());

        TodoRow after = mapper.findById(id).orElseThrow();
        assertThat(after.createdAt()).isEqualTo(before.createdAt());
        assertThat(after.updatedAt()).isAfterOrEqualTo(before.updatedAt());
    }
}
