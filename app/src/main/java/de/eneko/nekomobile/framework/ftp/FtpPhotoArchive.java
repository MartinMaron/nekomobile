package de.eneko.nekomobile.framework.ftp;

import android.content.Context;

import org.apache.commons.net.ftp.FTPFile;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.eneko.nekomobile.CredentialStore;
import de.eneko.nekomobile.controllers.ApartmentPhotos;

public final class FtpPhotoArchive {
    public static final String ROOT = "/Bilder";
    // IIS LIST: Nach der rechtsbündigen Dateigröße folgt genau ein Trennzeichen.
    private static final Pattern IIS_FILE = Pattern.compile(
            "^\\d{2}-\\d{2}-\\d{2,4}\\s+\\d{1,2}:\\d{2}(?:AM|PM)?\\s+\\d+ (.+)$", Pattern.CASE_INSENSITIVE);
    private final Context context;

    public FtpPhotoArchive(Context context) {
        this.context = context.getApplicationContext();
    }

    private FtpTransferSession session() throws IOException {
        CredentialStore credentials = CredentialStore.ftp(context);
        return new FtpTransferSession(FTPManager.DEFAULT_HOST, FTPManager.DEFAULT_PORT,
                credentials.user, credentials.password);
    }

    public List<Entry> list(List<String> folders) throws IOException {
        return session().inDirectory(path(folders), FtpTransferSession.DirectoryMode.EXISTING,
                client -> entries(FtpTransferSession.listFiles(client), folders.isEmpty()));
    }

    public File preview(List<String> folders, Entry photo) throws IOException {
        if (folders.isEmpty() || photo.folder || !safeName(photo.name)) throw new IOException("Ungültige Bildauswahl");
        String directory = path(folders);
        File file = File.createTempFile("ftp-bild-", ".tmp", context.getCacheDir());
        try {
            session().inDirectory(directory, FtpTransferSession.DirectoryMode.EXISTING, client -> {
                // Ein absoluter RETR-Pfad bewahrt auch Leerzeichen am Anfang des Dateinamens.
                FtpFileDownloader.retrieve(client, directory + "/" + photo.name, photo.size, file);
                return null;
            });
            return file;
        } catch (IOException | RuntimeException e) {
            file.delete();
            throw e;
        }
    }

    static String path(List<String> folders) throws IOException {
        StringBuilder path = new StringBuilder(ROOT);
        for (String folder : folders) {
            if (!safeName(folder)) throw new IOException("Ungültiger Ordnername");
            path.append('/').append(folder);
        }
        return path.toString();
    }

    private static boolean safeName(String name) {
        return name != null && !name.isEmpty() && !name.equals(".") && !name.equals("..")
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.chars().noneMatch(c -> c < 32 || c == 127);
    }

    // Commons Net liefert die Namen mit der Standardkodierung ISO-8859-1.
    // CWD und RETR erhalten diese Zeichen unverändert. Nur die Anzeige dekodiert UTF-8.
    public static String displayName(String name) {
        if (name.chars().anyMatch(c -> c > 255)) return name;
        String utf8 = new String(name.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
        return utf8.indexOf('\uFFFD') < 0 ? utf8 : name;
    }

    static List<Entry> entries(FTPFile[] files, boolean addressesOnly) {
        List<Entry> entries = new ArrayList<>();
        for (FTPFile file : files) {
            if (file == null) continue;
            String name = archiveName(file);
            if (!safeName(name)) continue;
            if (file.isDirectory() || (!addressesOnly && file.isFile() && isImage(name))) {
                entries.add(new Entry(file, name));
            }
        }
        entries.sort((a, b) -> a.folder == b.folder ? a.display.compareToIgnoreCase(b.display) : a.folder ? -1 : 1);
        return entries;
    }

    private static String archiveName(FTPFile file) {
        String parsed = file.getName();
        if (file.isFile() && file.getRawListing() != null) {
            Matcher line = IIS_FILE.matcher(file.getRawListing());
            if (line.matches() && line.group(1).trim().equals(parsed)) return line.group(1);
        }
        return parsed;
    }

    private static boolean isImage(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp");
    }

    public static final class Entry {
        public final String name;
        public final boolean folder;
        private final String display;
        private final long size;

        private Entry(FTPFile file, String name) {
            this.name = name;
            display = displayName(name).trim();
            folder = file.isDirectory();
            size = file.getSize();
        }

        public boolean matches(String query) {
            String address = display.toLowerCase(Locale.GERMAN).replace("ß", "ss");
            for (String word : query.trim().toLowerCase(Locale.GERMAN).replace("ß", "ss").split("\\s+")) {
                if (!address.contains(word)) return false;
            }
            return true;
        }

        public String label() {
            if (folder) return display;
            String stem = display.substring(0, display.lastIndexOf('.'));
            if (stem.endsWith(".neko")) stem = stem.substring(0, stem.length() - 5);
            String details = stem.substring(stem.lastIndexOf('#') + 1);
            String meter = ApartmentPhotos.meterCaption(details);
            if (!meter.isEmpty()) return meter;
            int firstField = details.indexOf('@');
            return firstField > 0 ? details.substring(0, firstField) : details.replace('_', ' ');
        }
    }
}
