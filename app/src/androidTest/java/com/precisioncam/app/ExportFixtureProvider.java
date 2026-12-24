package com.precisioncam.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** Controlled document-URI/seekable-FD fixture, NOT a full SAF picker/provider qualification.
 * Lives in the test APK's own sandbox. Only same-certificate callers and UUID fixture files.
 * Java/framework-only so its separate provider process needs no target APK Kotlin classes. */
public final class ExportFixtureProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    private File fixture(Uri uri) {
        if (getContext().getPackageManager().checkSignatures(Binder.getCallingUid(), getContext().getApplicationInfo().uid)
                != PackageManager.SIGNATURE_MATCH) throw new SecurityException("Test certificate required");
        if (uri.getPathSegments().size() != 2 || !"document".equals(uri.getPathSegments().get(0))
                || !uri.getLastPathSegment().matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.mp4"))
            throw new IllegalArgumentException("Expected fixture identifier");
        File directory = new File(getContext().getCacheDir(), "p24-export-fixtures");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IllegalStateException("Fixture storage unavailable");
        return new File(directory, uri.getLastPathSegment());
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(fixture(uri), ParcelFileDescriptor.parseMode(mode));
    }
    @Override public String getType(Uri uri) { fixture(uri); return "video/mp4"; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        File file = fixture(uri);
        MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{file.getName(), file.length()}); return cursor;
    }
    @Override public int delete(Uri uri, String selection, String[] args) { return fixture(uri).delete() ? 1 : 0; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("Fixture openFile only"); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException("Fixture openFile only"); }
}
