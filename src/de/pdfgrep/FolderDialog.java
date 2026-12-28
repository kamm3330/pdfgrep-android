package de.pdfgrep;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Environment;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** Ordnerauswahl auf internem Speicher, SD-Karte und USB-Stick. */
final class FolderDialog {
    private final Activity a;
    private final List<File> roots;
    private final LinearLayout list;
    private final AlertDialog dlg;
    private File dir;

    FolderDialog(Activity a, File start, Consumer<File> done) {
        this.a = a;
        roots = roots();
        list = V.box(a, true, 8);
        ScrollView sc = new ScrollView(a);
        sc.addView(list);
        dlg = new AlertDialog.Builder(a).setTitle(" ").setView(sc).setNegativeButton("Abbrechen", null)
                .setPositiveButton("Diesen Ordner", (d, i) -> { if (dir != null) done.accept(dir); }).create();
        dlg.show();
        load(start != null && start.isDirectory() ? start : roots.get(0));
    }

    private List<File> roots() {
        List<File> r = new ArrayList<>();
        r.add(Environment.getExternalStorageDirectory());
        for (File f : a.getExternalFilesDirs(null)) {
            int i = f == null ? -1 : f.getPath().indexOf("/Android/");
            if (i > 0 && !r.contains(new File(f.getPath().substring(0, i)))) r.add(new File(f.getPath().substring(0, i)));
        }
        return r;
    }

    static String name(File f) {
        String root = Environment.getExternalStorageDirectory().getPath(), p = f.getPath();
        if (p.equals(root)) return "Interner Speicher";
        return p.startsWith(root + "/") ? p.substring(root.length() + 1) : p.replaceFirst("^/storage/", "");
    }

    private void load(File d) {
        dir = d;
        list.removeAllViews();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(d != null);
        if (d == null) {
            dlg.setTitle("Speicher wählen");
            for (File f : roots) row("💾  " + name(f), f);
            return;
        }
        dlg.setTitle(name(d));
        if (!roots.contains(d)) row("⬆  Übergeordneter Ordner", d.getParentFile());
        else if (roots.size() > 1) row("⬆  Speicher wechseln", null);
        File[] fs = d.listFiles(f -> f.isDirectory() && !f.isHidden());
        if (fs == null) fs = new File[0];
        Arrays.sort(fs, (x, y) -> x.getName().compareToIgnoreCase(y.getName()));
        for (File f : fs) row("📁  " + f.getName(), f);
        if (fs.length == 0) list.addView(V.text(a, "Keine Unterordner", 15), V.top(a, 12));
    }

    private void row(String s, File f) {
        TextView t = V.text(a, s, 17);
        int p = V.dp(a, 12);
        t.setPadding(p, p, p, p);
        V.ripple(t);
        t.setOnClickListener(v -> load(f));
        list.addView(t, -1, -2);
    }
}
