package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;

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

    private void upload(FTPClient client, String filename, File source) throws IOException {
        String temporary = "nekomobile-" + UUID.randomUUID() + ".part";
        boolean published = false;
        try {
            try (FileInputStream in = new FileInputStream(source)) {
                FtpTransferSession.check(client, client.storeFile(temporary, in));
            }
            FTPFile[] entries = client.listFiles();
            FtpTransferSession.check(client, FTPReply.isPositiveCompletion(client.getReplyCode()));
            boolean verified = false;
            for (FTPFile entry : entries) {
                if (temporary.equals(entry.getName()) && entry.isFile() && entry.getSize() == source.length()) {
                    verified = true;
                    break;
                }
            }
            if (!verified) throw new IOException("Der Server hat die Dateigröße nicht bestätigt.");
            try {
                FtpTransferSession.check(client, client.rename(temporary, filename));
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
