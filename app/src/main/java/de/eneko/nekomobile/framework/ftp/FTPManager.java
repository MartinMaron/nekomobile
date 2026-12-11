package de.eneko.nekomobile.framework.ftp;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.util.Log;

import java.io.File;
import java.io.IOException;

import de.eneko.nekomobile.GlobalConst;
import de.eneko.nekomobile.MainActivity;

public class FTPManager {
    private static final String DEFAULT_HOST = "eneko.zapto.org";
    private static final int REQUEST_FTP_STORAGE = 4104;
    public static final String NEKOMOBILE_PATH = GlobalConst.NEKOMOBILE_USER + "/nekomobile";
    public static final String QUNDIS_PATH = GlobalConst.NEKOMOBILE_USER + "/qundis";
    public static final String SONTEX_PATH = GlobalConst.NEKOMOBILE_USER + "/sontex";
    public static final String EXIM_PATH = GlobalConst.NEKOMOBILE_USER + "/exim";
    public static final String BILDER_PATH = GlobalConst.NEKOMOBILE_USER + "/bilder";

    private String uname = "nekoadmin";
    private String haslo = "neko2008";
    private int port = 21;
    private final MainActivity activity;
    private String ftpHost = DEFAULT_HOST;
    private Runnable pendingTransfer;
    private Handler pendingHandler;
    private String pendingPermission;

    private static final java.util.concurrent.Executor TRANSFERS =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private enum Action { DOWNLOAD, UPLOAD, PHOTOS }

    public FTPManager(MainActivity mainActivity) {
        activity = mainActivity;
    }

    public void uploadTestFile(String host, String name, String subdirectory, File source) throws IOException {
        new FtpFileUploader().upload(resolveHost(host),
                port, uname, haslo, "/" + NEKOMOBILE_PATH + (subdirectory.isEmpty() ? "" : "/" + subdirectory), name, source);
    }

    public File downloadTestFile(String host, String name, File directory) throws IOException {
        return new FtpFileDownloader().download(resolveHost(host),
                port, uname, haslo, "/" + NEKOMOBILE_PATH, name, directory);
    }

    public void download(Handler handler) {
        start(Action.DOWNLOAD, handler);
    }

    public void upload(Handler handler) {
        start(Action.UPLOAD, handler);
    }

    public void uploadFiles(Handler handler) {
        start(Action.PHOTOS, handler);
    }

    private void start(Action action, Handler handler) {
        String host = ftpHost;
        Runnable transfer = () -> TRANSFERS.execute(() -> sync(action, host, handler));
        String permission = action == Action.UPLOAD ? Manifest.permission.READ_EXTERNAL_STORAGE
                : Manifest.permission.WRITE_EXTERNAL_STORAGE;
        if (activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            transfer.run();
        } else if (pendingTransfer == null) {
            pendingTransfer = transfer;
            pendingHandler = handler;
            pendingPermission = permission;
            activity.requestPermissions(new String[]{permission}, REQUEST_FTP_STORAGE);
        }
    }

    public void onPermissionResult(int requestCode) {
        if (requestCode != REQUEST_FTP_STORAGE || pendingTransfer == null) return;
        Runnable transfer = pendingTransfer;
        Handler handler = pendingHandler;
        pendingTransfer = null;
        pendingHandler = null;
        if (activity.checkSelfPermission(pendingPermission) == PackageManager.PERMISSION_GRANTED) {
            transfer.run();
        } else {
            handler.obtainMessage(0, "Speicherzugriff für den FTP-Abgleich erforderlich.").sendToTarget();
        }
    }

    private void sync(Action action, String host, Handler handler) {
        FtpProductionSync batch = new FtpProductionSync(new FtpTransferSession(host, port, uname, haslo),
                message -> handler.obtainMessage(0, message).sendToTarget());
        try {
            if (action == Action.PHOTOS) {
                batch.upload("/" + BILDER_PATH, new File(GlobalConst.PATH_NEKOMOBILE_PICTURES), "/" + BILDER_PATH);
            } else {
                String[][] paths = {{NEKOMOBILE_PATH, GlobalConst.PATH_NEKOMOBILE},
                        {SONTEX_PATH, GlobalConst.PATH_SONTEX}, {EXIM_PATH, GlobalConst.PATH_EXIM},
                        {QUNDIS_PATH, GlobalConst.PATH_QUNDIS}};
                for (String[] path : paths) {
                    if (action == Action.DOWNLOAD) batch.download("/" + path[0], new File(path[1]));
                    else batch.upload("/" + path[0], new File(path[1]), "/" + BILDER_PATH);
                }
            }
            handler.obtainMessage(0, batch.summary()).sendToTarget();
        } catch (IOException | SecurityException ex) {
            Log.e("FTPManager", "FTP-Abgleich mit " + host, ex);
            handler.obtainMessage(0, "FTP-Fehler: " + ex.getMessage() + "\n" + batch.summary()).sendToTarget();
        }
    }

    private static String resolveHost(String host) {
        return host.trim().isEmpty() ? DEFAULT_HOST : host.trim();
    }

    public void setFtpHost(String host) {
        ftpHost = resolveHost(host);
    }

    public String getFtpHost() {
        return ftpHost;
    }
}
