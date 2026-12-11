package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;

import java.io.IOException;

final class FtpUploadDirectory {
    private FtpUploadDirectory() {}

    static void validatePart(String part) throws IOException {
        if (part.isEmpty() || !part.equals(part.trim()) || part.endsWith(".")
                || part.matches("(?s).*[/:\\\\\\p{Cntrl}].*")) {
            throw new IOException("Ungültiger Name im FTP-Zielpfad: " + part);
        }
    }

    static void enter(FTPClient client, String path) throws IOException {
        if (!path.startsWith("/")) throw new IOException("Absoluter FTP-Zielpfad erwartet.");
        String[] parts = path.substring(1).split("/", -1);
        for (String part : parts) validatePart(part);

        if (client.changeWorkingDirectory(path)) {
            verify(client, path);
            return;
        }
        if (client.getReplyCode() != 550) throw error(client, path);

        String parent = "";
        for (String part : parts) {
            parent += "/" + part;
            if (!client.changeWorkingDirectory(parent)) {
                if (client.getReplyCode() != 550) throw error(client, parent);
                // Another upload may have created the directory since our CWD.
                client.makeDirectory(parent);
                if (!client.changeWorkingDirectory(parent)) throw error(client, parent);
            }
            verify(client, parent);
        }
    }

    private static void verify(FTPClient client, String path) throws IOException {
        if (!path.equals(client.printWorkingDirectory())) {
            throw new IOException("FTP-Zielordner nicht bestätigt: " + path);
        }
    }

    private static IOException error(FTPClient client, String path) {
        return new IOException("FTP-Zielordner nicht erreichbar: " + path + " (FTP " + client.getReplyCode() + ")");
    }
}
