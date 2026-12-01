package com.lshzzz.mato.service.v2;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class KoreanInitialHintTest {

    @Test
    void usesFirstAnswerContainingHangul() {
        assertThat(KoreanInitialHint.fromAnswers(List.of("Lemon", "레몬", "레몬 사탕"))).isEqualTo("ㄹㅁ");
    }

    @Test
    void keepsCompatibilityInitialsWhitespaceAndPunctuationAndMasksOtherCharacters() {
        assertThat(KoreanInitialHint.fromAnswers(List.of("ㅋㅋ 웃음!")))
            .isEqualTo("ㅋㅋ ㅇㅇ!");
        assertThat(KoreanInitialHint.fromAnswers(List.of("BTS 다이너마이트 2.0 (Remix) ♥")))
            .isEqualTo("*** ㄷㅇㄴㅁㅇㅌ *.* (*****) *");
    }

    @Test
    void treatsCompatibilityInitialOnlyAnswerAsKorean() {
        assertThat(KoreanInitialHint.fromAnswers(List.of("Love", "ㅅㄹ"))).isEqualTo("ㅅㄹ");
    }

    @Test
    void normalizesToNfcAndTrimsBeforeDerivingHint() {
        String decomposed = Normalizer.normalize("  사랑해  ", Normalizer.Form.NFD);

        assertThat(KoreanInitialHint.fromAnswers(List.of("love", decomposed))).isEqualTo("ㅅㄹㅎ");
    }

    @Test
    void returnsNullWhenNoAnswerContainsHangul() {
        assertThat(KoreanInitialHint.fromAnswers(List.of("Lemon", "lemon 2018"))).isNull();
        assertThat(KoreanInitialHint.fromAnswers(Arrays.asList(null, "  "))).isNull();
        assertThat(KoreanInitialHint.fromAnswers(List.of())).isNull();
        assertThat(KoreanInitialHint.fromAnswers(null)).isNull();
    }
}
