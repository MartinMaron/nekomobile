package de.eneko.nekomobile.framework.ftp;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.support.v4.app.ActivityCompat;
import android.support.v4.content.ContextCompat;

import org.apache.commons.net.ftp.FTPFile;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;

import de.eneko.nekomobile.GlobalConst;
import de.eneko.nekomobile.MainActivity;


public class FTPManager {
    private static final String TAG = FTPManager.class.getName();
    public static final String NEKOMOBILE_PATH = GlobalConst.NEKOMOBILE_USER + "/nekomobile";
    public static final String QUNDIS_PATH = GlobalConst.NEKOMOBILE_USER + "/qundis";
    public static final String SONTEX_PATH = GlobalConst.NEKOMOBILE_USER + "/sontex";
    public static final String EXIM_PATH = GlobalConst.NEKOMOBILE_USER + "/exim";
    public static final String BILDER_PATH = GlobalConst.NEKOMOBILE_USER + "/bilder";

    private String uname = "nekoadmin";
    private String haslo = "neko2008";
    private int port = 21;
    private final MainActivity activity;
    private static final String DEFAULT_HOST = "eneko.zapto.org";
    private static final int STORAGE_REQUEST = 4100;
    private static final java.util.concurrent.Executor EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private String ftpHost = DEFAULT_HOST;
    private Runnable pendingTransfer;
    private String pendingPermission;

    public FTPManager(MainActivity activity) {
        this.activity = activity;
    }

    public void setFtpHost(String host) {
        ftpHost = host.trim().isEmpty() ? DEFAULT_HOST : host.trim();
    }

    public void download(Handler handler) {
        start(handler, true, false);
    }

    public void upload(Handler handler) {
        start(handler, false, false);
    }

    public void uploadFiles(Handler handler) {
        start(handler, false, true);
    }

    private void start(Handler handler, boolean download, boolean photos) {
        String host = ftpHost;
        Runnable transfer = () -> EXECUTOR.execute(() -> sync(handler, host, download, photos));
        String permission = download || photos ? Manifest.permission.WRITE_EXTERNAL_STORAGE
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED) {
            transfer.run();
        } else if (pendingTransfer == null) {
            pendingTransfer = transfer;
            pendingPermission = permission;
            ActivityCompat.requestPermissions(activity, new String[]{permission}, STORAGE_REQUEST);
        }
    }

    public void onPermissionResult(int requestCode, Handler handler) {
        if (requestCode != STORAGE_REQUEST || pendingTransfer == null) return;
        Runnable transfer = pendingTransfer;
        pendingTransfer = null;
        if (ContextCompat.checkSelfPermission(activity, pendingPermission) == PackageManager.PERMISSION_GRANTED) {
            transfer.run();
        } else {
            notify(handler, "FTP benötigt die Speicherfreigabe. Bitte in den App-Einstellungen erlauben.");
        }
    }

    private void sync(Handler handler, String host, boolean download, boolean photos) {
        int count = 0;
        try (FTPClientFunctions ftp = new FTPClientFunctions()) {
            ftp.connect(host, uname, haslo, port);
            String[][] paths = photos
                    ? new String[][]{{BILDER_PATH, GlobalConst.PATH_NEKOMOBILE_PICTURES}}
                    : new String[][]{{NEKOMOBILE_PATH, GlobalConst.PATH_NEKOMOBILE},
                            {SONTEX_PATH, GlobalConst.PATH_SONTEX}, {EXIM_PATH, GlobalConst.PATH_EXIM},
                            {QUNDIS_PATH, GlobalConst.PATH_QUNDIS}};
            for (String[] path : paths) {
                File local = new File(path[1]);
                if (!download && !local.exists()) continue;
                String remote = "/" + path[0];
                ftp.changeDirectory(remote);
                count += download ? downloadDirectory(ftp, local, handler) : uploadDirectory(ftp, local, remote, handler);
            }
            notify(handler, count + (download ? " Datei(en) heruntergeladen" : " Datei(en) hochgeladen"));
        } catch (IOException | RuntimeException e) {
            android.util.Log.e(TAG, "FTP-Abgleich mit " + host, e);
            notify(handler, "FTP-Fehler (" + host + "): " + e.getMessage());
        }
    }

    private int uploadDirectory(FTPClientFunctions ftp, File directory, String remote, Handler handler) throws IOException {
        File[] localFiles = directory.listFiles();
        if (localFiles == null) throw new IOException("Ordner nicht lesbar: " + directory);
        int count = 0;
        FTPFile[] entries = ftp.listFiles();
        for (File file : localFiles) {
            if (!file.isFile()) continue;
            String name = file.getName();
            if (name.startsWith("ftp-") && name.endsWith(".part")) continue;
            boolean photo = name.endsWith(".neko.jpg");
            FTPFile[] candidates = entries;
            if (photo) {
                String[] parts = name.split("#", -1);
                String[] folders = parts[0].split("@", -1);
                if (parts.length != 2 || folders.length != 2 || !isPhotoPathPart(folders[0])
                        || !isPhotoPathPart(folders[1]) || !isPhotoPathPart(parts[1])) continue;
                String base = "/" + BILDER_PATH;
                String property = base + "/" + folders[0];
                String destination = property + "/" + folders[1];
                ftp.changeDirectory(base);
                ftp.changeDirectory(property);
                ftp.changeDirectory(destination);
                ftp.verifyDirectory(destination);
                candidates = ftp.listFiles();
                name = parts[1];
            }
            int matches = 0;
            String targetName = name;
            for (FTPFile entry : candidates) {
                if (entry.isFile() && entry.getName().contains(name)) {
                    targetName = entry.getName();
                    matches++;
                }
            }
            if (matches == 0 || (matches == 1 && !targetName.contains("XXX_DONE_XXX_"))) {
                String remoteName = photo ? name : targetName;
                ftp.upload(file, remoteName);
                notify(handler, "Hochgeladen: " + remoteName);
                count++;
                if (photo && !file.delete()) throw new IOException("Hochgeladen, lokal nicht gelöscht: " + name);
            }
            if (photo) ftp.changeDirectory(remote);
        }
        return count;
    }

    private int downloadDirectory(FTPClientFunctions ftp, File directory, Handler handler) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Ordner fehlt: " + directory);
        int count = 0;
        for (FTPFile entry : ftp.listFiles()) {
            String name = entry.getName();
            if (!entry.isFile() || !new File(name).getName().equals(name)) continue;
            if (name.startsWith("XXX_DONE_XXX_")) {
                File original = new File(directory, name.substring("XXX_DONE_XXX_".length()));
                if (original.isFile()) archiveFile(directory, original);
            } else if (!new File(directory, name).exists()) {
                ftp.download(name, directory);
                notify(handler, "Heruntergeladen: " + name);
                count++;
            }
        }
        return count;
    }

    private void archiveFile(File directory, File original) throws IOException {
        File archive = new File(directory, "archive");
        if (!archive.isDirectory() && !archive.mkdirs()) throw new IOException("Archiv fehlt: " + archive);
        String stamp = new SimpleDateFormat("dd.MM.yyyy_HH", java.util.Locale.ROOT)
                .format(new Date(original.lastModified()));
        if (!original.renameTo(new File(archive, stamp + "_" + original.getName()))) {
            throw new IOException("Archivieren fehlgeschlagen: " + original.getName());
        }
    }

    private static void notify(Handler handler, String text) {
        handler.obtainMessage(0, text).sendToTarget();
    }

    private boolean isPhotoPathPart(String part) {
        return !part.trim().isEmpty() && !part.trim().equals(".") && !part.trim().equals("..")
                && !part.matches("(?s).*[/:\\\\\\p{Cntrl}].*");
    }
}
