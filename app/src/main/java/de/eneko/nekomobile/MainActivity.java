package de.eneko.nekomobile;

import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.content.res.Configuration;
import android.graphics.Point;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.support.design.widget.NavigationView;
import android.support.v4.view.GravityCompat;
import android.support.v4.widget.DrawerLayout;
import android.support.v7.app.ActionBarDrawerToggle;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.widget.Toolbar;
import android.view.Display;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import android.widget.TextView;
import android.content.SharedPreferences;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.File;
import java.io.InputStream;
import java.nio.file.StandardCopyOption;
import java.nio.file.Files;
import de.eneko.nekomobile.framework.ftp.PublicDownloads;

import java.io.IOException;

import de.eneko.nekomobile.activities.FtpPhotoArchiveActivity;
import de.eneko.nekomobile.activities.nekoauskunft.NekoliegenschaftListActivity;
import de.eneko.nekomobile.controllers.Dict;
import de.eneko.nekomobile.controllers.FileHandler;
import de.eneko.nekomobile.framework.ftp.FTPManager;
import de.eneko.nekomobile.framework.ftp.FtpTransferHistory;
import de.eneko.nekomobile.listener.MainActivityOnClickListener;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;


public class MainActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener {

    private static final String TAG = MainActivity.class.getName();
    HandlerThread handlerThread = null;
    Handler requestHandler = null;
    private FtpTransferHistory transferHistory;
    private TextView downloadResult;
    private TextView uploadResult;
    private TextView photoResult;
    private TextView transferStatus;
    private View transferProgress;
    private final SharedPreferences.OnSharedPreferenceChangeListener statusListener =
            (preferences, key) -> refreshTransferStatus();


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);


        Configuration config = getResources().getConfiguration();

        // erstellen der Activity
        setContentView(R.layout.activity_main);
        
        // initialisierung listener
        MainActivityOnClickListener mainActivityOnClickListener = new MainActivityOnClickListener(this);

        // init Toolbar
        Toolbar toolbar = findViewById(R.id.toolbar);
        String employee = EmployeeSettings.getName(this);
        toolbar.setTitle(R.string.app_name);
        toolbar.setSubtitle(getString(R.string.home_employee, employee.isEmpty() ? employee
                : Character.toUpperCase(employee.charAt(0)) + employee.substring(1)));
        setSupportActionBar(toolbar);

        Display display = getWindowManager().getDefaultDisplay();
        Point size = new Point();
        display.getSize(size);
        int width = size.x;
        int height = size.y;



        // init DrawerLayout
        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawer, toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close);
        drawer.addDrawerListener(toggle);
        toggle.syncState();
        // init NavigationView
        NavigationView navigationView = findViewById(R.id.nav_view);
        navigationView.setNavigationItemSelectedListener(this);

        // init Buttons
        Button btCmdGetRoutes = findViewById(R.id.btCmdGetRoutes);
        btCmdGetRoutes.setOnClickListener(mainActivityOnClickListener);

        /* Create HandlerThread to run Network or IO operations */
        handlerThread = new HandlerThread("FTP_Operation");
        handlerThread.start();
        /* Create a Handler for HandlerThread to post Runnable object */
        requestHandler = new Handler(handlerThread.getLooper());
        transferProgress = findViewById(R.id.homeTransferProgress);
        transferStatus = findViewById(R.id.homeTransferStatus);
        downloadResult = findViewById(R.id.homeDownloadResult);
        uploadResult = findViewById(R.id.homeUploadResult);
        photoResult = findViewById(R.id.homePhotoResult);
        transferHistory = new FtpTransferHistory(this, employee);
        transferHistory.listen(statusListener);
        refreshTransferStatus();

        findViewById(R.id.btCmdFtpDownload).setOnClickListener(v ->
                FileHandler.getInstance().getFTPManager().start(FTPManager.Action.DOWNLOAD));
        findViewById(R.id.btCmdFtpUpload).setOnClickListener(v ->
                FileHandler.getInstance().getFTPManager().start(FTPManager.Action.UPLOAD));
        findViewById(R.id.btCmdFtpPhotoUpload).setOnClickListener(v ->
                FileHandler.getInstance().getFTPManager().start(FTPManager.Action.PHOTOS));

        findViewById(R.id.btNekoProperties).setOnClickListener(v ->
                startActivity(new Intent(this, NekoliegenschaftListActivity.class)));
        findViewById(R.id.btFtpArchive).setOnClickListener(v ->
                startActivity(new Intent(this, FtpPhotoArchiveActivity.class)));

        //registerNetworkCallback();

        initializeHlptas();
    }


    private void refreshTransferStatus() {
        String progress = transferHistory.progress();
        transferProgress.setVisibility(progress.isEmpty() ? View.GONE : View.VISIBLE);
        showStatus(transferStatus, progress);
        showStatus(downloadResult, transferHistory.result(FTPManager.Action.DOWNLOAD));
        showStatus(uploadResult, transferHistory.result(FTPManager.Action.UPLOAD));
        showStatus(photoResult, transferHistory.result(FTPManager.Action.PHOTOS));
    }

    private void showStatus(TextView view, String message) {
        if (!android.text.TextUtils.equals(message, view.getText())) view.setText(message);
        view.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void initializeHlptas(){
        FileHandler.getInstance().setFTPManager(new FTPManager(this, transferHistory));
        Dict.getInstance().initializeHelpers(this);
    }


    @Override
    protected void onDestroy() {
        transferHistory.stopListening(statusListener);
        handlerThread.quitSafely();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
    }

    @Override
    public void onBackPressed() {
        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        if (drawer.isDrawerOpen(GravityCompat.START)) {
            drawer.closeDrawer(GravityCompat.START);
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate the menu; this adds items to the action bar if it is present.
        getMenuInflater().inflate(R.menu.main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem credentials = menu.findItem(R.id.action_credentials);
        try {
            credentials.setTitle(CredentialStore.read(this).complete()
                    ? "Zugangsdaten" : "Zugangsdaten (unvollständig)");
        } catch (IOException ex) {
            credentials.setTitle("Zugangsdaten (nicht lesbar)");
        }
        return super.onPrepareOptionsMenu(menu);
    }

    private static final int REQUEST_UPLOAD_DOCUMENT = 4103;

    private void selectUploadFile() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildRootUri("com.android.providers.downloads.documents", "downloads"));
        startActivityForResult(picker, REQUEST_UPLOAD_DOCUMENT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_UPLOAD_DOCUMENT || resultCode != RESULT_OK || data == null
                || data.getData() == null) return;
        Uri uri = data.getData();
        requestHandler.post(() -> {
            try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                    null, null, null)) {
                if (cursor == null || !cursor.moveToFirst() || cursor.isNull(0)) {
                    throw new IOException(getString(R.string.ftp_upload_unreadable));
                }
                String name = cursor.getString(0);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.FtpTestDialog);
                    EditText folder = new EditText(builder.getContext());
                    folder.setSingleLine(true);
                    folder.setHint(R.string.ftp_upload_folder_hint);
                    builder.setView(folder)
                            .setTitle(R.string.ftp_upload_test_title)
                            .setMessage(getString(R.string.ftp_upload_confirm, name, FileHandler.getInstance().getFTPManager().getNekomobilePath()))
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.ftp_upload_start, (dialog, which) -> uploadFile(uri, name, folder.getText().toString()))
                            .show();
                });
            } catch (IOException | RuntimeException ex) {
                showUploadResult(ex.getMessage());
            }
        });
    }

    private void uploadFile(Uri uri, String name, String folder) {
        FTPManager ftp = FileHandler.getInstance().getFTPManager();
        Toast.makeText(this, getString(R.string.ftp_upload_running, name), Toast.LENGTH_SHORT).show();
        requestHandler.post(() -> {
            try {
                File source = File.createTempFile("ftp-upload-", ".tmp", getCacheDir());
                try {
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new IOException(getString(R.string.ftp_upload_unreadable));
                        Files.copy(in, source.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                    String warning = ftp.uploadTestFile(name, folder, source);
                    String target = ftp.getNekomobilePath() + (folder.isEmpty() ? "" : "/" + folder);
                    String result = getString(R.string.ftp_upload_result, target, name, source.length());
                    showUploadResult(warning == null ? result : result + "\nHinweis: " + warning);
                } finally {
                    source.delete();
                }
            } catch (IOException | SecurityException ex) {
                showUploadResult(ex.getMessage());
            }
        });
    }

    private void showUploadResult(String message) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) {
                new AlertDialog.Builder(this, R.style.FtpTestDialog).setTitle(R.string.ftp_upload_test_title)
                        .setMessage(message).setPositiveButton(android.R.string.ok, null).show();
            }
        });
    }

    private static final int REQUEST_PUBLIC_DOWNLOAD = 4102;

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        FileHandler.getInstance().getFTPManager().onPermissionResult(requestCode);
        if (requestCode == REQUEST_PUBLIC_DOWNLOAD) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                showFtpTest();
            } else {
                Toast.makeText(this, R.string.ftp_test_storage_permission, Toast.LENGTH_LONG).show();
            }
        }
    }

    private void showFtpTest() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_PUBLIC_DOWNLOAD);
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.FtpTestDialog);
        EditText filename = new EditText(builder.getContext());
        filename.setSingleLine(true);
        builder
                .setTitle(R.string.ftp_test_title)
                .setMessage(getString(R.string.ftp_test_prompt, FileHandler.getInstance().getFTPManager().getNekomobilePath()))
                .setView(filename)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.ftp_test_start, (dialog, which) -> {
                    String name = filename.getText().toString();
                    FTPManager ftp = FileHandler.getInstance().getFTPManager();
                    Toast.makeText(this, getString(R.string.ftp_test_running, name), Toast.LENGTH_SHORT).show();
                    requestHandler.post(() -> {
                        String result;
                        try {
                            File staging = Files.createTempDirectory(getCacheDir().toPath(), "ftp-test-").toFile();
                            try {
                                File file = ftp.downloadTestFile(name, staging);
                                try {
                                    String savedName = PublicDownloads.save(this, file);
                                    result = getString(R.string.ftp_test_result, savedName, file.length());
                                } finally {
                                    file.delete();
                                }
                            } finally {
                                staging.delete();
                            }
                        } catch (IOException | SecurityException ex) {
                            result = ex.getMessage();
                        }
                        String message = result;
                        runOnUiThread(() -> {
                            if (!isFinishing() && !isDestroyed()) {
                                new AlertDialog.Builder(this, R.style.FtpTestDialog).setTitle(R.string.ftp_test_title)
                                        .setMessage(message).setPositiveButton(android.R.string.ok, null).show();
                            }
                        });
                    });
                }).show();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.
        int id = item.getItemId();

        //noinspection SimplifiableIfStatement
        if (id == R.id.action_ftp_upload_test) {
            selectUploadFile();
            return true;
        }
        if (id == R.id.action_ftp_test) {
            showFtpTest();
            return true;
        }
        if (id == R.id.action_credentials) {
            CredentialDialog.show(this);
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onNavigationItemSelected(MenuItem item) {
        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        drawer.closeDrawer(GravityCompat.START);
        if (item.getItemId() == R.id.nav_archive_files) {
            confirmArchiveFiles();
        }
        return true;
    }

    private void confirmArchiveFiles() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.home_archive_confirm)
                .setMessage(R.string.home_archive_explanation)
                .setNegativeButton(R.string.btCancel, null)
                .setPositiveButton(R.string.home_archive_action,
                        (ignored, which) -> FileHandler.getInstance().archiveAllFiles())
                .show();
    }
}
