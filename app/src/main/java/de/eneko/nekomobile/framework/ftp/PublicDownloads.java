package de.eneko.nekomobile.framework.ftp;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Locale;

public final class PublicDownloads {
    private PublicDownloads() {}

    public static String save(Context context, File source) throws IOException {
        String name = source.getName();
        int dot = name.lastIndexOf('.');
        String extension = dot > 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        if (mime == null) mime = "application/octet-stream";
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            File directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            Files.createDirectories(directory.toPath());
            File temporary = File.createTempFile("nekomobile-", ".part", directory);
            try {
                Files.copy(source.toPath(), temporary.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                File target = new File(directory, name);
                for (int i = 1; target.exists(); i++) {
                    String stem = dot > 0 ? name.substring(0, dot) : name;
                    target = new File(directory, stem + " (" + i + ")" + (dot > 0 ? name.substring(dot) : ""));
                }
                Files.move(temporary.toPath(), target.toPath());
                MediaScannerConnection.scanFile(context, new String[]{target.getPath()}, new String[]{mime}, null);
                return target.getName();
            } finally {
                temporary.delete();
            }
        }

        ContentResolver resolver = context.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, name);
        values.put(MediaStore.Downloads.MIME_TYPE, mime);
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        values.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Downloads nicht verfügbar.");
        boolean published = false;
        try {
            try (OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) throw new IOException("Datei in Downloads konnte nicht geöffnet werden.");
                Files.copy(source.toPath(), out);
            }
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0);
            if (resolver.update(uri, values, null, null) != 1) throw new IOException("Speichern in Downloads fehlgeschlagen.");
            published = true;
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                return cursor != null && cursor.moveToFirst() ? cursor.getString(0) : name;
            }
        } finally {
            if (!published) resolver.delete(uri, null, null);
        }
    }
}
