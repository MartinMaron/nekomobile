package de.eneko.nekomobile.framework.ftp;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.util.Log;

import java.io.File;
import java.io.IOException;

import de.eneko.nekomobile.CredentialStore;
import de.eneko.nekomobile.EmployeeSettings;
import de.eneko.nekomobile.GlobalConst;
import de.eneko.nekomobile.MainActivity;

public class FTPManager {
    public static final int STATUS_ONLY = 1;
    public static final int FINISHED = 2;
    static final String DEFAULT_HOST = "eneko.zapto.org";
    static final int REQUESTED = 3;
    private final String employee;

    public String getNekomobilePath() {
        return employee + "/nekomobile";
    }

    static final int DEFAULT_PORT = 21;
    private final MainActivity activity;
    private final FtpTransferHistory history;
    private boolean requestingStorage;

    private static final java.util.concurrent.Executor TRANSFERS =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    public enum Action {
        DOWNLOAD("Download", 4104, Manifest.permission.WRITE_EXTERNAL_STORAGE),
        UPLOAD("Datei-Upload", 4105, Manifest.permission.READ_EXTERNAL_STORAGE),
        PHOTOS("Bild-Upload", 4106, Manifest.permission.WRITE_EXTERNAL_STORAGE);

        final String label;
        final int requestCode;
        final String permission;

        Action(String label, int requestCode, String permission) {
            this.label = label;
            this.requestCode = requestCode;
            this.permission = permission;
        }
    }

    public FTPManager(MainActivity mainActivity, FtpTransferHistory history) {
        this.history = history;
        activity = mainActivity;
        employee = EmployeeSettings.getName(mainActivity);
    }

    public String uploadTestFile(String name, String subdirectory, File source) throws IOException {
        CredentialStore credentials = CredentialStore.ftp(activity);
        return new FtpFileUploader().upload(DEFAULT_HOST,
                DEFAULT_PORT, credentials.user, credentials.password, "/" + getNekomobilePath() + (subdirectory.isEmpty() ? "" : "/" + subdirectory), name, source);
    }

    public File downloadTestFile(String name, File directory) throws IOException {
        CredentialStore credentials = CredentialStore.ftp(activity);
        return new FtpFileDownloader().download(DEFAULT_HOST,
                DEFAULT_PORT, credentials.user, credentials.password, "/" + getNekomobilePath(), name, directory);
    }

    public void start(Action action) {
        Handler handler = history.handlerFor(action);
        if (activity.checkSelfPermission(action.permission) == PackageManager.PERMISSION_GRANTED) {
            handler.obtainMessage(REQUESTED, "FTP-Abgleich angefordert …").sendToTarget();
            TRANSFERS.execute(() -> sync(action, DEFAULT_HOST, handler));
        } else if (!requestingStorage) {
            requestingStorage = true;
            handler.obtainMessage(REQUESTED, "Warte auf Speicherfreigabe …").sendToTarget();
            activity.requestPermissions(new String[]{action.permission}, action.requestCode);
        }
    }

    public void onPermissionResult(int requestCode) {
        for (Action action : Action.values()) {
            if (requestCode != action.requestCode) continue;
            requestingStorage = false;
            Handler handler = history.handlerFor(action);
            if (activity.checkSelfPermission(action.permission) == PackageManager.PERMISSION_GRANTED) {
                TRANSFERS.execute(() -> sync(action, DEFAULT_HOST, handler));
            } else {
                handler.obtainMessage(FINISHED, "Speicherzugriff für den FTP-Abgleich erforderlich.").sendToTarget();
            }
            return;
        }
    }

    private void sync(Action action, String host, Handler handler) {
        String operation = action.label;
        handler.obtainMessage(STATUS_ONLY, operation + " gestartet").sendToTarget();
        CredentialStore credentials;
        try {
            credentials = CredentialStore.ftp(activity);
        } catch (IOException ex) {
            handler.obtainMessage(FINISHED, ex.getMessage()).sendToTarget();
            return;
        }
        FtpProductionSync batch = new FtpProductionSync(new FtpTransferSession(host, DEFAULT_PORT, credentials.user, credentials.password,
                phase -> handler.obtainMessage(STATUS_ONLY, operation + " · " + phase).sendToTarget()),
                message -> handler.obtainMessage(0, message).sendToTarget(),
                message -> handler.obtainMessage(STATUS_ONLY, message).sendToTarget());
        String picturesPath = "/" + employee + "/bilder";
        try {
            if (action == Action.PHOTOS) {
                batch.upload(picturesPath, new File(GlobalConst.PATH_NEKOMOBILE_PICTURES), picturesPath);
            } else {
                String[][] paths = {{getNekomobilePath(), GlobalConst.PATH_NEKOMOBILE},
                        {employee + "/sontex", GlobalConst.PATH_SONTEX},
                        {employee + "/qundis", GlobalConst.PATH_QUNDIS}};
                for (String[] path : paths) {
                    if (action == Action.DOWNLOAD) batch.download("/" + path[0], new File(path[1]));
                    else batch.upload("/" + path[0], new File(path[1]), picturesPath);
                }
            }
            handler.obtainMessage(FINISHED, operation + ": " + batch.summary()).sendToTarget();
        } catch (IOException | SecurityException ex) {
            Log.e("FTPManager", "FTP-Abgleich mit " + host, ex);
            handler.obtainMessage(FINISHED, "FTP-Fehler: " + ex.getMessage() + "\n" + batch.summary()).sendToTarget();
        }
    }

    public String getFtpHost() {
        return DEFAULT_HOST;
    }
}
