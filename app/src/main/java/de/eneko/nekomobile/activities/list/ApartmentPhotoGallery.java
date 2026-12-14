package de.eneko.nekomobile.activities.list;

import android.graphics.Rect;
import android.support.v7.app.AlertDialog;
import android.support.v7.app.AppCompatActivity;
import android.view.View;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.RequestOptions;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.eneko.nekomobile.R;
import de.eneko.nekomobile.controllers.ApartmentPhotos;

final class ApartmentPhotoGallery {
    private final AppCompatActivity activity;
    private final ApartmentPhotos photos;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ListView todos;
    private final RadioGroup rows;
    private final ImageView preview;
    private String selectedName;
    private final TextView message;
    private boolean closed;

    ApartmentPhotoGallery(AppCompatActivity activity, ListView todos, ApartmentPhotos photos, String selectedName) {
        this.activity = activity;
        this.photos = photos;
        this.todos = todos;
        this.selectedName = selectedName;
        View footer = activity.getLayoutInflater().inflate(R.layout.apartment_gallery, todos, false);
        message = footer.findViewById(R.id.galleryMessage);
        preview = footer.findViewById(R.id.galleryPreview);
        rows = footer.findViewById(R.id.galleryPhotos);
        todos.addFooterView(footer, null, false);
    }

    void refresh() {
        worker.execute(() -> {
            try {
                List<File> found = photos.list();
                activity.runOnUiThread(() -> showItems(found, R.string.gallery_empty));
            } catch (IOException | SecurityException e) {
                activity.runOnUiThread(() -> showItems(Collections.emptyList(), R.string.gallery_unavailable));
            }
        });
    }

    private void showItems(List<File> found, int emptyMessage) {
        if (closed) return;
        rows.clearCheck();
        rows.removeAllViews();
        boolean empty = found.isEmpty();
        message.setText(emptyMessage);
        message.setVisibility(empty ? View.VISIBLE : View.GONE);
        preview.setVisibility(empty ? View.GONE : View.VISIBLE);
        rows.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) {
            Glide.with(activity).clear(preview);
            preview.setOnClickListener(null);
            return;
        }

        int selected = 0;
        for (int i = 0; i < found.size(); i++) {
            File file = found.get(i);
            String label = activity.getString(R.string.gallery_photo_label, i + 1, photos.caption(file));
            RadioButton row = (RadioButton) activity.getLayoutInflater()
                    .inflate(R.layout.apartment_photo_row, rows, false);
            row.setId(View.generateViewId());
            row.setText(label);
            rows.addView(row);
            row.setOnClickListener(v -> {
                select(file, row);
                Rect visible = new Rect();
                if (!preview.getLocalVisibleRect(visible) || visible.top > 0) {
                    todos.setSelectionFromTop(todos.getCount() - 1, todos.getPaddingTop());
                }
            });
            if (file.getName().equals(selectedName)) selected = i;
        }
        select(found.get(selected), (RadioButton) rows.getChildAt(selected));
    }

    private void select(File file, RadioButton row) {
        rows.check(row.getId());
        selectedName = file.getName();
        String label = row.getText().toString();
        preview.setContentDescription(activity.getString(R.string.gallery_open_photo, label));
        preview.setOnClickListener(v -> open(file, label));
        load(file, preview);
    }

    String getSelectedName() {
        return selectedName;
    }

    void close() {
        closed = true;
        worker.shutdown();
    }

    private void load(File file, ImageView image) {
        Glide.with(activity).load(file).apply(new RequestOptions()
                .diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                .error(android.R.drawable.ic_dialog_alert)).into(image);
    }

    private void open(File file, String label) {
        ImageView preview = new ImageView(activity);
        preview.setContentDescription(label);
        preview.setAdjustViewBounds(true);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int height = activity.getResources().getDisplayMetrics().heightPixels / 2;
        preview.setMinimumHeight(height);
        preview.setMaxHeight(height);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(label)
                .setView(preview)
                .setPositiveButton(R.string.gallery_rotate, null)
                .setNegativeButton(R.string.gallery_close, null)
                .setNeutralButton(R.string.gallery_delete, null)
                .show();
        load(file, preview);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> change(file, dialog, preview, false));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                new AlertDialog.Builder(activity)
                        .setMessage(R.string.gallery_confirm_delete)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.gallery_delete, (d, which) -> change(file, dialog, preview, true))
                        .show());
    }

    private void change(File file, AlertDialog dialog, ImageView preview, boolean delete) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
        worker.execute(() -> {
            try {
                if (delete) photos.delete(file);
                else photos.rotateRight(file);
                activity.runOnUiThread(() -> {
                    if (closed || activity.isFinishing()) return;
                    refresh();
                    if (!dialog.isShowing()) return;
                    if (delete) dialog.dismiss();
                    else {
                        load(file, preview);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
                    }
                });
            } catch (IOException | SecurityException e) {
                activity.runOnUiThread(() -> {
                    if (closed || activity.isFinishing()) return;
                    dialog.dismiss();
                    refresh();
                    new AlertDialog.Builder(activity)
                            .setMessage(activity.getString(R.string.gallery_change_failed, e.getLocalizedMessage()))
                            .setPositiveButton(android.R.string.ok, null).show();
                });
            }
        });
    }

}
