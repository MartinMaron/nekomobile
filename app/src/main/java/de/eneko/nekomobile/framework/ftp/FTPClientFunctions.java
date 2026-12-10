package de.eneko.nekomobile.framework.ftp;

import android.util.Log;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

public class FTPClientFunctions implements AutoCloseable {
    private static final int TIMEOUT_MS = 15000;
    private final FTPClient client = new FTPClient();

    public void connect(String host, String username, String password, int port) throws IOException {
        client.setConnectTimeout(TIMEOUT_MS);
        client.setDefaultTimeout(TIMEOUT_MS);
        client.setDataTimeout(TIMEOUT_MS);
        // This server replies "550 " without a message when a photo folder is missing.
        // Let changeDirectory handle that status and create the folder.
        client.setStrictReplyParsing(false);
        client.connect(host, port);
        requireSuccess(FTPReply.isPositiveCompletion(client.getReplyCode()), "Verbindung");
        requireSuccess(client.login(username, password), "Anmeldung");
        client.enterLocalPassiveMode();
        // DynDNS and NAT can leave a stale address in the server's PASV reply.
        client.setUseEPSVwithIPv4(true);
        client.setPassiveNatWorkaroundStrategy(address -> client.getRemoteAddress().getHostAddress());
        requireSuccess(client.setFileType(FTP.BINARY_FILE_TYPE), "Binärmodus");
    }

    private void requireSuccess(boolean success, String operation) throws IOException {
        if (!success) {
            throw new IOException(operation + " (FTP " + client.getReplyCode() + ")");
        }
    }

    public void changeDirectory(String path) throws IOException {
        if (!client.changeWorkingDirectory(path)) {
            if (client.getReplyCode() == 550) {
                client.makeDirectory(path);
            }
            requireSuccess(client.changeWorkingDirectory(path), path);
        }
    }

    public void verifyDirectory(String path) throws IOException {
        if (!path.equals(client.printWorkingDirectory())) {
            throw new IOException("FTP-Zielordner nicht bestätigt: " + path);
        }
    }

    public FTPFile[] listFiles() throws IOException {
        FTPFile[] files = client.listFiles();
        requireSuccess(FTPReply.isPositiveCompletion(client.getReplyCode()), "Dateiliste");
        return files;
    }

    public void download(String name, File directory) throws IOException {
        File temporary = File.createTempFile("ftp-", ".part", directory);
        try {
            try (FileOutputStream stream = new FileOutputStream(temporary)) {
                requireSuccess(client.retrieveFile(name, stream), "Download " + name);
            }
            File target = new File(directory, name);
            if (!temporary.renameTo(target)) {
                throw new IOException("Speichern fehlgeschlagen: " + name);
            }
        } finally {
            if (temporary.exists() && !temporary.delete()) {
                Log.w("FTP", "Temporäre Datei konnte nicht entfernt werden");
            }
        }
    }

    public void upload(File file, String name) throws IOException {
        try (FileInputStream stream = new FileInputStream(file)) {
            requireSuccess(client.storeFile(name, stream), "Upload " + name);
        }
    }

    @Override
    public void close() throws IOException {
        if (client.isConnected()) {
            client.disconnect();
        }
    }
}
