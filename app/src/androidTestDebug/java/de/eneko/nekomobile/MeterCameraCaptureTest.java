package de.eneko.nekomobile;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import android.support.test.InstrumentationRegistry;
import android.support.test.runner.AndroidJUnit4;
import android.widget.Button;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MeterCameraCaptureTest {
    @Test public void capturesOldWithoutSelector() throws Exception { capture(false, false); }
    @Test public void capturesOldWithReplacementPresent() throws Exception { capture(true, true); }
    @Test public void capturesNewWithRadioNumberInFilename() throws Exception { capture(true, false); }

    private void capture(boolean hasNew, boolean chooseOld) throws Exception {
        Instrumentation test = InstrumentationRegistry.getInstrumentation();
        Context app = test.getTargetContext();
        File directory = java.nio.file.Files.createTempDirectory(app.getCacheDir().toPath(), "sucher-test").toFile();
        String oldPrefix = "#HKV@_WECHSEL@ALT@001@GUID@";
        String newPrefix = "#HKV@_WECHSEL@NEU@FUNK42@GUID@";
        Intent intent = new Intent(app, MeterCameraActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("altLabel", "001").putExtra("altPrefix", oldPrefix)
                .putExtra("directory", directory.getPath());
        if (hasNew) intent.putExtra("neuLabel", "TEST-42").putExtra("neuPrefix", newPrefix);
        MeterCameraActivity activity = (MeterCameraActivity) test.startActivitySync(intent);
        try {
            test.runOnMainSync(() -> {
                assertEquals(hasNew ? android.view.View.VISIBLE : android.view.View.GONE,
                        activity.findViewById(R.id.meterChoice).getVisibility());
                if (chooseOld) activity.findViewById(R.id.oldMeter).performClick();
            });
            AtomicBoolean started = new AtomicBoolean();
            long deadline = SystemClock.elapsedRealtime() + 12000;
            do {
                test.runOnMainSync(() -> {
                    TextView label = activity.findViewById(R.id.meterLabel);
                    assertEquals(hasNew && !chooseOld ? "Neuzähler · TEST-42" : "Altzähler · 001", label.getText().toString());
                    Button shutter = activity.findViewById(R.id.shutter);
                    if (shutter.isEnabled()) started.set(shutter.performClick());
                });
                SystemClock.sleep(100);
            } while (!started.get() && SystemClock.elapsedRealtime() < deadline);
            assertTrue("Kameravorschau nicht bereit", started.get());
            deadline = SystemClock.elapsedRealtime() + 10000;
            while (!activity.isFinishing() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100);
            File[] files = directory.listFiles();
            assertNotNull(files);
            assertEquals(1, files.length);
            File photo = files[0];
            assertTrue(photo.getName().startsWith((hasNew && !chooseOld ? newPrefix : oldPrefix) + "_"));
            assertTrue(photo.getName().endsWith(".neko.jpg"));
            BitmapFactory.Options size = new BitmapFactory.Options();
            size.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(photo.getPath(), size);
            assertEquals("image/jpeg", size.outMimeType);
            assertTrue(size.outWidth > 0 && size.outHeight > 0);
        } finally {
            test.runOnMainSync(activity::finish);
            File[] temporary = directory.listFiles();
            if (temporary != null) for (File file : temporary) file.delete();
            directory.delete();
        }
    }
}
