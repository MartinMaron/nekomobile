package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

final class FtpProductionSync {
    private static final String DONE = "XXX_DONE_XXX_";
    private final FtpTransferSession session;
    private final Consumer<String> progress;
    private int transferred;
    private int archived;

    FtpProductionSync(FtpTransferSession session, Consumer<String> progress) {
        this.session = session;
        this.progress = progress;
    }

    String summary() {
        return transferred + " Datei(en) übertragen, " + archived + " archiviert.";
    }

    void download(String remote, File local) throws IOException {
        session.inDirectory(remote, FtpTransferSession.DirectoryMode.EXISTING, client -> {
            FTPFile[] entries = FtpTransferSession.listFiles(client);
            Files.createDirectories(local.toPath());
            Set<String> completed = new HashSet<>();
            for (FTPFile entry : entries) {
                String name = entry.getName();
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
                if (!entry.isFile() || name.startsWith(DONE) || completed.contains(name)
                        || isStagingFile(name)) continue;
                FtpUploadDirectory.validatePart(name);
                if (new File(local, name).exists()) continue;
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
        if (!local.exists()) return;
        File[] files = local.listFiles(File::isFile);
        if (files == null) throw new IOException("Ordner nicht lesbar: " + local);
        for (File file : files) {
            String name = file.getName();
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
            String filename = target;
            String uploaded = session.inDirectory(directory, FtpTransferSession.DirectoryMode.CREATE_IF_MISSING,
                    client -> {
                        String match = null;
                        for (FTPFile entry : FtpTransferSession.listFiles(client)) {
                            if (!entry.isFile() || !entry.getName().contains(filename)) continue;
                            if (entry.getName().contains(DONE) || match != null) return null;
                            match = entry.getName();
                        }
                        String destination = match == null ? filename : match;
                        FtpUploadDirectory.validatePart(destination);
                        FtpFileUploader.upload(client, destination, file);
                        return destination;
                    });
            if (uploaded == null) continue;
            transferred++;
            progress.accept("Hochgeladen: " + uploaded);
            if (photo) Files.delete(file.toPath());
        }
    }

    private static boolean isStagingFile(String name) {
        return name.endsWith(".part") && (name.startsWith("nekomobile-") || name.startsWith("download-"));
    }
}
