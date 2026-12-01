package com.lshzzz.mato.service.v2;

import java.text.Normalizer;
import java.util.List;

/**
 * Derives a Korean initial-consonant (초성) hint from the first answer alias that contains Hangul.
 * Hangul syllables become their initial consonant, existing compatibility initials are kept,
 * whitespace and punctuation are preserved, and every other character is masked with {@code *}.
 */
final class KoreanInitialHint {

    private static final int HANGUL_SYLLABLE_START = 0xAC00;
    private static final int HANGUL_SYLLABLE_END = 0xD7A3;
    private static final int SYLLABLES_PER_INITIAL = 21 * 28;
    private static final String INITIAL_CONSONANTS = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";
    private static final char MASK = '*';

    private KoreanInitialHint() {
    }

    static String fromAnswers(List<String> answers) {
        if (answers == null) {
            return null;
        }

        for (String answer : answers) {
            if (answer == null) {
                continue;
            }
            String normalized = Normalizer.normalize(answer, Normalizer.Form.NFC).trim();
            if (normalized.codePoints().anyMatch(KoreanInitialHint::isHangul)) {
                return toInitialHint(normalized);
            }
        }
        return null;
    }

    private static String toInitialHint(String answer) {
        StringBuilder hint = new StringBuilder(answer.length());
        answer.codePoints().forEach(codePoint -> {
            if (isHangulSyllable(codePoint)) {
                hint.append(INITIAL_CONSONANTS.charAt((codePoint - HANGUL_SYLLABLE_START) / SYLLABLES_PER_INITIAL));
            } else if (isInitialConsonant(codePoint) || isWhitespace(codePoint) || isPunctuation(codePoint)) {
                hint.appendCodePoint(codePoint);
            } else {
                hint.append(MASK);
            }
        });
        String result = hint.toString();
        return result.isBlank() ? null : result;
    }

    private static boolean isHangul(int codePoint) {
        return isHangulSyllable(codePoint) || isInitialConsonant(codePoint);
    }

    private static boolean isHangulSyllable(int codePoint) {
        return codePoint >= HANGUL_SYLLABLE_START && codePoint <= HANGUL_SYLLABLE_END;
    }

    private static boolean isInitialConsonant(int codePoint) {
        return codePoint <= Character.MAX_VALUE && INITIAL_CONSONANTS.indexOf(codePoint) >= 0;
    }

    private static boolean isWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private static boolean isPunctuation(int codePoint) {
        return switch (Character.getType(codePoint)) {
            case Character.CONNECTOR_PUNCTUATION,
                Character.DASH_PUNCTUATION,
                Character.START_PUNCTUATION,
                Character.END_PUNCTUATION,
                Character.INITIAL_QUOTE_PUNCTUATION,
                Character.FINAL_QUOTE_PUNCTUATION,
                Character.OTHER_PUNCTUATION -> true;
            default -> false;
        };
    }
}
