package de.eneko.nekomobile.framework.ftp;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class FtpProductionSyncTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private static class Server extends FtpFileUploaderTest.Server {
        int stores;
        int reads;
        String inaccessible;

        Server() { files.clear(); }

        @Override public boolean storeFile(String name, InputStream input) throws IOException {
            stores++;
            return super.storeFile(name, input);
        }

        @Override public boolean retrieveFile(String name, OutputStream output) throws IOException {
            reads++;
            if (name.equals(inaccessible)) {
                code = 550;
                return false;
            }
            output.write(files.get(name));
            code = 226;
            return true;
        }
    }

    private final Server server = new Server();
    private final List<String> connections = new ArrayList<>();
    private final FtpTransferSession session = new FtpTransferSession("test", 21, "", "") {
        @Override <T> T inDirectory(String dir, DirectoryMode mode, Operation<T> operation) throws IOException {
            connections.add(dir);
            return operation.run(server);
        }
    };

    @Test public void downloadThenUploadSkipsIdenticalDataAndSendsSameSizeEdits() throws IOException {
        server.files.put("gleich.xml", new byte[]{1, 2});
        server.files.put("bearbeitet.xml", new byte[]{3, 4});
        File local = folder.newFolder();
        new FtpProductionSync(session, ignored -> {}).download("/dateien", local);
        Files.write(new File(local, "bearbeitet.xml").toPath(), new byte[]{4, 3});
        Files.write(new File(local, "neu.xml").toPath(), new byte[]{5});
        connections.clear();
        FtpProductionSync upload = new FtpProductionSync(session, ignored -> {});
        upload.upload("/dateien", local, "/bilder");

        assertEquals(java.util.Collections.singletonList("/dateien"), connections);
        assertEquals(2, server.stores);
        assertArrayEquals(new byte[]{1, 2}, server.files.get("gleich.xml"));
        assertArrayEquals(new byte[]{4, 3}, server.files.get("bearbeitet.xml"));
        assertArrayEquals(new byte[]{5}, server.files.get("neu.xml"));
        assertTrue(upload.summary().startsWith("2 Datei(en) übertragen"));
        assertTrue(upload.summary().contains("Identisch übersprungen: 1"));
        server.stores = 0;
        upload = new FtpProductionSync(session, ignored -> {});
        upload.upload("/dateien", local, "/bilder");
        assertEquals(0, server.stores);
        assertTrue(upload.summary().contains("Identisch übersprungen: 3"));
    }

    @Test public void unsuccessfulReadDoesNotOverwriteRemoteOrDiscardLocalPhoto() throws IOException {
        File local = folder.newFolder();
        File photo = new File(local, "Haus@001#foto.neko.jpg");
        Files.write(photo.toPath(), new byte[]{1});
        server.files.put("foto.neko.jpg", new byte[]{2});
        server.inaccessible = "foto.neko.jpg";
        try {
            new FtpProductionSync(session, ignored -> {}).upload("/bilder", local, "/bilder");
            fail("Fehlgeschlagener Vergleich");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("550"));
        }
        assertEquals(0, server.stores);
        assertTrue(photo.isFile());
    }
}
