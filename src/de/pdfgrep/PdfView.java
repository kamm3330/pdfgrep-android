package de.pdfgrep;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Alle Seiten untereinander, mit Wischen, Zwei-Finger-Zoom und Doppeltippen. */
final class PdfView extends View {
    private static final float MAX = 6, MAX_PIXELS = 7e6f;

    /** Nur dieser Thread benutzt den PdfRenderer (nicht threadsicher). */
    final ExecutorService exec = Executors.newSingleThreadExecutor();
    PdfRenderer renderer;
    /** Seite → Treffer → Rechtecke als Anteil der Seite. */
    final HashMap<Integer, List<List<RectF>>> marks = new HashMap<>();
    boolean touched;

    private final Runnable changed;
    private float[] ratio = new float[0], tops = new float[1]; // tops: bei Zoom 1
    private float zoom = 1, sx, sy;
    private int gap, lastPage = -1, hitPage = -1, hitNr;
    private boolean waiting, scaling;
    private volatile int first, last;
    private volatile boolean closed;
    private final HashMap<Integer, Bitmap> bitmaps = new HashMap<>();
    private final HashSet<Integer> busy = new HashSet<>(), broken = new HashSet<>();
    private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG), white = new Paint(), mark = new Paint(), active = new Paint();
    private final RectF r = new RectF(), m = new RectF();
    private final OverScroller scroller;
    private final GestureDetector gest;
    private final ScaleGestureDetector scale;

    PdfView(Context c, Runnable changed) {
        super(c);
        this.changed = changed;
        gap = V.dp(c, 8);
        setBackgroundColor(0xFF606468);
        white.setColor(Color.WHITE);
        mark.setColor(0x66FFD600);
        active.setColor(0x80FF6D00);
        scroller = new OverScroller(c);
        gest = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { scroller.forceFinished(true); return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                touched = true;
                sx += dx;
                sy += dy;
                moved();
                return true;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                scroller.fling((int) sx, (int) sy, (int) -vx, (int) -vy, 0, (int) maxX(), 0, (int) maxY());
                postInvalidateOnAnimation();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                touched = true;
                zoomTo(zoom > 1.2f ? 1 : 2.5f, e.getX(), e.getY());
                return true;
            }
        });
        scale = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector d) { return scaling = touched = true; }
            @Override public boolean onScale(ScaleGestureDetector d) {
                zoomTo(zoom * d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) { scaling = false; invalidate(); }
        });
    }

    int count() { return ratio.length; }
    int page() { return Math.max(0, lastPage); }

    void setPages(float[] ra) { ratio = ra; layoutPages(); }

    private void layoutPages() {
        tops = new float[ratio.length + 1];
        for (int i = 0; i < ratio.length; i++) tops[i + 1] = tops[i] + getWidth() * ratio[i] + gap;
        moved();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float f = ow > 0 ? w / (float) ow : 1;
        sx *= f;
        sy *= f;
        layoutPages();
        if (waiting) show(hitPage, hitNr);
    }

    /** Zum Treffer springen und ihn hervorheben. */
    void show(int page, int nr) {
        hitPage = page;
        hitNr = nr;
        waiting = getWidth() == 0 || ratio.length == 0;
        if (waiting || page >= ratio.length) return;
        scroller.forceFinished(true);
        touched = false;
        List<List<RectF>> l = marks.get(page);
        sy = tops[page] * zoom;
        if (l != null && nr < l.size() && !l.get(nr).isEmpty()) {
            RectF h = l.get(nr).get(0);
            sy += h.centerY() * getWidth() * ratio[page] * zoom - getHeight() / 3f;
            sx = h.centerX() * getWidth() * zoom - getWidth() / 2f;
        }
        moved();
    }

    private void zoomTo(float z, float fx, float fy) {
        z = Math.max(1, Math.min(MAX, z));
        sx = (sx + fx) * z / zoom - fx;
        sy = (sy + fy) * z / zoom - fy;
        zoom = z;
        moved();
    }

    private float maxX() { return Math.max(0, getWidth() * (zoom - 1)); }
    private float maxY() { return Math.max(0, tops[tops.length - 1] * zoom - getHeight()); }

    private void moved() {
        sx = Math.max(0, Math.min(maxX(), sx));
        sy = Math.max(0, Math.min(maxY(), sy));
        int p = at(sy + getHeight() / 3f);
        if (p != lastPage && ratio.length > 0) { lastPage = p; changed.run(); }
        invalidate();
    }

    private int at(float y) {
        int i = java.util.Arrays.binarySearch(tops, y / zoom);
        return Math.max(0, Math.min(ratio.length - 1, i >= 0 ? i : -i - 2));
    }

    @Override public void computeScroll() {
        if (!scroller.computeScrollOffset()) return;
        touched = true;
        sx = scroller.getCurrX();
        sy = scroller.getCurrY();
        moved();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        scale.onTouchEvent(e);
        if (!scale.isInProgress()) gest.onTouchEvent(e);
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        if (ratio.length == 0 || getWidth() == 0) return;
        int a = at(sy), b = at(sy + getHeight());
        first = a;
        last = b;
        bitmaps.keySet().removeIf(p -> p < a - 1 || p > b + 1);
        for (int p = a; p <= b; p++) {
            float w = getWidth() * zoom, t = tops[p] * zoom - sy;
            r.set(-sx, t, w - sx, t + w * ratio[p]);
            c.drawRect(r, white);
            Bitmap bm = bitmaps.get(p);
            if (bm != null) c.drawBitmap(bm, null, r, img);
            List<List<RectF>> l = marks.get(p);
            if (l != null) for (int i = 0; i < l.size(); i++) for (RectF h : l.get(i)) {
                m.set(r.left + h.left * r.width(), r.top + h.top * r.height(), r.left + h.right * r.width(), r.top + h.bottom * r.height());
                c.drawRect(m, p == hitPage && i == hitNr ? active : mark);
            }
        }
        if (scaling) return;
        for (int p = a; p <= b; p++) request(p);
        if (zoom < 1.5f) { // Nachbarseiten vorausladen
            if (b + 1 < ratio.length) request(b + 1);
            if (a > 0) request(a - 1);
        }
    }

    private void request(int p) {
        float w = getWidth() * zoom, h = w * ratio[p], f = (float) Math.min(1, Math.sqrt(MAX_PIXELS / (w * h)));
        int bw = Math.max(1, Math.round(w * f)), bh = Math.max(1, Math.round(h * f));
        Bitmap old = bitmaps.get(p);
        if (old != null && Math.abs(old.getWidth() - bw) <= 1 || broken.contains(p) || !busy.add(p)) return;
        exec.execute(() -> {
            Bitmap bm = null;
            boolean want = p >= first - 1 && p <= last + 1 && !closed, bad = false;
            if (want) try (PdfRenderer.Page pg = renderer.openPage(p)) {
                bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } catch (Exception | OutOfMemoryError e) {
                bm = null;
                bad = true;
            }
            Bitmap res = bm;
            boolean fail = bad;
            post(() -> {
                busy.remove(p);
                if (fail) broken.add(p);
                if (res != null) bitmaps.put(p, res);
                invalidate();
            });
        });
    }

    void close() {
        closed = true;
        exec.execute(() -> { if (renderer != null) renderer.close(); });
        exec.shutdown();
    }
}
