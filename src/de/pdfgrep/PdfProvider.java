package de.pdfgrep;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.widget.Toast;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Locale;

/** Gibt ein einzelnes PDF nur zum Lesen an eine andere App weiter. */
public class PdfProvider extends ContentProvider {
    static void open(Activity a, File f) {
        Uri u = new Uri.Builder().scheme("content").authority("de.pdfgrep.files").path(f.getPath()).build();
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(a, "Keine andere PDF-App installiert", Toast.LENGTH_LONG).show();
        }
    }

    private static boolean pdf(Uri u) { return u.getPath() != null && u.getPath().toLowerCase(Locale.ROOT).endsWith(".pdf"); }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return "application/pdf"; }

    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        if (!"r".equals(mode) || !pdf(u)) throw new FileNotFoundException("Nur Lesen von PDFs");
        return ParcelFileDescriptor.open(new File(u.getPath()), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri u, String[] cols, String s, String[] a, String o) {
        if (cols == null) cols = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        File f = new File(u.getPath());
        Object[] v = new Object[cols.length];
        for (int i = 0; i < v.length; i++)
            v[i] = OpenableColumns.DISPLAY_NAME.equals(cols[i]) ? f.getName() : OpenableColumns.SIZE.equals(cols[i]) ? (Object) f.length() : null;
        MatrixCursor c = new MatrixCursor(cols, 1);
        c.addRow(v);
        return c;
    }

    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
