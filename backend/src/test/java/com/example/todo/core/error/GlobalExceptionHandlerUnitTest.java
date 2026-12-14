package com.example.todo.core.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Drives the handler through MockMvc without a Spring context, so it runs under PITest. */
class GlobalExceptionHandlerUnitTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
            .setControllerAdvice(new GlobalExceptionHandler(messages()))
            .build();

    @Test
    void domainExceptionBecomesProblemDetailFromTheCatalog() throws Exception {
        mvc.perform(get("/conflict"))
                .andExpect(status().isConflict())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:problem-type:todo-version-conflict"))
                .andExpect(jsonPath("$.title").value("ほかの操作で Todo が変わっています"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Todo 1234 はバージョン 7 を読んだ後に変更されました。一覧を読み直してから、もう一度操作してください。"))
                .andExpect(jsonPath("$.code").value("TODO_VERSION_CONFLICT"));
    }

    @Test
    void invalidBodyNamesTheFieldsAsRequestInvalid() throws Exception {
        mvc.perform(post("/validated").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"))
                .andExpect(jsonPath("$.detail").value("リクエストの a, b を確認してください。"));
    }

    @Test
    void unreadableBodyIsRequestInvalid() throws Exception {
        mvc.perform(post("/validated").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"))
                .andExpect(jsonPath("$.detail").value("リクエストの body を確認してください。"));
    }

    @Test
    void mistypedPathVariableIsRequestInvalid() throws Exception {
        mvc.perform(get("/typed/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"))
                .andExpect(jsonPath("$.detail").value("リクエストの id を確認してください。"));
    }

    @Test
    void missingParameterIsRequestInvalid() throws Exception {
        mvc.perform(get("/param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_INVALID"))
                .andExpect(jsonPath("$.detail").value("リクエストの version を確認してください。"));
    }

    private static ResourceBundleMessageSource messages() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return source;
    }

    record Body(@NotNull String b, @NotNull String a) {}

    static final class ConflictException extends DomainException {
        ConflictException() {
            super(ErrorCode.TODO_VERSION_CONFLICT, 1234L, 7L);
        }
    }

    @RestController
    static class ThrowingController {

        @GetMapping("/conflict")
        void conflict() {
            throw new ConflictException();
        }

        @PostMapping("/validated")
        void validated(@Valid @RequestBody Body body) {}

        @GetMapping("/typed/{id}")
        void typed(@PathVariable long id) {}

        @GetMapping("/param")
        void param(@RequestParam long version) {}
    }
}
