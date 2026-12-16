package com.example.todo.core.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ErrorCodeUnitTest {

    private static final ResourceBundle MESSAGES = ResourceBundle.getBundle("messages", Locale.ROOT);

    @Test
    void statusesMatchTheDesignContract() {
        assertThat(ErrorCode.TODO_NOT_FOUND.httpStatus()).isEqualTo(404);
        assertThat(ErrorCode.TODO_VERSION_CONFLICT.httpStatus()).isEqualTo(409);
        assertThat(ErrorCode.TODO_ALREADY_DONE.httpStatus()).isEqualTo(409);
        assertThat(ErrorCode.TODO_TITLE_INVALID.httpStatus()).isEqualTo(400);
        assertThat(ErrorCode.REQUEST_INVALID.httpStatus()).isEqualTo(400);
    }

    @Test
    void problemTypeAndMessageKeysDeriveFromTheName() {
        assertThat(ErrorCode.TODO_VERSION_CONFLICT.type()).hasToString("urn:problem-type:todo-version-conflict");
        assertThat(ErrorCode.TODO_VERSION_CONFLICT.titleKey()).isEqualTo("error.todo_version_conflict.title");
        assertThat(ErrorCode.TODO_VERSION_CONFLICT.detailKey()).isEqualTo("error.todo_version_conflict.detail");
    }

    @Test
    void problemTypesAreUnique() {
        assertThat(Arrays.stream(ErrorCode.values()).map(ErrorCode::type)).doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @EnumSource(ErrorCode.class)
    void everyEntryHasJapaneseTitleAndDetail(ErrorCode code) {
        assertThat(MESSAGES.getString(code.titleKey())).isNotBlank();
        assertThat(MESSAGES.getString(code.detailKey())).isNotBlank();
    }
}
