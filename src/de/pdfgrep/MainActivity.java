package de.pdfgrep;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.InputType;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ListView;
import android.widget.TextView;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private static final int THREADS = 2;

    private static final class Hit {
        int order, count;
        File file;
        String sub, pages;
        CharSequence snippet;
    }

    private SharedPreferences prefs;
    private File folder;
    private TextView tFolder, status;
    private EditText field;
    private Button go;
    private final List<Hit> hits = new ArrayList<>();
    private final List<String> skipped = new ArrayList<>();
    private String shown = "";     // Suchtext der angezeigten Liste
    private volatile int run;      // Nummer des laufenden Suchlaufs, 0 = keiner
    private int lastRun, total, done;

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return hits.size(); }
        @Override public Object getItem(int i) { return hits.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int i, View v, ViewGroup p) {
            LinearLayout l = (LinearLayout) v;
            if (l == null) {
                l = V.box(MainActivity.this, true, 14);
                l.addView(V.bold(MainActivity.this, "", 17));
                l.addView(V.text(MainActivity.this, "", 13));
                TextView s = V.text(MainActivity.this, "", 15);
                s.setMaxLines(3);
                s.setEllipsize(TextUtils.TruncateAt.END);
                l.addView(s, V.top(MainActivity.this, 3));
            }
            Hit h = hits.get(i);
            ((TextView) l.getChildAt(0)).setText(h.file.getName());
            ((TextView) l.getChildAt(1)).setText((h.sub.isEmpty() ? "" : "📁 " + h.sub + " · ") + h.count + " Treffer · " + h.pages);
            ((TextView) l.getChildAt(2)).setText(h.snippet);
            return l;
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        PDFBoxResourceLoader.init(getApplicationContext());
        prefs = getSharedPreferences("pdfgrep", MODE_PRIVATE);
        LinearLayout root = V.page(this, "pdfgrep", false), top = V.box(this, true, 12);
        root.addView(top, -1, -2);

        LinearLayout c = V.card(this);
        c.addView(V.text(this, "Ordner (mit Unterordnern) – antippen zum Ändern", 13));
        tFolder = V.bold(this, "", 17);
        c.addView(tFolder);
        c.setOnClickListener(v -> pick());
        top.addView(c, -1, -2);

        LinearLayout line = V.box(this, false, 0);
        line.setGravity(Gravity.CENTER_VERTICAL);
        field = new EditText(this);
        field.setHint("Suchtext");
        field.setTextSize(18);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setSelectAllOnFocus(true);
        field.setText(prefs.getString("text", ""));
        field.setOnEditorActionListener((v, id, e) -> { if (e == null || e.getAction() == 0) start(); return true; });
        line.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
        TextView drop = V.text(this, "▼", 18);
        drop.setGravity(Gravity.CENTER);
        drop.setContentDescription("Bisherige Suchen");
        V.ripple(drop);
        drop.setOnClickListener(v -> history());
        line.addView(drop, V.dp(this, 44), V.dp(this, 50));
        go = V.button(this, "Suchen", V.GREEN, v -> { if (run != 0) stop(); else start(); });
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(V.dp(this, 112), V.dp(this, 50));
        gp.leftMargin = V.dp(this, 8);
        line.addView(go, gp);
        top.addView(line, V.top(this, 8));

        status = V.text(this, "", 15);
        status.setOnClickListener(v -> {
            if (!skipped.isEmpty()) new AlertDialog.Builder(this).setTitle("Nicht durchsuchbar")
                    .setMessage(TextUtils.join("\n\n", skipped)).setPositiveButton("OK", null).show();
        });
        top.addView(status, V.top(this, 6));

        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, i, id) -> startActivity(new Intent(this, ViewActivity.class)
                .putExtra("file", hits.get(i).file.getPath()).putExtra("text", shown)));
        list.setOnItemLongClickListener((p, v, i, id) -> { PdfProvider.open(this, hits.get(i).file); return true; });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        String d = prefs.getString("folder", null);
        folder = d == null ? null : new File(d);
        showFolder();
    }

    @Override protected void onDestroy() {
        run = 0;
        super.onDestroy();
    }

    private void showFolder() { tFolder.setText(folder == null ? "Bitte Ordner wählen" : FolderDialog.name(folder)); }

    // ---- Zugriff ----

    private boolean allowed() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void ask() {
        if (Build.VERSION.SDK_INT < 30) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 1);
            return;
        }
        new AlertDialog.Builder(this).setTitle("Zugriff erlauben")
                .setMessage("Damit pdfgrep die PDFs in deinen Ordnern lesen kann, bitte auf der nächsten Seite „Zugriff auf alle Dateien“ "
                        + "einschalten und dann zurückgehen.\n\nDie App verändert keine Dateien und hat keinen Internetzugriff.")
                .setNegativeButton("Abbrechen", null).setPositiveButton("Weiter", (d, i) -> {
                    try {
                        startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:" + getPackageName())), 1);
                    } catch (android.content.ActivityNotFoundException e) {
                        startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), 1);
                    }
                }).show();
    }

    @Override protected void onActivityResult(int q, int r, Intent i) { if (allowed() && folder == null) pick(); }

    @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { if (allowed() && folder == null) pick(); }

    private void pick() {
        if (!allowed()) { ask(); return; }
        new FolderDialog(this, folder, f -> {
            stop();
            folder = f;
            prefs.edit().putString("folder", f.getPath()).apply();
            showFolder();
            hits.clear();
            skipped.clear();
            adapter.notifyDataSetChanged();
            status.setText("");
        });
    }

    // ---- Bisherige Suchen ----

    /** Neueste zuerst. */
    private List<String> searches() {
        List<String> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("searches", "[]"));
            for (int i = 0; i < a.length(); i++) l.add(a.getString(i));
        } catch (JSONException e) {
            // unlesbar: leer anfangen
        }
        String last = prefs.getString("text", ""); // aus Version 1.0
        if (l.isEmpty() && !last.isEmpty()) l.add(last);
        return l;
    }

    private void remember(String text) {
        List<String> l = searches();
        l.removeIf(s -> s.equalsIgnoreCase(text));
        l.add(0, text);
        while (l.size() > 200) l.remove(l.size() - 1);
        prefs.edit().putString("text", text).putString("searches", new JSONArray(l).toString()).apply();
    }

    private void history() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(), 0);
        List<String> l = searches();
        if (l.isEmpty()) { status.setText("Noch keine Suchen gespeichert."); return; }
        List<String> rows = new ArrayList<>(l);
        rows.add("🗑  Liste leeren");
        ListPopupWindow w = new ListPopupWindow(this);
        w.setAnchorView(field);
        w.setWidth(field.getRootView().getWidth() - V.dp(this, 24));
        w.setModal(true);
        w.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows));
        w.setOnItemClickListener((p, v, i, id) -> {
            w.dismiss();
            if (i == l.size()) {
                new AlertDialog.Builder(this).setMessage("Alle gespeicherten Suchen löschen?").setNegativeButton("Abbrechen", null)
                        .setPositiveButton("Löschen", (d, k) -> prefs.edit().remove("searches").remove("text").apply()).show();
                return;
            }
            stop();
            field.setText(l.get(i));
            start();
        });
        w.show();
    }

    // ---- Suche ----

    private void start() {
        String text = field.getText().toString().trim(), q = Match.query(text);
        if (folder == null || !allowed()) { pick(); return; }
        if (q.isEmpty()) { status.setText("Bitte einen Suchtext eingeben."); return; }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(), 0);
        field.clearFocus();
        remember(text);
        if (!folder.isDirectory()) { status.setText("Der Ordner ist nicht erreichbar (SD-Karte entfernt?)."); return; }
        hits.clear();
        skipped.clear();
        adapter.notifyDataSetChanged();
        shown = text;
        total = done = 0;
        int id = run = ++lastRun;
        go.setText("Stopp");
        V.color(go, V.RED);
        status.setText("Suche PDFs …");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        File dir = folder;
        new Thread(() -> {
            List<File> fs = new ArrayList<>();
            collect(dir, fs, id);
            post(id, () -> { total = fs.size(); progress(); });
            AtomicInteger next = new AtomicInteger();
            // Großer Stapel: manche PDFs sind tief verschachtelt
            for (int k = 0; k < THREADS; k++) new Thread(null, () -> {
                int i;
                while (run == id && (i = next.getAndIncrement()) < fs.size()) grep(dir, fs.get(i), i, q, id);
            }, "grep" + k, 8 << 20).start();
        }).start();
    }

    private void post(int id, Runnable r) { runOnUiThread(() -> { if (run == id) r.run(); }); }

    private void collect(File d, List<File> out, int id) {
        File[] fs = run == id ? d.listFiles() : null;
        if (fs == null) return;
        java.util.Arrays.sort(fs, (x, y) -> x.getName().compareToIgnoreCase(y.getName()));
        for (File f : fs) if (f.isFile() && f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) out.add(f);
        for (File f : fs) if (f.isDirectory()) collect(f, out, id);
    }

    private void grep(File dir, File f, int order, String q, int id) {
        Hit h = null;
        String err = null;
        try {
            String[] pages = Text.pages(this, f, () -> run != id);
            boolean empty = true;
            List<Integer> nr = new ArrayList<>();
            for (int p = 0; p < pages.length && run == id; p++) {
                empty &= pages[p].trim().isEmpty();
                List<int[]> m = Match.find(pages[p], q);
                if (m.isEmpty()) continue;
                if (h == null) {
                    h = new Hit();
                    h.snippet = snippet(pages[p], m.get(0));
                }
                h.count += m.size();
                nr.add(p + 1);
            }
            if (empty) err = "kein Text enthalten (nur Bilder/Scan)";
            if (h != null) {
                h.order = order;
                h.file = f;
                String parent = f.getParent();
                h.sub = parent.length() > dir.getPath().length() ? parent.substring(dir.getPath().length() + 1) : "";
                h.pages = "Seite " + TextUtils.join(", ", nr.subList(0, Math.min(8, nr.size()))) + (nr.size() > 8 ? " …" : "");
            }
        } catch (InvalidPasswordException e) {
            err = "mit Passwort geschützt";
        } catch (OutOfMemoryError e) {
            err = "zu groß für den Arbeitsspeicher";
        } catch (Throwable e) {
            err = "beschädigt oder nicht lesbar";
        }
        Hit r = h;
        String s = err == null ? null : f.getName() + "\n" + err;
        post(id, () -> {
            if (r != null) {
                int i = hits.size();
                while (i > 0 && hits.get(i - 1).order > r.order) i--;
                hits.add(i, r);
                adapter.notifyDataSetChanged();
            }
            if (s != null) skipped.add(s);
            done++;
            progress();
        });
    }

    private CharSequence snippet(String t, int[] m) {
        int a = Math.max(0, m[0] - 40), e = Math.min(t.length(), m[1] + 90);
        while (a > 0 && a < m[0] && !Character.isWhitespace(t.charAt(a - 1))) a++;
        String l = (a > 0 ? "… " : "") + t.substring(a, m[0]).replaceAll("\\s+", " "), w = t.substring(m[0], m[1]).replaceAll("\\s+", " ");
        SpannableString s = new SpannableString(l + w + t.substring(m[1], e).replaceAll("\\s+", " "));
        s.setSpan(new BackgroundColorSpan(0xFFFFE082), l.length(), l.length() + w.length(), 0);
        s.setSpan(new ForegroundColorSpan(0xFF000000), l.length(), l.length() + w.length(), 0);
        return s;
    }

    private void progress() {
        String found = hits.isEmpty() ? "nichts gefunden" : hits.size() + (hits.size() == 1 ? " PDF" : " PDFs") + " gefunden";
        if (done < total) { status.setText(done + " von " + total + " durchsucht – " + found); return; }
        finishRun(total == 0 ? "In diesem Ordner sind keine PDFs." : total + " PDFs durchsucht – " + found);
    }

    private void stop() {
        if (run != 0) finishRun("Abgebrochen nach " + done + " von " + total + " PDFs");
    }

    private void finishRun(String s) {
        run = 0;
        go.setText("Suchen");
        V.color(go, V.GREEN);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status.setText(s + (skipped.isEmpty() ? "" : "\n⚠ " + skipped.size() + " nicht durchsuchbar – antippen für Details"));
    }
}
