package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.todo.exception.TodoTitleInvalidException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TodoTitleUnitTest {

    @Test
    void stripsSurroundingWhitespaceIncludingFullWidthSpaces() {
        assertThat(TodoTitle.parse(" 　牛乳を買う\t ").value()).isEqualTo("牛乳を買う");
    }

    @Test
    void acceptsOneCodePoint() {
        assertThat(TodoTitle.parse("a").value()).isEqualTo("a");
    }

    @Test
    void acceptsOneHundredCodePointsEvenWhenTheyAreSurrogatePairs() {
        String hundredEmoji = "😀".repeat(100);
        assertThat(hundredEmoji.length()).isEqualTo(200);
        assertThat(TodoTitle.parse(hundredEmoji).value()).isEqualTo(hundredEmoji);
    }

    @Test
    void rejectsOneHundredAndOneCodePoints() {
        assertThatThrownBy(() -> TodoTitle.parse("あ".repeat(101))).isInstanceOf(TodoTitleInvalidException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "　　"})
    void rejectsMissingOrBlankInput(String raw) {
        assertThatThrownBy(() -> TodoTitle.parse(raw)).isInstanceOf(TodoTitleInvalidException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\nb", "a\tb", "a\u0000b", "a\u007fb", "a\u0085b"})
    void rejectsControlCharactersInside(String raw) {
        assertThatThrownBy(() -> TodoTitle.parse(raw)).isInstanceOf(TodoTitleInvalidException.class);
    }

    @Test
    void constructorRejectsUnstrippedValues() {
        assertThatThrownBy(() -> new TodoTitle(" a")).isInstanceOf(TodoTitleInvalidException.class);
    }
}
