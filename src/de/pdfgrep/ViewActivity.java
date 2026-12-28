package de.pdfgrep;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Zeigt ein PDF, springt zu den Treffern und markiert sie. */
public class ViewActivity extends Activity {
    private volatile boolean closed;
    private PdfView view;
    private TextView info;
    private LinearLayout nav;
    /** Je Treffer: Seite und laufende Nummer auf der Seite. */
    private final List<int[]> hits = new ArrayList<>();
    private int cur;
    private String error;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        PDFBoxResourceLoader.init(getApplicationContext());
        File f = new File(getIntent().getStringExtra("file"));
        String q = Match.query(getIntent().getStringExtra("text"));
        if (b != null) cur = b.getInt("cur");
        LinearLayout root = V.page(this, f.getName(), true);
        TextView ext = V.symbol(this, "↗", "In anderer App öffnen", v -> PdfProvider.open(this, f));
        ext.setTextSize(24);
        ((LinearLayout) root.getChildAt(0)).addView(ext, V.dp(this, 52), V.dp(this, 52));
        view = new PdfView(this, this::showInfo);
        root.addView(view, new LinearLayout.LayoutParams(-1, 0, 1));
        nav = V.box(this, false, 0);
        nav.setBackgroundColor(V.BLUE);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.addView(V.symbol(this, "‹", "Vorheriger Treffer", v -> go(-1)), V.dp(this, 72), V.dp(this, 52));
        info = V.text(this, "Lade …", 16);
        info.setTextColor(Color.WHITE);
        info.setGravity(Gravity.CENTER);
        nav.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        nav.addView(V.symbol(this, "›", "Nächster Treffer", v -> go(1)), V.dp(this, 72), V.dp(this, 52));
        root.addView(nav, -1, -2);
        view.exec.execute(() -> open(f));
        new Thread(null, () -> mark(f, q), "mark", 8 << 20).start();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("cur", cur);
    }

    @Override protected void onDestroy() {
        closed = true;
        view.close();
        super.onDestroy();
    }

    private void ui(Runnable r) { runOnUiThread(() -> { if (!closed) r.run(); }); }

    private void open(File f) {
        ParcelFileDescriptor fd = null;
        try {
            fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer r = new PdfRenderer(fd);
            float[] ratio = new float[r.getPageCount()];
            for (int i = 0; i < ratio.length && !closed; i++)
                try (PdfRenderer.Page p = r.openPage(i)) { ratio[i] = p.getHeight() / (float) Math.max(1, p.getWidth()); }
            view.renderer = r;
            ui(() -> { view.setPages(ratio); jump(); });
        } catch (Exception e) {
            if (fd != null) try { fd.close(); } catch (Exception x) { /* egal */ }
            ui(() -> {
                error = e instanceof SecurityException ? "PDF ist mit Passwort geschützt" : "PDF kann nicht angezeigt werden";
                showInfo();
            });
        }
    }

    /** Treffer suchen, danach ihre Lage auf den Seiten bestimmen (Seite des aktuellen Treffers zuerst). */
    private void mark(File f, String q) {
        try {
            String[] pages = Text.pages(this, f, () -> closed);
            TreeMap<Integer, List<int[]>> found = new TreeMap<>();
            List<int[]> all = new ArrayList<>();
            for (int p = 0; p < pages.length; p++) {
                List<int[]> m = Match.find(pages[p], q);
                if (m.isEmpty()) continue;
                found.put(p, m);
                for (int i = 0; i < m.size(); i++) all.add(new int[]{p, i});
            }
            ui(() -> { hits.addAll(all); cur = Math.max(0, Math.min(cur, hits.size() - 1)); jump(); });
            if (found.isEmpty()) return;
            try (PDDocument d = Text.open(this, f)) {
                for (int p : found.keySet()) {
                    List<float[]> pos = Text.rects(d, p, () -> closed);
                    List<List<RectF>> r = new ArrayList<>();
                    for (int[] m : found.get(p)) r.add(lines(pos, m));
                    ui(() -> {
                        view.marks.put(p, r);
                        if (!hits.isEmpty() && hits.get(cur)[0] == p && !view.touched) jump();
                        view.invalidate();
                    });
                }
            }
        } catch (Throwable e) {
            // Anzeige funktioniert auch ohne Markierungen
        }
    }

    /** Zeichen eines Treffers zu einem Rechteck je Zeile zusammenfassen. */
    private static List<RectF> lines(List<float[]> pos, int[] m) {
        List<RectF> r = new ArrayList<>();
        RectF last = null;
        for (int i = m[0]; i < m[1] && i < pos.size(); i++) {
            float[] c = pos.get(i);
            if (c == null) continue;
            RectF x = new RectF(c[0], c[1], c[2], c[3]);
            boolean same = last != null && (Math.abs(last.centerY() - x.centerY()) < x.height() / 2 && x.left >= last.left
                    || Math.abs(last.centerX() - x.centerX()) < x.width() / 2 && x.height() > 0 && x.top <= last.bottom && x.bottom >= last.top);
            if (same) last.union(x); else r.add(last = x);
        }
        return r;
    }

    private void go(int d) {
        if (hits.isEmpty()) return;
        cur = (cur + d + hits.size()) % hits.size();
        jump();
    }

    private void jump() {
        if (!hits.isEmpty()) view.show(hits.get(cur)[0], hits.get(cur)[1]);
        showInfo();
    }

    private void showInfo() {
        String p = error != null ? error : view.count() == 0 ? "Lade …" : "Seite " + (view.page() + 1) + " / " + view.count();
        info.setText(hits.isEmpty() ? p : "Treffer " + (cur + 1) + " / " + hits.size() + "\n" + p);
    }
}
