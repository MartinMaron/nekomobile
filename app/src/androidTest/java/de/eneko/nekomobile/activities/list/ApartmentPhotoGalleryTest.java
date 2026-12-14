package de.eneko.nekomobile.activities.list;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.support.test.InstrumentationRegistry;
import android.support.test.runner.AndroidJUnit4;
import android.widget.ArrayAdapter;
import android.support.test.filters.SdkSuppress;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.RadioGroup;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import de.eneko.nekomobile.R;
import de.eneko.nekomobile.activities.PictureViewActivity;
import de.eneko.nekomobile.controllers.ApartmentPhotos;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ApartmentPhotoGalleryTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder(InstrumentationRegistry.getTargetContext().getCacheDir());
    private ApartmentPhotoGallery gallery;

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void selectingAFileUpdatesTheInlinePreviewAndOpensItsActions() throws IOException {
        File oldMeter = photo("ALT@00123", Color.RED);
        photo("NEU@98765", Color.BLUE);
        Instrumentation test = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(test.getTargetContext(), PictureViewActivity.class)
                .putExtra("PICTURE_ID", android.R.drawable.ic_menu_gallery)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PictureViewActivity host = (PictureViewActivity) test.startActivitySync(intent);
        try {
            test.runOnMainSync(() -> {
                ListView todos = new ListView(host);
                host.setContentView(todos);
                gallery = new ApartmentPhotoGallery(host, todos,
                        new ApartmentPhotos(folder.getRoot(), "Testweg", "003-001"), oldMeter.getName());
                todos.setAdapter(new ArrayAdapter<>(host, android.R.layout.simple_list_item_1, new String[]{"Aufgabe"}));
                gallery.refresh();
            });
            long deadline = SystemClock.uptimeMillis() + 5000;
            boolean[] ready = {false};
            while (!ready[0] && SystemClock.uptimeMillis() < deadline) {
                test.waitForIdleSync();
                test.runOnMainSync(() -> {
                    RadioGroup rows = host.findViewById(R.id.galleryPhotos);
                    ready[0] = rows != null && rows.getChildCount() == 2;
                });
                if (!ready[0]) SystemClock.sleep(30);
            }
            assertTrue("Fotoliste geladen", ready[0]);
            test.runOnMainSync(() -> {
                ImageView preview = host.findViewById(R.id.galleryPreview);
                RadioGroup rows = host.findViewById(R.id.galleryPhotos);
                assertTrue(preview.getContentDescription().toString().contains("00123"));
                assertTrue(preview.getBottom() <= rows.getTop());
                RadioButton replacement = (RadioButton) rows.getChildAt(0);
                if (!replacement.getText().toString().contains("98765")) {
                    replacement = (RadioButton) rows.getChildAt(1);
                }
                assertTrue(replacement.getText().toString().contains("98765 · Neu"));
                assertTrue(replacement.performClick());
                assertTrue(replacement.isChecked());
                assertTrue(preview.getContentDescription().toString().contains("98765"));
                assertTrue(preview.performClick());
            });
            test.waitForIdleSync();
            test.runOnMainSync(() -> {
                for (View window : WindowInspector.getGlobalWindowViews()) {
                    TextView rotate = window.findViewById(android.R.id.button1);
                    if (rotate == null || !host.getString(R.string.gallery_rotate).contentEquals(rotate.getText())) continue;
                    TextView delete = window.findViewById(android.R.id.button3);
                    assertEquals(host.getString(R.string.gallery_delete), delete.getText().toString());
                    window.findViewById(android.R.id.button2).performClick();
                    return;
                }
                fail("Fotoaktionen fehlen");
            });
        } finally {
            test.runOnMainSync(() -> {
                if (gallery != null) gallery.close();
                host.finish();
            });
        }
    }

    private File photo(String meter, int color) throws IOException {
        File file = folder.newFile("Testweg@003-001#HKV@_PHOTO@" + meter + "@haus@_1.neko.jpg");
        Bitmap bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream));
        } finally {
            bitmap.recycle();
        }
        return file;
    }
}
