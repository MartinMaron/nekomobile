package de.eneko.nekomobile.controllers;

import android.graphics.Bitmap;
import android.media.ExifInterface;
import android.support.test.InstrumentationRegistry;
import android.support.test.runner.AndroidJUnit4;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ApartmentPhotosTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder(
            InstrumentationRegistry.getTargetContext().getCacheDir());

    private File photo(String name) throws IOException {
        File file = folder.newFile(name + "@_123.neko.jpg");
        Bitmap bitmap = Bitmap.createBitmap(24, 16, Bitmap.Config.ARGB_8888);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream));
        } finally {
            bitmap.recycle();
        }
        return file;
    }

    @Test
    public void scopesAndLabelsExistingCameraFormats() throws IOException {
        ApartmentPhotos gallery = new ApartmentPhotos(folder.getRoot(), "Testweg 1", "003-001 1. OG");
        String prefix = "Testweg 1@003-001 1_ OG#";
        File old = photo(prefix + "HKV@_PHOTO@ALT@00123@haus");
        File replacement = photo(prefix + "WMZ@_WECHSEL@NEU@987@haus");
        File resident = photo(prefix + "12.12.2026@nutzer");
        File alarm = photo("Testweg 1@003-001 1. OG#RWM@0007@nutzer");
        File neighbour = photo("Testweg 1@003-010 1_ OG#HKV@_PHOTO@ALT@00123@haus");
        photo("Testweg 10@003-001 1_ OG#HKV@_PHOTO@ALT@00123@haus");
        folder.newFile(prefix + "leer.neko.jpg");
        assertEquals(new HashSet<>(Arrays.asList(old, replacement, resident, alarm)), new HashSet<>(gallery.list()));
        assertEquals("Wohnung 003-001\nHKV 00123 · Alt", gallery.caption(old));
        assertEquals("Wohnung 003-001\nWMZ 987 · Neu", gallery.caption(replacement));
        assertEquals("Wohnung 003-001\nRWM 0007", gallery.caption(alarm));
        assertEquals("Wohnung 003-001", gallery.caption(resident));
        try {
            gallery.delete(neighbour);
            fail("Fremde Wohnung");
        } catch (IOException expected) {
            assertTrue(neighbour.isFile());
        }
    }

    @Test
    public void rotationSurvivesCompressionAndOnlySelectedPhotoIsDeleted() throws IOException {
        ApartmentPhotos gallery = new ApartmentPhotos(folder.getRoot(), "Testweg", "003-001");
        File first = photo("Testweg@003-001#HKV@_PHOTO@ALT@123@haus");
        File second = photo("Testweg@003-001#HKV@_PHOTO@NEU@456@haus");
        gallery.rotateRight(first);
        assertEquals(first, PhotoHandler.getInstance().saveBitmapToFile(first));
        ExifInterface exif = new ExifInterface(first.getPath());
        assertEquals(ExifInterface.ORIENTATION_ROTATE_90, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0));
        gallery.delete(first);
        assertFalse(first.exists());
        assertEquals(Arrays.asList(second), gallery.list());
    }
}
