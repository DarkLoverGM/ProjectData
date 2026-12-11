package com.yt.backend.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FuzzySearchTest {

    @Test
    void tokenizeStripsVietnameseDiacriticsAndSpecialChars() {
        assertEquals(List.of("cho", "hai", "huoc", "1"), FuzzySearch.tokenize("Chó HÀI hước #1!"));
        assertEquals(List.of("dong", "vat", "hoang", "da"), FuzzySearch.tokenize("Động vật hoang dã"));
    }

    @Test
    void fuzzyScoreMatchesAccentsPrefixesAndTypos() {
        double accentFree = FuzzySearch.fuzzyScore(FuzzySearch.tokenize("hai huoc"), "Video Hài hước cực mạnh");
        assertTrue(accentFree >= 0.95, "Accent-insensitive query should score high: " + accentFree);

        double typo = FuzzySearch.fuzzyScore(FuzzySearch.tokenize("dong vatt"), "Thế giới động vật hoang dã");
        assertTrue(typo >= FuzzySearch.MIN_SCORE, "Typo query should match: " + typo);

        double transposition = FuzzySearch.fuzzyScore(FuzzySearch.tokenize("bset dogg"), "Best Dog Memes");
        assertTrue(transposition >= 0.75, "Transposition typo should match: " + transposition);

        double prefix = FuzzySearch.fuzzyScore(FuzzySearch.tokenize("am nha"), "Âm nhạc thư giãn 2026");
        assertTrue(prefix >= 0.85, "Prefix query should score high: " + prefix);

        double unrelated = FuzzySearch.fuzzyScore(FuzzySearch.tokenize("lap trinh java"), "Món ăn ngon cuối tuần");
        assertTrue(unrelated < FuzzySearch.MIN_SCORE, "Unrelated text should stay below threshold: " + unrelated);
    }
}
