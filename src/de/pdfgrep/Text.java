package de.pdfgrep;

import android.content.Context;

import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.pdmodel.PDResources;
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Liest den Text eines PDFs seitenweise und merkt ihn sich im Cache der App. */
final class Text extends PDFTextStripper {
    private static final int VERSION = 2;
    private static final Writer NULL = new Writer() {
        @Override public void write(char[] b, int o, int l) { }
        @Override public void flush() { }
        @Override public void close() { }
    };

    private final BooleanSupplier stop;
    private final String[] pages;
    /** Lage jedes Zeichens {links, oben, rechts, unten} als Anteil der Seite; null, wenn nicht gewünscht. */
    private final List<float[]> rects;
    private StringBuilder cur = new StringBuilder();
    private float w = 1, h = 1;
    private int rot;

    private Text(int n, boolean withRects, BooleanSupplier stop) throws IOException {
        pages = new String[n];
        rects = withRects ? new ArrayList<>() : null;
        this.stop = stop;
    }

    static PDDocument open(Context c, File f) throws IOException {
        return PDDocument.load(f, MemoryUsageSetting.setupMixed(24L << 20).setTempDir(c.getCacheDir()));
    }

    /** Text aller Seiten, wenn möglich aus dem Cache. */
    static String[] pages(Context c, File f, BooleanSupplier stop) throws IOException {
        File cf = cacheFile(c, f);
        String[] p = read(cf, f);
        if (p != null) return p;
        long size = f.length(), time = f.lastModified();
        try (PDDocument d = open(c, f)) {
            Text t = new Text(d.getNumberOfPages(), false, stop);
            t.writeText(d, NULL);
            p = t.pages;
        }
        for (int i = 0; i < p.length; i++) if (p[i] == null) p[i] = "";
        write(cf, p, size, time);
        return p;
    }

    /** Lage aller Zeichen einer Seite (ab 0), passend zum Text aus pages(). */
    static List<float[]> rects(PDDocument d, int page, BooleanSupplier stop) throws IOException {
        Text t = new Text(d.getNumberOfPages(), true, stop);
        t.setStartPage(page + 1);
        t.setEndPage(page + 1);
        t.writeText(d, NULL);
        return t.rects;
    }

    @Override public void processPage(PDPage page) throws IOException {
        if (stop.getAsBoolean()) throw new IOException("abgebrochen");
        super.processPage(new FastPage(page));
    }

    /** PDRectangle rechnet bei jedem Zugriff (je Buchstabe!) über BigDecimal; feste Werte sind um ein Vielfaches schneller. */
    private static final class FastPage extends PDPage {
        private final PDPage page;
        private final PDRectangle crop;

        FastPage(PDPage page) {
            super(page.getCOSObject());
            this.page = page;
            crop = new FastRect(page.getCropBox());
        }
        @Override public PDRectangle getCropBox() { return crop; }
        @Override public PDResources getResources() { return page.getResources(); } // behält den Schriften-Cache
    }

    private static final class FastRect extends PDRectangle {
        private final float x1, y1, x2, y2;

        FastRect(PDRectangle r) {
            super(r.getLowerLeftX(), r.getLowerLeftY(), r.getWidth(), r.getHeight());
            x1 = r.getLowerLeftX();
            y1 = r.getLowerLeftY();
            x2 = r.getUpperRightX();
            y2 = r.getUpperRightY();
        }
        @Override public float getLowerLeftX() { return x1; }
        @Override public float getLowerLeftY() { return y1; }
        @Override public float getUpperRightX() { return x2; }
        @Override public float getUpperRightY() { return y2; }
        @Override public float getWidth() { return x2 - x1; }
        @Override public float getHeight() { return y2 - y1; }
    }

    @Override protected void startPage(PDPage page) {
        cur = new StringBuilder();
        w = page.getCropBox().getWidth();
        h = page.getCropBox().getHeight();
        rot = page.getRotation();
        if (rot % 180 != 0) { float x = w; w = h; h = x; }
    }

    /** Ohne Sortierung zerfällt senkrechter Text in einzelne Buchstaben; mit ihr würden Spalten vermischt – daher je Seite. */
    @Override protected void writePage() throws IOException {
        int all = 0, vertical = 0;
        for (List<TextPosition> l : charactersByArticle) for (TextPosition p : l) {
            all++;
            if ((Math.round(p.getDir()) + rot) % 180 != 0) vertical++;
        }
        setSortByPosition(vertical * 2 > all);
        super.writePage();
    }

    @Override protected void endPage(PDPage page) { pages[getCurrentPageNo() - 1] = cur.toString(); }

    private void add(char c, float[] r) {
        cur.append(c);
        if (rects != null) rects.add(r);
    }

    @Override protected void writeLineSeparator() { add('\n', null); }
    @Override protected void endArticle() { add('\n', null); }
    @Override protected void writeWordSeparator() { add(' ', null); }

    @Override protected void writeString(String text, List<TextPosition> pos) {
        StringBuilder b = new StringBuilder();
        List<TextPosition> at = new ArrayList<>();
        for (TextPosition p : pos) {
            String u = p.getUnicode();
            if (u == null) continue;
            u = Match.nfkc(u);
            b.append(u);
            for (int i = 0; i < u.length(); i++) at.add(p);
        }
        String s = Match.nfkc(text);
        if (s.contentEquals(b) || pos.isEmpty()) {
            for (int i = 0; i < s.length(); i++) add(s.charAt(i), rects == null || pos.isEmpty() ? null : rect(at.get(i)));
        } else { // z. B. umgedrehte Reihenfolge bei Hebräisch/Arabisch: ganzes Wort markieren
            float[] r = rects == null ? null : rect(pos.get(0));
            if (r != null) for (TextPosition p : pos) {
                float[] q = rect(p);
                r = new float[]{Math.min(r[0], q[0]), Math.min(r[1], q[1]), Math.max(r[2], q[2]), Math.max(r[3], q[3])};
            }
            for (int i = 0; i < s.length(); i++) add(s.charAt(i), r);
        }
    }

    private float[] rect(TextPosition p) {
        float x = p.getX(), y = p.getY(), len = p.getWidthDirAdj(), up = Math.max(p.getHeightDir(), 3) * 1.35f, dn = up * .3f;
        float l, t, r, b;
        switch ((Math.round(p.getDir()) - rot + 720) % 360) { // Schreibrichtung, wie sie auf dem Schirm erscheint
            case 90: l = x - up; r = x + dn; t = y - len; b = y; break;
            case 180: l = x - len; r = x; t = y - dn; b = y + up; break;
            case 270: l = x - dn; r = x + up; t = y; b = y + len; break;
            default: l = x; r = x + len; t = y - up; b = y + dn;
        }
        return new float[]{l / w, t / h, r / w, b / h};
    }

    // ---- Cache ----

    private static File cacheFile(Context c, File f) throws IOException {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(f.getPath().getBytes(StandardCharsets.UTF_8)))
                b.append(String.format("%02x", x));
            File d = new File(c.getCacheDir(), "text");
            d.mkdirs();
            return new File(d, b.toString());
        } catch (java.security.GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    private static String[] read(File cf, File f) {
        if (!cf.exists()) return null;
        try (DataInputStream i = new DataInputStream(new BufferedInputStream(new FileInputStream(cf)))) {
            if (i.readInt() != VERSION || i.readLong() != f.length() || i.readLong() != f.lastModified()) return null;
            String[] p = new String[i.readInt()];
            for (int k = 0; k < p.length; k++) {
                byte[] b = new byte[i.readInt()];
                i.readFully(b);
                p[k] = new String(b, StandardCharsets.UTF_8);
            }
            return p;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static void write(File cf, String[] p, long size, long time) {
        try {
            File t = File.createTempFile("neu", null, cf.getParentFile());
            try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(t)))) {
                o.writeInt(VERSION);
                o.writeLong(size);
                o.writeLong(time);
                o.writeInt(p.length);
                for (String s : p) {
                    byte[] b = s.getBytes(StandardCharsets.UTF_8);
                    o.writeInt(b.length);
                    o.write(b);
                }
            } catch (IOException e) {
                t.delete();
                return;
            }
            if (!t.renameTo(cf)) t.delete();
        } catch (IOException e) {
            // ohne Cache geht es auch, nur langsamer
        }
    }
}
