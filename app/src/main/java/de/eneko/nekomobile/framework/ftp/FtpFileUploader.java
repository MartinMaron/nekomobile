package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.UUID;

public final class FtpFileUploader {
    public void upload(String host, int port, String user, String password, String directory,
                       String filename, File source) throws IOException {
        FtpTransferSession.transfer(host, port, user, password, directory, filename,
                FtpTransferSession.DirectoryMode.CREATE_IF_MISSING, client -> {
            upload(client, filename, source);
            return null;
        });
    }

    private static void publish(FTPClient client, String temporary, String filename, boolean exists) throws IOException {
        if (client.rename(temporary, filename)) return;
        // IIS rejects RNTO when the destination already exists.
        if (!exists || client.getReplyCode() != 550) {
            FtpTransferSession.check(client, false);
        }
        String backup = "nekomobile-" + UUID.randomUUID() + ".part";
        FtpTransferSession.check(client, client.rename(filename, backup));
        try {
            if (!client.rename(temporary, filename)) {
                int code = client.getReplyCode();
                FtpTransferSession.check(client, client.rename(backup, filename));
                throw new IOException("Vorherige Datei wiederhergestellt (FTP " + code + ")");
            }
        } catch (IOException ex) {
            throw new IOException("Ersetzen von " + filename + " (Sicherungsname " + backup + "): "
                    + ex.getMessage(), ex);
        }
        if (!client.deleteFile(backup)) {
            throw new IOException(filename + " gespeichert, Sicherung noch vorhanden: " + backup);
        }
    }

    static void upload(FTPClient client, String filename, File source) throws IOException {
        String temporary = "nekomobile-" + UUID.randomUUID() + ".part";
        boolean published = false;
        try {
            try (FileInputStream in = new FileInputStream(source)) {
                FtpTransferSession.check(client, client.storeFile(temporary, in));
            }
            FTPFile[] entries = FtpTransferSession.listFiles(client);
            boolean verified = false;
            boolean destinationExists = false;
            for (FTPFile entry : entries) {
                if (entry.isFile() && filename.equals(entry.getName())) destinationExists = true;
                if (temporary.equals(entry.getName()) && entry.isFile() && entry.getSize() == source.length()) {
                    verified = true;
                }
            }
            if (!verified) throw new IOException("Der Server hat die Dateigröße nicht bestätigt.");
            try {
                publish(client, temporary, filename, destinationExists);
            } catch (IOException ex) {
                // A lost rename reply leaves the result unknown. Do not retry the upload.
                throw new IOException("Speichern als " + filename + ": " + ex.getMessage(), ex);
            }
            published = true;
        } finally {
            if (!published && client.isConnected()) {
                try {
                    client.deleteFile(temporary);
                } catch (IOException ignored) {
                    // Cleanup is best effort after a broken connection.
                }
            }
        }
    }
}
