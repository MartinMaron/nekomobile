package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public final class FtpFileDownloader {
    public File download(String host, int port, String user, String password,
                         String remoteDirectory, String filename, File destination) throws IOException {
        return FtpTransferSession.transfer(host, port, user, password, remoteDirectory, filename,
                FtpTransferSession.DirectoryMode.EXISTING, client -> download(client, filename, destination));
    }

    private File download(FTPClient client, String filename, File destination) throws IOException {
        for (FTPFile entry : FtpTransferSession.listFiles(client)) {
            if (entry.isFile() && filename.equals(entry.getName())) {
                return downloadEntry(client, entry, destination, true);
            }
        }
        throw new IOException("Datei fehlt: " + filename);
    }

    static void retrieve(FTPClient client, String filename, long size, File target) throws IOException {
        try (FileOutputStream out = new FileOutputStream(target)) {
            FtpTransferSession.check(client, client.retrieveFile(filename, out));
        }
        if (size >= 0 && target.length() != size) {
            throw new IOException("Erwartet: " + size + " Bytes, empfangen: " + target.length());
        }
    }

    static File downloadEntry(FTPClient client, FTPFile selected, File destination, boolean replace) throws IOException {
        String filename = selected.getName();
        File temporary = null;
        String step = "Lokaler Zielordner";
        try {
            Files.createDirectories(destination.toPath());
            temporary = File.createTempFile("download-", ".part", destination);
            step = "Übertragung von " + filename;
            retrieve(client, filename, selected.getSize(), temporary);
            step = "Lokales Speichern";
            File result = new File(destination, filename);
            if (replace) {
                Files.move(temporary.toPath(), result.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(temporary.toPath(), result.toPath());
            }
            return result;
        } catch (IOException ex) {
            throw new FtpTransferSession.DownloadException(step, ex);
        } finally {
            if (temporary != null && temporary.exists()) temporary.delete();
        }
    }
}
