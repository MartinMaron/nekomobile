package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.UUID;

public final class FtpFileUploader {
    public String upload(String host, int port, String user, String password, String directory,
                       String filename, File source) throws IOException {
        return FtpTransferSession.transfer(host, port, user, password, directory, filename,
                FtpTransferSession.DirectoryMode.CREATE_IF_MISSING, client -> upload(client, filename, source));
    }

    private static String publish(FTPClient client, String temporary, String filename, boolean exists) throws IOException {
        if (client.rename(temporary, filename)) return null;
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
        // Das zweite RNTO hat die Veröffentlichung bereits bestätigt.
        String reason;
        try {
            if (client.deleteFile(backup)) return null;
            reason = "FTP " + client.getReplyCode();
        } catch (IOException ex) {
            reason = ex.getLocalizedMessage();
        }
        return "Löschen der Serversicherung für " + filename + " nicht bestätigt: " + backup + " (" + reason + ").";
    }

    /** Liefert nach bestätigtem Upload einen optionalen Hinweis zur Serversicherung. */
    static String upload(FTPClient client, String filename, File source) throws IOException {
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
                String warning = publish(client, temporary, filename, destinationExists);
                published = true;
                return warning;
            } catch (IOException ex) {
                // A lost rename reply leaves the result unknown. Do not retry the upload.
                throw new IOException("Speichern als " + filename + ": " + ex.getMessage(), ex);
            }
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
