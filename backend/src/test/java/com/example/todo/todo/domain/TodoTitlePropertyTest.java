package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.todo.todo.exception.TodoTitleInvalidException;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/** TODO-R1 over generated input. */
class TodoTitlePropertyTest {

    /** 1 to 100 code points, surrogate pairs included, no whitespace at either end and no control characters. */
    @Provide
    Arbitrary<String> validTitles() {
        Arbitrary<String> codePoint = Arbitraries.oneOf(
                Arbitraries.chars().range('!', '~').map(String::valueOf),
                Arbitraries.chars().range('ぁ', 'ん').map(String::valueOf),
                Arbitraries.of("😀", "𠮷", "漢"));
        return codePoint
                .list()
                .ofMinSize(1)
                .ofMaxSize(TodoTitle.MAX_CODE_POINTS)
                .map(cps -> String.join("", cps));
    }

    @Provide
    Arbitrary<String> whitespace() {
        return Arbitraries.strings().withChars(' ', '\t', '\n', '　').ofMaxLength(5);
    }

    @Provide
    Arbitrary<Character> controlCharacters() {
        return Arbitraries.chars().range('\u0000', '\u001f').range('\u007f', '\u009f');
    }

    @Property
    void validTitlesParseToThemselves(@ForAll("validTitles") String title) {
        assertThat(TodoTitle.parse(title).value()).isEqualTo(title);
    }

    @Property
    void surroundingWhitespaceIsIgnored(
            @ForAll("validTitles") String title,
            @ForAll("whitespace") String before,
            @ForAll("whitespace") String after) {
        assertThat(TodoTitle.parse(before + title + after)).isEqualTo(TodoTitle.parse(title));
    }

    @Property
    void aControlCharacterInsideIsRejected(
            @ForAll("validTitles") String head,
            @ForAll("controlCharacters") char control,
            @ForAll("validTitles") String tail) {
        assertThatThrownBy(() -> TodoTitle.parse(head + control + tail)).isInstanceOf(TodoTitleInvalidException.class);
    }

    @Property
    void moreThanOneHundredCodePointsIsRejected(@ForAll("validTitles") String title) {
        String tooLong = title + "x".repeat(TodoTitle.MAX_CODE_POINTS);
        assertThatThrownBy(() -> TodoTitle.parse(tooLong)).isInstanceOf(TodoTitleInvalidException.class);
    }

    @Property
    void anyAcceptedInputSatisfiesTheRule(@ForAll String raw) {
        TodoTitle title;
        try {
            title = TodoTitle.parse(raw);
        } catch (TodoTitleInvalidException rejected) {
            return;
        }
        String value = title.value();
        assertThat(value.codePointCount(0, value.length())).isBetween(1, TodoTitle.MAX_CODE_POINTS);
        assertThat(value).isEqualTo(raw.strip());
        assertThat(value.codePoints().noneMatch(Character::isISOControl)).isTrue();
    }

    @Property
    void parsingIsIdempotent(@ForAll("validTitles") String title, @ForAll("whitespace") String padding) {
        TodoTitle once = TodoTitle.parse(padding + title + padding);
        assertThat(TodoTitle.parse(once.value())).isEqualTo(once);
    }
}
