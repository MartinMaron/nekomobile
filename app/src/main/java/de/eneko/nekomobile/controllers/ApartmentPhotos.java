package de.eneko.nekomobile.controllers;

import android.media.ExifInterface;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ApartmentPhotos {
    private final File directory;
    private final String addressPrefix;
    private final String prefix;
    private final String alarmPrefix;

    public ApartmentPhotos(File directory, String address, String apartment) {
        this.directory = directory;
        addressPrefix = address + "@";
        prefix = addressPrefix + apartment.replace('.', '_') + "#";
        // Rauchmelder-Wartung verwendet die Lage einschließlich der Punkte.
        alarmPrefix = address + "@" + apartment + "#RWM@";
    }

    private boolean matches(String name) {
        return name.endsWith(".neko.jpg") && (name.startsWith(prefix) || name.startsWith(alarmPrefix));
    }

    public String caption(File file) {
        String name = file.getName();
        int separator = name.startsWith(prefix) ? prefix.length() - 1 : alarmPrefix.length() - "#RWM@".length();
        String apartment = name.substring(addressPrefix.length(), separator).split(" ", 2)[0];
        String title = "Wohnung " + apartment;
        String meter = meterCaption(name.substring(separator + 1));
        return meter.isEmpty() ? title : title + "\n" + meter;
    }

    public static String meterCaption(String filename) {
        String[] parts = filename.split("@", -1);
        if (parts.length >= 5 && ("_PHOTO".equals(parts[1]) || "_WECHSEL".equals(parts[1]))
                && ("ALT".equals(parts[2]) || "NEU".equals(parts[2])) && !parts[3].isEmpty()) {
            String state = "ALT".equals(parts[2]) ? "Alt" : "Neu";
            return parts[0] + " " + parts[3] + " · " + state;
        }
        if (parts.length >= 3 && "RWM".equals(parts[0]) && !parts[1].isEmpty()) {
            return "RWM " + parts[1];
        }
        return "";
    }

    public List<File> list() throws IOException {
        List<File> photos = new ArrayList<>();
        if (!directory.exists()) return photos;
        File[] entries = directory.listFiles((dir, name) -> matches(name));
        if (entries == null) throw new IOException("Bilderordner nicht lesbar");
        for (File file : entries) {
            if (isPhoto(file)) photos.add(file);
        }
        photos.sort(Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
        return photos;
    }

    private boolean isPhoto(File file) {
        return directory.equals(file.getParentFile()) && matches(file.getName())
                && !Files.isSymbolicLink(file.toPath()) && file.isFile() && file.length() > 0;
    }

    private void requirePhoto(File file) throws IOException {
        if (!isPhoto(file)) throw new IOException("Foto nicht mehr verfügbar");
    }

    public void delete(File file) throws IOException {
        requirePhoto(file);
        Files.delete(file.toPath());
    }

    public void rotateRight(File file) throws IOException {
        requirePhoto(file);
        long modified = file.lastModified();
        long length = file.length();
        // FTP überspringt Dateien dieses temporären Formats.
        File edited = File.createTempFile("nekomobile-", ".part", directory);
        try {
            Files.copy(file.toPath(), edited.toPath(), StandardCopyOption.REPLACE_EXISTING);
            ExifInterface exif = new ExifInterface(edited.getPath());
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(rotatedOrientation(orientation)));
            exif.saveAttributes();
            requirePhoto(file);
            if (file.lastModified() != modified || file.length() != length) {
                throw new IOException("Foto wurde inzwischen geändert");
            }
            Files.move(edited.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            edited.delete();
        }
    }

    static int rotatedOrientation(int orientation) {
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: return ExifInterface.ORIENTATION_TRANSVERSE;
            case ExifInterface.ORIENTATION_ROTATE_180: return ExifInterface.ORIENTATION_ROTATE_270;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL: return ExifInterface.ORIENTATION_TRANSPOSE;
            case ExifInterface.ORIENTATION_TRANSPOSE: return ExifInterface.ORIENTATION_FLIP_HORIZONTAL;
            case ExifInterface.ORIENTATION_ROTATE_90: return ExifInterface.ORIENTATION_ROTATE_180;
            case ExifInterface.ORIENTATION_TRANSVERSE: return ExifInterface.ORIENTATION_FLIP_VERTICAL;
            case ExifInterface.ORIENTATION_ROTATE_270: return ExifInterface.ORIENTATION_NORMAL;
            default: return ExifInterface.ORIENTATION_ROTATE_90;
        }
    }
}
