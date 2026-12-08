package com.vesper.home;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Minimal zero-dependency read-only ContentProvider that hands our downloaded VesperHome.apk
 * to Android's package installer via a content:// URI (no AndroidX FileProvider needed).
 */
public final class ApkProvider extends ContentProvider {
    static final String AUTHORITY = "com.vesper.home.apk";
    static final String APK_NAME = "VesperHome.apk";
    static final Uri APK_URI = Uri.parse("content://" + AUTHORITY + "/" + APK_NAME);
    private static final String APK_MIME = "application/vnd.android.package-archive";

    static File apkFile(Context c) {
        File dir = new File(c.getCacheDir(), "update");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, APK_NAME);
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) {
        return isApkUri(uri) ? APK_MIME : null;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        if (!isApkUri(uri)) return null;
        Context c = getContext();
        if (c == null) return null;
        File f = apkFile(c);
        if (!f.exists()) return null;
        String[] cols = projection != null && projection.length > 0
                ? projection
                : new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cur = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = APK_NAME;
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        cur.addRow(row);
        return cur;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!isApkUri(uri) || !"r".equals(mode)) throw new FileNotFoundException("Not allowed");
        Context c = getContext();
        if (c == null) throw new FileNotFoundException("No context");
        File f = apkFile(c);
        if (!f.exists() || !f.isFile()) throw new FileNotFoundException("APK missing");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private static boolean isApkUri(Uri uri) {
        return uri != null && AUTHORITY.equals(uri.getAuthority()) && ("/" + APK_NAME).equals(uri.getPath());
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
}
