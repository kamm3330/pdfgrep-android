package de.pdfgrep;

import java.util.List;

public class MatchTest {
    static int n;
    static void t(String text, String q, String... want) {
        List<int[]> l = Match.find(text, Match.query(q));
        StringBuilder b = new StringBuilder();
        for (int[] m : l) b.append('[').append(text, m[0], m[1]).append(']');
        StringBuilder w = new StringBuilder();
        for (String s : want) w.append('[').append(s).append(']');
        if (!b.toString().contentEquals(w)) throw new AssertionError(q + ": " + b + " statt " + w);
        n++;
    }
    public static void main(String[] a) {
        t("Die Rechnung, RECHNUNG und rechnungen", "rechnung", "Rechnung", "RECHNUNG", "rechnung");
        t("ÜBERWEISUNG überweisung", "Überweisung", "ÜBERWEISUNG", "überweisung");
        t("Ü", "U\u0308", "Ü");
        t("eine Kranken-\nversicherung hier", "krankenversicherung", "Kranken-\nversicherung");
        t("eine Kranken\u00AD\nversicherung", "Krankenversicherung", "Kranken\u00AD\nversicherung");
        t("Baden-\nWürttemberg", "baden- württemberg", "Baden-\nWürttemberg");
        t("sehr  geehrte\nDamen", "geehrte damen", "geehrte\nDamen");
        t("a.b axb", "a.b", "a.b");
        t("aaaa", "aa", "aa", "aa");
        t("abc", "   ");
        t("abc", "xyz");
        t("", "x");
        System.out.println(n + " Prüfungen in Ordnung");
    }
}
