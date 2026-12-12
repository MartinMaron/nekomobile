package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class FtpFileUploaderTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static final String NAME = "route.xml";
    private static final byte[] OLD = {1};
    private static final byte[] NEW = {2, 3};

    static class Server extends FTPClient {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        boolean refuseReplacement;
        boolean loseDeleteReply;
        int code = 226;

        Server() { files.put(NAME, OLD); }

        @Override public int getReplyCode() { return code; }

        @Override public boolean storeFile(String name, InputStream input) throws IOException {
            java.io.ByteArrayOutputStream data = new java.io.ByteArrayOutputStream();
            for (int b; (b = input.read()) != -1;) data.write(b);
            files.put(name, data.toByteArray());
            code = 226;
            return true;
        }

        @Override public FTPFile[] listFiles() {
            code = 226;
            return files.entrySet().stream().map(entry -> {
                FTPFile file = new FTPFile();
                file.setType(FTPFile.FILE_TYPE);
                file.setName(entry.getKey());
                file.setSize(entry.getValue().length);
                return file;
            }).toArray(FTPFile[]::new);
        }

        @Override public boolean rename(String from, String to) {
            if (files.containsKey(to) || (refuseReplacement && NAME.equals(to) && files.get(from).length == NEW.length)) {
                code = 550;
                return false;
            }
            files.put(to, files.remove(from));
            code = 250;
            return true;
        }

        @Override public boolean deleteFile(String name) throws IOException {
            if (loseDeleteReply) throw new IOException("Antwort ausgeblieben");
            code = 550;
            return false;
        }
    }

    private File source() throws IOException {
        File source = folder.newFile();
        Files.write(source.toPath(), NEW);
        return source;
    }

    @Test public void deniedBackupCleanupDoesNotAbortFollowingUpload() throws IOException {
        Server server = new Server();
        File source = source();
        String warning = FtpFileUploader.upload(server, NAME, source);
        assertTrue(warning.contains("FTP 550"));
        assertTrue(warning.contains(NAME));
        assertArrayEquals(NEW, server.files.get(NAME));
        assertEquals(2, server.files.size());
        assertNull(FtpFileUploader.upload(server, "weitere.xml", source));
        assertArrayEquals(NEW, server.files.get("weitere.xml"));
    }

    @Test public void lostDeleteReplyIsAlsoACleanupWarning() throws IOException {
        Server server = new Server();
        server.loseDeleteReply = true;
        assertTrue(FtpFileUploader.upload(server, NAME, source()).contains("Antwort ausgeblieben"));
        assertArrayEquals(NEW, server.files.get(NAME));
    }

    @Test public void failedPublishRemainsAnErrorAndRestoresOriginal() throws IOException {
        Server server = new Server();
        server.refuseReplacement = true;
        try {
            FtpFileUploader.upload(server, NAME, source());
            fail("Fehlgeschlagener Upload als Erfolg behandelt");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("wiederhergestellt"));
        }
        assertArrayEquals(OLD, server.files.get(NAME));
    }
}
