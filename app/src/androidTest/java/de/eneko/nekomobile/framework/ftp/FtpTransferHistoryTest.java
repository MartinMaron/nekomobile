package de.eneko.nekomobile.framework.ftp;

import android.content.Context;
import android.content.SharedPreferences;
import android.support.test.InstrumentationRegistry;
import android.support.test.runner.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;

import static de.eneko.nekomobile.framework.ftp.FTPManager.Action.DOWNLOAD;
import static de.eneko.nekomobile.framework.ftp.FTPManager.Action.PHOTOS;
import static de.eneko.nekomobile.framework.ftp.FTPManager.Action.UPLOAD;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FtpTransferHistoryTest {
    private final Context context = InstrumentationRegistry.getTargetContext();
    private final String employee = "test-" + UUID.randomUUID();
    private final String other = employee + "-other";

    @After
    public void cleanup() {
        context.deleteSharedPreferences("ftp_status_" + employee);
        context.deleteSharedPreferences("ftp_status_" + other);
    }

    private void send(FtpTransferHistory history, FTPManager.Action action, int kind, String message) {
        history.handlerFor(action).obtainMessage(kind, message).sendToTarget();
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    @Test
    public void keepsSeparateResultsAndShowsOnlyLiveProgressWhileRunning() {
        FtpTransferHistory history = new FtpTransferHistory(context, employee);
        send(history, DOWNLOAD, FTPManager.STATUS_ONLY, "Lese Dateiliste");
        send(history, UPLOAD, FTPManager.REQUESTED, "angefordert");
        assertEquals("Lese Dateiliste", history.progress());
        send(history, DOWNLOAD, FTPManager.FINISHED, "Download: 3 Dateien");
        assertTrue(history.progress().contains("angefordert"));
        send(history, UPLOAD, FTPManager.STATUS_ONLY, "Sende Datei");
        send(history, PHOTOS, FTPManager.FINISHED, "Speicherzugriff erforderlich");
        assertEquals("Sende Datei", history.progress());
        send(history, UPLOAD, FTPManager.FINISHED, "Upload: 2 Dateien");
        send(history, PHOTOS, FTPManager.FINISHED, "FTP-Fehler: 550");

        FtpTransferHistory reopened = new FtpTransferHistory(context, employee);
        assertEquals("", reopened.progress());
        assertTrue(reopened.result(DOWNLOAD).endsWith("\nDownload: 3 Dateien"));
        assertTrue(reopened.result(UPLOAD).endsWith("\nUpload: 2 Dateien"));
        assertTrue(reopened.result(PHOTOS).endsWith("\nFTP-Fehler: 550"));
        assertFalse(reopened.result(PHOTOS).contains("Speicherzugriff"));
        assertEquals("", new FtpTransferHistory(context, other).result(DOWNLOAD));
    }

    @Test
    public void displaysStoredTimestampAboveMultilineSummary() {
        String timestamp = "12.12.2026 13:08";
        String message = "FTP-Fehler: Datei · Test\n1 Datei übertragen";
        SharedPreferences prefs = context.getSharedPreferences("ftp_status_" + employee, Context.MODE_PRIVATE);
        prefs.edit().putString("result_DOWNLOAD", timestamp + " · " + message)
                .putString("result_UPLOAD", timestamp + "\n" + message).apply();
        FtpTransferHistory history = new FtpTransferHistory(context, employee);
        assertEquals(timestamp + "\n" + message, history.result(DOWNLOAD));
        assertEquals(timestamp + "\n" + message, history.result(UPLOAD));
    }

    @Test
    public void restoresKnownLegacyResultWithoutRevivingStaleProgress() {
        SharedPreferences prefs = context.getSharedPreferences("ftp_status_" + employee, Context.MODE_PRIVATE);
        prefs.edit().putString("last_message", "Bild-Upload: 1 Datei · 11:45")
                .putString("session", "früherer Prozess").putString("current_action", "UPLOAD")
                .putString("current_message", "Übertrage").putString("waiting_DOWNLOAD", "angefordert").apply();
        FtpTransferHistory history = new FtpTransferHistory(context, employee);
        assertEquals("", history.progress());
        assertEquals("11:45\nBild-Upload: 1 Datei", history.result(PHOTOS));
        assertEquals("", history.result(UPLOAD));
    }
}
