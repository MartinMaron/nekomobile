package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;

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
        File temporary = null;
        String step = "Dateiliste";
        try {
            FTPFile[] entries = client.listFiles();
            FtpTransferSession.check(client, FTPReply.isPositiveCompletion(client.getReplyCode()));
            FTPFile selected = null;
            for (FTPFile entry : entries) {
                if (entry.isFile() && filename.equals(entry.getName())) {
                    selected = entry;
                    break;
                }
            }
            if (selected == null) throw new IOException("Datei fehlt: " + filename);
            step = "Lokaler Testordner";
            Files.createDirectories(destination.toPath());
            temporary = File.createTempFile("download-", ".part", destination);
            step = "Übertragung von " + filename;
            try (FileOutputStream out = new FileOutputStream(temporary)) {
                FtpTransferSession.check(client, client.retrieveFile(filename, out));
            }
            if (temporary.length() != selected.getSize()) {
                throw new IOException("Erwartet: " + selected.getSize() + " Bytes, empfangen: " + temporary.length());
            }
            step = "Lokales Speichern";
            File result = new File(destination, filename);
            Files.move(temporary.toPath(), result.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            return result;
        } catch (IOException ex) {
            throw new FtpTransferSession.DownloadException(step, ex);
        } finally {
            if (temporary != null && temporary.exists()) temporary.delete();
        }
    }
}
