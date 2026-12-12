package de.eneko.nekomobile.framework.ftp;

import de.eneko.nekomobile.GlobalConst;

import com.google.common.hash.HashCode;
import com.google.common.hash.Hashing;
import com.google.common.hash.HashingOutputStream;
import com.google.common.io.ByteStreams;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

final class FtpProductionSync {
    private static final String DONE = "XXX_DONE_XXX_";
    private final FtpTransferSession session;
    private final Consumer<String> progress;
    private final Consumer<String> currentFile;
    private int transferred;
    private int archived;
    private int identical;
    private int cleanupWarnings;
    private String lastCleanupWarning;

    FtpProductionSync(FtpTransferSession session, Consumer<String> progress) {
        this(session, progress, ignored -> {});
    }

    FtpProductionSync(FtpTransferSession session, Consumer<String> progress, Consumer<String> currentFile) {
        this.currentFile = currentFile;
        this.session = session;
        this.progress = progress;
    }

    String summary() {
        String counts = transferred + " Datei(en) übertragen, " + archived + " archiviert.";
        if (identical > 0) counts += " Identisch übersprungen: " + identical + ".";
        if (cleanupWarnings == 0) return counts;
        return counts + "\n" + (cleanupWarnings == 1 ? "Hinweis: " : cleanupWarnings + " Hinweise, zuletzt: ")
                + lastCleanupWarning;
    }

    void download(String remote, File local) throws IOException {
        session.inDirectory(remote, FtpTransferSession.DirectoryMode.EXISTING, client -> {
            currentFile.accept("Lese Dateiliste aus " + remote + " …");
            FTPFile[] entries = FtpTransferSession.listFiles(client);
            Files.createDirectories(local.toPath());
            Set<String> completed = new HashSet<>();
            for (FTPFile entry : entries) {
                String name = entry.getName();
                if (GlobalConst.isRetiredTransferFile(name)) continue;
                if (entry.isFile() && name.startsWith(DONE)) {
                    String original = name.substring(DONE.length());
                    FtpUploadDirectory.validatePart(original);
                    completed.add(original);
                    File file = new File(local, original);
                    if (file.isFile()) archive(file);
                }
            }
            for (FTPFile entry : entries) {
                String name = entry.getName();
                if (GlobalConst.isRetiredTransferFile(name)) continue;
                if (!entry.isFile() || name.startsWith(DONE) || completed.contains(name)
                        || isStagingFile(name)) continue;
                FtpUploadDirectory.validatePart(name);
                if (new File(local, name).exists()) continue;
                currentFile.accept("Download: " + name);
                FtpFileDownloader.downloadEntry(client, entry, local, false);
                transferred++;
                progress.accept("Heruntergeladen: " + name);
            }
            return null;
        });
    }

    private void archive(File source) throws IOException {
        File dir = new File(source.getParentFile(), "archive");
        Files.createDirectories(dir.toPath());
        String stamp = new SimpleDateFormat("dd.MM.yyyy_HH", Locale.ROOT).format(new Date(source.lastModified()));
        File target = new File(dir, stamp + "_" + source.getName());
        for (int i = 1; target.exists(); i++) {
            target = new File(dir, stamp + "_" + i + "_" + source.getName());
        }
        Files.move(source.toPath(), target.toPath());
        archived++;
        progress.accept("Archiviert: " + source.getName());
    }

    void upload(String remote, File local, String picturesRoot) throws IOException {
        currentFile.accept("Prüfe lokale Dateien in " + local.getName() + " …");
        if (!local.exists()) return;
        File[] files = local.listFiles(File::isFile);
        if (files == null) throw new IOException("Ordner nicht lesbar: " + local);
        Map<String, Deque<Upload>> folders = new LinkedHashMap<>();
        for (File file : files) {
            String name = file.getName();
            if (GlobalConst.isRetiredTransferFile(name)) continue;
            if (isStagingFile(name) || name.startsWith(DONE)) continue;
            String directory = remote;
            String target = name;
            boolean photo = name.endsWith(".neko.jpg");
            if (photo) {
                String[] parts = name.split("#", -1);
                if (parts.length != 2) throw new IOException("Ungültiger Fotodateiname: " + name);
                directory = picturesRoot;
                for (String part : parts[0].split("@", -1)) {
                    FtpUploadDirectory.validatePart(part);
                    directory += "/" + part;
                }
                target = parts[1];
            }
            FtpUploadDirectory.validatePart(target);
            folders.computeIfAbsent(directory, key -> new ArrayDeque<>()).add(new Upload(file, target, photo));
        }
        for (Map.Entry<String, Deque<Upload>> folder : folders.entrySet()) {
            Deque<Upload> pending = folder.getValue();
            session.inDirectory(folder.getKey(), FtpTransferSession.DirectoryMode.CREATE_IF_MISSING, client -> {
                // Bei einem Wechsel des Datenmodus bleiben bestätigte Dateien aus der Warteschlange.
                while (!pending.isEmpty()) {
                    uploadFile(client, pending.getFirst());
                    pending.removeFirst();
                }
                return null;
            });
        }
    }

    private void uploadFile(FTPClient client, Upload upload) throws IOException {
        currentFile.accept("Prüfe Zieldatei " + upload.name + " …");
        FTPFile match = null;
        for (FTPFile entry : FtpTransferSession.listFiles(client)) {
            if (!entry.isFile() || !entry.getName().contains(upload.name)) continue;
            if (entry.getName().contains(DONE) || match != null) return;
            match = entry;
        }
        String destination = match == null ? upload.name : match.getName();
        FtpUploadDirectory.validatePart(destination);
        boolean same = false;
        if (match != null && match.getSize() == upload.file.length()) {
            currentFile.accept("Vergleiche Inhalt: " + destination);
            same = sameContent(client, destination, upload.file);
        }
        if (same) {
            identical++;
            progress.accept("Identisch übersprungen: " + destination);
        } else {
            currentFile.accept("Upload: " + destination);
            String warning = FtpFileUploader.upload(client, destination, upload.file);
            if (warning != null) {
                cleanupWarnings++;
                lastCleanupWarning = warning;
            }
            transferred++;
            progress.accept("Hochgeladen: " + destination);
        }
        if (upload.photo) Files.delete(upload.file.toPath());
    }

    private static boolean sameContent(FTPClient client, String destination, File local) throws IOException {
        try (HashingOutputStream remote = new HashingOutputStream(Hashing.sha256(), ByteStreams.nullOutputStream())) {
            FtpTransferSession.check(client, client.retrieveFile(destination, remote));
            HashCode localHash = com.google.common.io.Files.asByteSource(local).hash(Hashing.sha256());
            return localHash.equals(remote.hash());
        }
    }

    private static final class Upload {
        final File file;
        final String name;
        final boolean photo;

        Upload(File file, String name, boolean photo) {
            this.file = file;
            this.name = name;
            this.photo = photo;
        }
    }

    private static boolean isStagingFile(String name) {
        return name.endsWith(".part") && (name.startsWith("nekomobile-") || name.startsWith("download-"));
    }
}
