package com.yt.backend.common;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Fuzzy search khong can thu vien ngoai, bo dau tieng Viet + chiu loi chinh ta (Levenshtein).
 * Port & nang cap tu server/utils/fuzzy.js (Node.js) sang Java Microservices:
 * - "hai huoc" khop "Hài hước"
 * - "dong vatt" khop "động vật"
 * - "meo con" khop "Mèo con dễ thương"
 */
public final class FuzzySearch {

    public static final double MIN_SCORE = 0.5;
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    private FuzzySearch() {}

    /** Chuan hoa chuoi: bo dau tieng Viet, thuong hoa, giu khoang trang don */
    public static String normalize(String text) {
        if (text == null || text.isEmpty()) return "";
        String nfd = Normalizer.normalize(text, Normalizer.Form.NFD);
        String stripped = COMBINING_MARKS.matcher(nfd).replaceAll("")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.ROOT);
        return NON_ALNUM.matcher(stripped).replaceAll(" ").trim();
    }

    /** "Chó HÀI hước #1" -> ["cho", "hai", "huoc", "1"] */
    public static List<String> tokenize(String text) {
        String norm = normalize(text);
        if (norm.isEmpty()) return List.of();
        String[] parts = norm.split(" ");
        List<String> tokens = new ArrayList<>(parts.length);
        for (String p : parts) {
            if (!p.isEmpty()) tokens.add(p);
        }
        return tokens;
    }

    /** So loi chinh ta cho phep theo do dai tu: tu ngan <= 3 phai go dung */
    static int maxTypos(int len) {
        if (len <= 3) return 0;
        if (len <= 6) return 1;
        return 2;
    }

    /**
     * Khoang cach Damerau-Levenshtein (tinh dao 2 ky tu lien ke nhu "bset" <-> "best" la 1 loi)
     * co gioi han, dung som (tra max + 1) neu chac chan vuot nguong.
     */
    static int levenshtein(String a, String b, int max) {
        int la = a.length();
        int lb = b.length();
        if (Math.abs(la - lb) > max) return max + 1;

        int[][] dp = new int[la + 1][lb + 1];
        for (int i = 0; i <= la; i++) dp[i][0] = i;
        for (int j = 0; j <= lb; j++) dp[0][j] = j;

        for (int i = 1; i <= la; i++) {
            int rowMin = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= lb; j++) {
                char cb = b.charAt(j - 1);
                int cost = ca == cb ? 0 : 1;
                int v = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && ca == b.charAt(j - 2) && a.charAt(i - 2) == cb) {
                    v = Math.min(v, dp[i - 2][j - 2] + 1);
                }
                dp[i][j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (rowMin > max) return max + 1;
        }
        return dp[la][lb];
    }

    static double tokenScore(String q, String word) {
        if (q.equals(word)) return 1.0;
        if (word.startsWith(q)) return 0.9;
        if (q.length() >= 3 && word.contains(q)) return 0.75;
        int max = maxTypos(q.length());
        if (max == 0) return 0.0;
        int d = levenshtein(q, word, max);
        return d <= max ? 0.8 - (d - 1) * 0.3 : 0.0;
    }

    /**
     * Diem 0..1 cua `text` so voi query da tokenize.
     * Trung binh diem tot nhat cua tung tu trong query; cong thuong nhe (+0.08) neu khop nguyen cum.
     */
    public static double fuzzyScore(List<String> queryTokens, String text) {
        if (queryTokens == null || queryTokens.isEmpty() || text == null || text.isEmpty()) return 0.0;
        String normText = normalize(text);
        if (normText.isEmpty()) return 0.0;

        String[] words = normText.split(" ");
        double total = 0.0;
        for (String q : queryTokens) {
            double best = 0.0;
            for (String w : words) {
                double s = tokenScore(q, w);
                if (s > best) best = s;
                if (best == 1.0) break;
            }
            total += best;
        }
        double score = total / queryTokens.size();
        if (queryTokens.size() > 1 && score >= MIN_SCORE) {
            String phrase = String.join(" ", queryTokens);
            if (normText.contains(phrase)) {
                score = Math.min(1.0, score + 0.08);
            }
        }
        return score;
    }
}
