package de.pdfgrep;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Suche ohne Groß-/Kleinschreibung; findet auch über Zeilenumbrüche und Silbentrennung hinweg. */
final class Match {
    private Match() { }

    /** Text in durchsuchbarer Form, map[i] = Stelle im Original. */
    private static final class Norm {
        final StringBuilder s = new StringBuilder();
        int[] map;
    }

    /** Einheitliche Zeichen: ü aus u+¨, ﬁ-Ligatur als f+i, geschützte Leerzeichen als Leerzeichen. */
    static String nfkc(String s) { return Normalizer.normalize(s, Normalizer.Form.NFKC); }

    private static char fold(char c) { return Character.toLowerCase(Character.toUpperCase(c)); }

    private static boolean space(char c) { return Character.isWhitespace(c) || Character.isSpaceChar(c); }

    private static Norm norm(String t, boolean join) {
        Norm n = new Norm();
        int len = t.length();
        n.map = new int[len];
        for (int i = 0; i < len; i++) {
            char c = t.charAt(i);
            if (join && (c == '-' || c == '\u2010' || c == '\u00AD')) {
                int j = i + 1;
                boolean nl = false;
                while (j < len && space(t.charAt(j))) nl |= t.charAt(j++) == '\n';
                if (nl && j < len && Character.isLowerCase(t.charAt(j))) { i = j - 1; continue; }
            }
            if (c == '\u00AD') continue;
            if (space(c)) {
                if (n.s.length() == 0 || n.s.charAt(n.s.length() - 1) == ' ') continue;
                c = ' ';
            }
            n.map[n.s.length()] = i;
            n.s.append(fold(c));
        }
        return n;
    }

    static String query(String q) { return norm(nfkc(q), false).s.toString().trim(); }

    /** Fundstellen {Anfang, Ende} im Seitentext. q muss aus query() stammen. */
    static List<int[]> find(String text, String q) {
        TreeMap<Integer, Integer> hits = new TreeMap<>();
        if (!q.isEmpty()) for (int v = 0; v < 2; v++) {
            Norm n = norm(text, v == 1);
            for (int i = n.s.indexOf(q); i >= 0; i = n.s.indexOf(q, i + q.length()))
                hits.putIfAbsent(n.map[i], n.map[i + q.length() - 1] + 1);
        }
        List<int[]> r = new ArrayList<>();
        int end = 0;
        for (Map.Entry<Integer, Integer> e : hits.entrySet()) {
            if (e.getKey() < end) continue;
            end = e.getValue();
            r.add(new int[]{e.getKey(), end});
        }
        return r;
    }
}
