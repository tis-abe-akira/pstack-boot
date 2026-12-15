package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.todo.exception.TodoTitleInvalidException;
import org.junit.jupiter.api.Test;

/** TODO-R1. */
class TodoTitleUnitTest {

    @Test
    void storesTheStrippedValue() {
        assertThat(TodoTitle.of("  buy milk \t").value()).isEqualTo("buy milk");
    }

    @Test
    void stripsLikeJavaStripAndKeepsNoBreakSpace() {
        assertThat(TodoTitle.of("\u2003a\u2003").value()).isEqualTo("a");
        assertThat(TodoTitle.of("\u00A0a\u00A0").value()).isEqualTo("\u00A0a\u00A0");
    }

    @Test
    void rejectsNullEmptyAndWhitespaceOnly() {
        assertThatThrownBy(() -> TodoTitle.of(null)).isInstanceOf(TodoTitleInvalidException.class);
        assertThatThrownBy(() -> TodoTitle.of("")).isInstanceOf(TodoTitleInvalidException.class);
        assertThatThrownBy(() -> TodoTitle.of(" \t\n ")).isInstanceOf(TodoTitleInvalidException.class);
    }

    @Test
    void acceptsExactlyOneHundredCodePoints() {
        assertThat(TodoTitle.of("a".repeat(100)).value()).hasSize(100);
        assertThatThrownBy(() -> TodoTitle.of("a".repeat(101))).isInstanceOf(TodoTitleInvalidException.class);
    }

    @Test
    void countsCodePointsNotChars() {
        String emoji = "\uD83D\uDE00";

        assertThat(TodoTitle.of(emoji.repeat(100)).value()).hasSize(200);
        assertThatThrownBy(() -> TodoTitle.of(emoji.repeat(101))).isInstanceOf(TodoTitleInvalidException.class);
    }

    @Test
    void rejectsControlCharactersAnywhere() {
        assertThatThrownBy(() -> TodoTitle.of("a\tb")).isInstanceOf(TodoTitleInvalidException.class);
        assertThatThrownBy(() -> TodoTitle.of("a\nb")).isInstanceOf(TodoTitleInvalidException.class);
        assertThatThrownBy(() -> TodoTitle.of("a\u0000")).isInstanceOf(TodoTitleInvalidException.class);
        assertThatThrownBy(() -> TodoTitle.of("\u0085x")).isInstanceOf(TodoTitleInvalidException.class);
    }

    @Test
    void theConstructorRefusesAValueThatWasNotStripped() {
        assertThatThrownBy(() -> new TodoTitle(" a")).isInstanceOf(TodoTitleInvalidException.class);
        assertThatThrownBy(() -> new TodoTitle(null)).isInstanceOf(TodoTitleInvalidException.class);
    }
}
