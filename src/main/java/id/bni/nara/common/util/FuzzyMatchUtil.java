package id.bni.nara.common.util;

import java.util.Collection;
import java.util.Optional;

/**
 * Edit-distance helpers shared by the assistant's rule-based NLU (keyword typo normalization and
 * recipient name matching).
 */
public final class FuzzyMatchUtil {

    private FuzzyMatchUtil() {
    }

    /** Classic Levenshtein distance (insert / delete / substitute, each cost 1). */
    public static int levenshtein(String s1, String s2) {
        int[] prev = new int[s2.length() + 1];
        for (int j = 0; j <= s2.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= s1.length(); i++) {
            int[] curr = new int[s2.length() + 1];
            curr[0] = i;
            for (int j = 1; j <= s2.length(); j++) {
                int cost = (s1.charAt(i - 1) == s2.charAt(j - 1)) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            prev = curr;
        }
        return prev[s2.length()];
    }

    /**
     * Optimal-string-alignment distance: Levenshtein plus adjacent transposition at cost 1,
     * so the common keyboard slip "trasnfer" is one edit away from "transfer".
     */
    public static int osaDistance(String a, String b) {
        int n = a.length();
        int m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) d[i][0] = i;
        for (int j = 0; j <= m; j++) d[0][j] = j;
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, d[i - 2][j - 2] + 1);
                }
                d[i][j] = v;
            }
        }
        return d[n][m];
    }

    /**
     * Returns the single lexicon word within {@code maxDistance} OSA edits of {@code token}.
     * Empty when nothing is close enough or when two different words tie for the best distance
     * (ambiguous typos are left untouched rather than guessed).
     */
    public static Optional<String> closestUnique(String token, Collection<String> lexicon, int maxDistance) {
        String best = null;
        int bestDist = Integer.MAX_VALUE;
        boolean tie = false;
        for (String word : lexicon) {
            if (Math.abs(word.length() - token.length()) > maxDistance) {
                continue;
            }
            int dist = osaDistance(token, word);
            if (dist > maxDistance) {
                continue;
            }
            if (dist < bestDist) {
                best = word;
                bestDist = dist;
                tie = false;
            } else if (dist == bestDist && !word.equals(best)) {
                tie = true;
            }
        }
        return (best == null || tie) ? Optional.empty() : Optional.of(best);
    }
}
