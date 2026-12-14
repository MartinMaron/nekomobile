package de.eneko.nekomobile.framework.ftp;

import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class FtpPhotoArchiveTest {
    @Rule public TemporaryFolder cache = new TemporaryFolder();

    @Test
    public void previewTransfersTheSelectedFilenameAndChecksTheReceivedSize() throws IOException {
        String selected = "Zähler im Bad.jpg";
        byte[] image = {12, 34, 56};
        FTPClient server = new FTPClient() {
            @Override
            public boolean retrieveFile(String filename, OutputStream out) throws IOException {
                assertEquals(selected, filename);
                out.write(image);
                return true;
            }
        };
        File target = cache.newFile();
        FtpFileDownloader.retrieve(server, selected, image.length, target);
        assertArrayEquals(image, Files.readAllBytes(target.toPath()));
        try {
            FtpFileDownloader.retrieve(server, selected, image.length + 1, target);
            fail("Unvollständige Vorschau akzeptiert");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("empfangen: 3"));
        }
    }

    private static FTPFile entry(String name, int type) {
        FTPFile entry = new FTPFile();
        entry.setName(name);
        entry.setType(type);
        return entry;
    }

    @Test
    public void rootListsSearchableAddressesOnly() {
        FTPFile[] files = {entry("Teststraße 20", FTPFile.DIRECTORY_TYPE),
                entry("Bild.jpg", FTPFile.FILE_TYPE), entry("..", FTPFile.DIRECTORY_TYPE),
                entry("Link", FTPFile.SYMBOLIC_LINK_TYPE), entry("Andere Straße", FTPFile.DIRECTORY_TYPE)};
        List<FtpPhotoArchive.Entry> addresses = FtpPhotoArchive.entries(files, true);
        assertEquals(2, addresses.size());
        assertEquals("Andere Straße", addresses.get(0).name);
        assertTrue(addresses.get(1).matches("20 TESTSTRASSE"));
        assertFalse(addresses.get(0).matches("20 TESTSTRASSE"));
    }

    @Test
    public void eachFolderListsChildFoldersAndNamesItsPhotos() throws IOException {
        assertEquals("/Bilder", FtpPhotoArchive.path(Collections.emptyList()));
        assertEquals("/Bilder/Teststraße 1/002-001",
                FtpPhotoArchive.path(Arrays.asList("Teststraße 1", "002-001")));
        FTPFile[] files = {entry("HKV@_PHOTO@ALT@00123@haus@_1.neko.jpg", FTPFile.FILE_TYPE),
                entry("readme.txt", FTPFile.FILE_TYPE), entry("002-001", FTPFile.DIRECTORY_TYPE),
                entry("Zähler_im_Bad.PNG", FTPFile.FILE_TYPE), entry("RWM@0007@wohnung@_1.neko.jpg", FTPFile.FILE_TYPE)};
        List<FtpPhotoArchive.Entry> entries = FtpPhotoArchive.entries(files, false);
        assertEquals(4, entries.size());
        assertTrue(entries.get(0).folder);
        assertEquals("HKV 00123 · Alt", entries.get(1).label());
        assertEquals("RWM 0007", entries.get(2).label());
        assertEquals("Zähler im Bad", entries.get(3).label());
    }

    @Test
    public void searchAndDisplayKeepOriginalFtpNamesForNavigation() throws IOException {
        String address = "Köln, Straße 1";
        String utf8Wire = new String(address.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                java.nio.charset.StandardCharsets.ISO_8859_1);
        for (String wire : Arrays.asList(address, utf8Wire)) {
            FtpPhotoArchive.Entry folder = FtpPhotoArchive.entries(
                    new FTPFile[]{entry(wire, FTPFile.DIRECTORY_TYPE)}, true).get(0);
            assertEquals(address, folder.label());
            assertTrue(folder.matches("KÖLN strasse"));
            assertEquals("/Bilder/" + wire, FtpPhotoArchive.path(Collections.singletonList(folder.name)));
        }
    }

    @Test
    public void preservesLeadingSpacesInIisPhotoNamesEvenWhenLabelsMatch() {
        String label = "Foto vom Montag.jpg";
        FTPFile[] files = new FTPFile[3];
        for (int i = 0; i < files.length; i++) {
            files[i] = entry(label, FTPFile.FILE_TYPE);
            files[i].setRawListing("05-04-26  02:32PM               421212 " + "  ".substring(0, i) + label);
        }
        List<FtpPhotoArchive.Entry> photos = FtpPhotoArchive.entries(files, false);
        assertEquals(3, photos.size());
        for (int i = 0; i < photos.size(); i++) {
            assertEquals("  ".substring(0, i) + label, photos.get(i).name);
            assertEquals("Foto vom Montag", photos.get(i).label());
        }
    }

    @Test(expected = IOException.class)
    public void navigationStaysWithinArchive() throws IOException {
        FtpPhotoArchive.path(Arrays.asList("Testweg", "../Andere"));
    }
}
