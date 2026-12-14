package de.eneko.nekomobile;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.res.Configuration;
import android.support.design.widget.NavigationView;
import android.support.test.InstrumentationRegistry;
import android.support.test.filters.SdkSuppress;
import android.support.test.runner.AndroidJUnit4;
import android.support.v4.graphics.ColorUtils;
import android.support.v7.app.AppCompatDelegate;
import android.util.TypedValue;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 29)
public class ArchiveDialogThemeTest {
    @Test
    public void confirmationIsReadableInBothModes() {
        Instrumentation test = InstrumentationRegistry.getInstrumentation();
        int previous = AppCompatDelegate.getDefaultNightMode();
        try {
            checkDialog(test, AppCompatDelegate.MODE_NIGHT_NO);
            checkDialog(test, AppCompatDelegate.MODE_NIGHT_YES);
        } finally {
            test.runOnMainSync(() -> AppCompatDelegate.setDefaultNightMode(previous));
        }
    }

    private void checkDialog(Instrumentation test, int mode) {
        test.runOnMainSync(() -> AppCompatDelegate.setDefaultNightMode(mode));
        Intent intent = new Intent(test.getTargetContext(), MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        MainActivity activity = (MainActivity) test.startActivitySync(intent);
        try {
            test.runOnMainSync(() -> {
                NavigationView menu = activity.findViewById(R.id.nav_view);
                activity.onNavigationItemSelected(menu.getMenu().findItem(R.id.nav_archive_files));
            });
            test.waitForIdleSync();
            test.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    Button archive = root.findViewById(android.R.id.button1);
                    if (archive == null || !activity.getText(R.string.home_archive_action).equals(archive.getText())) continue;
                    TextView message = root.findViewById(android.R.id.message);
                    Button cancel = root.findViewById(android.R.id.button2);
                    assertEquals(activity.getText(R.string.home_archive_explanation), message.getText());
                    assertEquals(activity.getText(R.string.btCancel), cancel.getText());
                    int night = message.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
                    assertEquals(mode == AppCompatDelegate.MODE_NIGHT_YES ? Configuration.UI_MODE_NIGHT_YES
                            : Configuration.UI_MODE_NIGHT_NO, night);
                    TypedValue surface = new TypedValue();
                    assertTrue(message.getContext().getTheme().resolveAttribute(
                            android.R.attr.colorBackgroundFloating, surface, true));
                    for (TextView label : new TextView[]{message, archive, cancel}) {
                        assertTrue(ColorUtils.calculateContrast(label.getCurrentTextColor(), surface.data) >= 4.5);
                    }
                    cancel.performClick();
                    return;
                }
                fail("Archivierungsdialog fehlt");
            });
        } finally {
            test.runOnMainSync(activity::finishAndRemoveTask);
            test.waitForIdleSync();
        }
    }
}
