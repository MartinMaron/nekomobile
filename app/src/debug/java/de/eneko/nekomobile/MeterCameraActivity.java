package de.eneko.nekomobile;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import de.eneko.nekomobile.controllers.FileFactory;
import de.eneko.nekomobile.controllers.PhotoHandler;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;

/** Debug-Sucher für die vorhandene Support-Library-App. */
@SuppressWarnings("deprecation")
public class MeterCameraActivity extends Activity implements SurfaceHolder.Callback {
    private SurfaceView preview;
    private Button shutter;
    private Camera camera;
    private File output;
    private boolean resumed;
    private boolean saved;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (getIntent().getStringExtra("directory") == null || getIntent().getStringExtra("altPrefix") == null) {
            finish();
            return;
        }
        setContentView(R.layout.meter_camera);
        RadioGroup choice = findViewById(R.id.meterChoice);
        TextView label = findViewById(R.id.meterLabel);
        choice.setOnCheckedChangeListener((group, id) -> label.setText(id == R.id.newMeter
                ? "Neuzähler · " + getIntent().getStringExtra("neuLabel")
                : "Altzähler · " + getIntent().getStringExtra("altLabel")));
        boolean hasNew = getIntent().hasExtra("neuPrefix");
        choice.setVisibility(hasNew ? View.VISIBLE : View.GONE);
        choice.check(hasNew ? R.id.newMeter : R.id.oldMeter);
        preview = findViewById(R.id.meterPreview);
        shutter = findViewById(R.id.shutter);
        preview.getHolder().addCallback(this);
        shutter.setOnClickListener(v -> capture());
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != 1) return;
        if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED)
            fail("Kamerazugriff wurde nicht erlaubt");
        else openPreview();
    }

    private void openPreview() {
        if (!resumed || isFinishing() || camera != null || preview == null ||
                !preview.getHolder().getSurface().isValid() ||
                checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            Camera.CameraInfo info = new Camera.CameraInfo();
            int id = 0;
            for (; id < Camera.getNumberOfCameras(); id++) {
                Camera.getCameraInfo(id, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) break;
            }
            camera = Camera.open(id);
            Camera.Parameters params = camera.getParameters();
            int rotation = getWindowManager().getDefaultDisplay().getRotation() * 90;
            int angle = (info.orientation - rotation + 360) % 360;
            camera.setDisplayOrientation(angle);
            params.setRotation(angle);
            List<String> modes = params.getSupportedFocusModes();
            if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(params);
            Camera.Size size = params.getPreviewSize();
            View area = findViewById(R.id.previewArea);
            double ratio = angle % 180 == 0 ? (double) size.width / size.height : (double) size.height / size.width;
            int width = Math.min(area.getWidth(), (int) (area.getHeight() * ratio));
            if (width > 0) preview.setLayoutParams(new FrameLayout.LayoutParams(width,
                    (int) (width / ratio), android.view.Gravity.CENTER));
            camera.setPreviewDisplay(preview.getHolder());
            camera.startPreview();
            shutter.setEnabled(true);
            findViewById(R.id.oldMeter).setEnabled(true);
            findViewById(R.id.newMeter).setEnabled(true);
        } catch (IOException | RuntimeException e) {
            fail("Kameravorschau konnte nicht gestartet werden");
        }
    }

    private void capture() {
        if (camera == null || !shutter.isEnabled()) return;
        shutter.setEnabled(false);
        RadioGroup choice = findViewById(R.id.meterChoice);
        String prefix = getIntent().getStringExtra(choice.getCheckedRadioButtonId() == R.id.newMeter ? "neuPrefix" : "altPrefix");
        findViewById(R.id.oldMeter).setEnabled(false);
        findViewById(R.id.newMeter).setEnabled(false);
        try {
            camera.takePicture(null, null, (bytes, source) -> {
                if (source != camera || isFinishing()) return;
                if (bytes == null || bytes.length == 0) { fail("Aufnahme fehlgeschlagen"); return; }
                try {
                    output = FileFactory.getInstance().createJpgFile(new File(getIntent().getStringExtra("directory")), prefix);
                    try (FileOutputStream stream = new FileOutputStream(output)) {
                        stream.write(bytes);
                    }
                } catch (IOException e) {
                    fail("Foto konnte nicht gespeichert werden");
                    return;
                }
                PhotoHandler.getInstance().registerMeterPhoto(output);
                saved = true;
                setResult(RESULT_OK);
                finish();
            });
        } catch (RuntimeException e) { fail("Aufnahme fehlgeschlagen"); }
    }

    private void fail(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        finish();
    }

    private void closeCamera() {
        if (shutter != null) shutter.setEnabled(false);
        if (camera != null) {
            camera.release();
            camera = null;
        }
    }

    @Override protected void onResume() { super.onResume(); resumed = true; openPreview(); }
    @Override protected void onPause() { resumed = false; closeCamera(); super.onPause(); }
    @Override public void surfaceCreated(SurfaceHolder holder) { openPreview(); }
    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) { openPreview(); }
    @Override public void surfaceDestroyed(SurfaceHolder holder) { closeCamera(); }
    @Override protected void onDestroy() {
        if (isFinishing() && !saved && output != null) output.delete();
        super.onDestroy();
    }
}
