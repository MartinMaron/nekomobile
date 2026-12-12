package de.eneko.nekomobile.activities;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.support.v7.app.ActionBar;
import android.support.v7.app.AppCompatActivity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.Target;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import de.eneko.nekomobile.R;
import de.eneko.nekomobile.framework.ftp.FtpPhotoArchive;
import de.eneko.nekomobile.framework.ftp.FtpPhotoArchive.Entry;

public class FtpPhotoArchiveActivity extends AppCompatActivity {
    private final ArrayList<String> folders = new ArrayList<>();
    private final List<Entry> visible = new ArrayList<>();
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private FtpPhotoArchive archive;
    private Future<?> task;
    private int generation;
    private List<Entry> entries;
    private List<Entry> addresses;
    private String selectedName;
    private File previewFile;
    private RequestManager images;
    private EditText search;
    private TextView status;
    private Button retry;
    private ImageView preview;
    private ListView list;
    private ArrayAdapter<String> rows;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_ftp_photo_archive);
        archive = new FtpPhotoArchive(this);
        images = Glide.with(this);
        search = findViewById(R.id.archiveSearch);
        status = findViewById(R.id.archiveStatus);
        retry = findViewById(R.id.archiveRetry);
        preview = findViewById(R.id.archivePreview);
        list = findViewById(R.id.archiveEntries);
        rows = new ArrayAdapter<>(this, R.layout.ftp_archive_row);
        list.setAdapter(rows);
        ActionBar bar = getSupportActionBar();
        if (bar != null) bar.setDisplayHomeAsUpEnabled(true);
        if (saved != null) {
            ArrayList<String> path = saved.getStringArrayList("folders");
            if (path != null) folders.addAll(path);
            selectedName = saved.getString("photo");
            search.setText(saved.getString("query", ""));
        }
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (folders.isEmpty() && entries != null) showRows();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        list.setOnItemClickListener((parent, view, pos, id) -> {
            Entry item = visible.get(pos);
            if (item.folder) {
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(search.getWindowToken(), 0);
                search.clearFocus();
                folders.add(item.name);
                selectedName = null;
                openFolder();
            } else {
                selectPhoto(pos);
            }
        });
        openFolder();
    }

    private void openFolder() {
        int request = nextRequest();
        clearPreview();
        preview.setVisibility(View.GONE);
        entries = null;
        visible.clear();
        rows.clear();
        list.clearChoices();
        boolean root = folders.isEmpty();
        search.setVisibility(root ? View.VISIBLE : View.GONE);
        ActionBar bar = getSupportActionBar();
        if (bar != null) {
            List<String> names = new ArrayList<>();
            for (String folder : folders) names.add(FtpPhotoArchive.displayName(folder));
            bar.setSubtitle(root ? FtpPhotoArchive.ROOT : android.text.TextUtils.join(" / ", names));
        }
        if (root && addresses != null) {
            entries = addresses;
            showRows();
            return;
        }
        message(getString(R.string.ftp_archive_loading_folders), null);
        List<String> path = new ArrayList<>(folders);
        task = worker.submit(() -> {
            try {
                List<Entry> found = archive.list(path);
                runOnUiThread(() -> {
                    if (generation != request) return;
                    entries = found;
                    if (root) addresses = found;
                    showRows();
                });
            } catch (IOException | SecurityException e) {
                failed(request, e, this::openFolder);
            }
        });
    }

    private void showRows() {
        boolean root = folders.isEmpty();
        visible.clear();
        List<String> labels = new ArrayList<>();
        int firstPhoto = -1;
        int selected = -1;
        int photoNumber = 0;
        String query = search.getText().toString();
        for (Entry entry : entries) {
            if (root && !entry.matches(query)) continue;
            int index = visible.size();
            visible.add(entry);
            if (entry.folder) {
                labels.add(root ? entry.label() : getString(R.string.ftp_archive_folder, entry.label()));
            } else {
                if (firstPhoto < 0) firstPhoto = index;
                if (entry.name.equals(selectedName)) selected = index;
                labels.add(getString(R.string.gallery_photo_label, ++photoNumber, entry.label()));
            }
        }
        rows.clear();
        rows.addAll(labels);
        if (visible.isEmpty()) {
            int empty = !root ? R.string.ftp_archive_empty : entries.isEmpty()
                    ? R.string.ftp_archive_no_addresses : R.string.ftp_archive_no_match;
            message(getString(empty), null);
        } else if (firstPhoto >= 0) {
            selectPhoto(selected >= 0 ? selected : firstPhoto);
        } else {
            message("", null);
        }
    }

    private void selectPhoto(int index) {
        Entry photo = visible.get(index);
        int request = nextRequest();
        clearPreview();
        selectedName = photo.name;
        list.setItemChecked(index, true);
        preview.setContentDescription(rows.getItem(index));
        preview.setVisibility(View.VISIBLE);
        message(getString(R.string.ftp_archive_loading_photo), null);
        List<String> path = new ArrayList<>(folders);
        task = worker.submit(() -> {
            try {
                File file = archive.preview(path, photo);
                runOnUiThread(() -> {
                    if (generation != request) {
                        file.delete();
                        return;
                    }
                    previewFile = file;
                    images.load(file).apply(new RequestOptions().diskCacheStrategy(DiskCacheStrategy.NONE)
                            .skipMemoryCache(true)).listener(new RequestListener<Drawable>() {
                        @Override
                        public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target,
                                                       DataSource source, boolean first) {
                            if (generation == request) message("", null);
                            return false;
                        }

                        @Override
                        public boolean onLoadFailed(GlideException e, Object model, Target<Drawable> target, boolean first) {
                            if (generation == request) message(getString(R.string.ftp_archive_decode_error),
                                    () -> selectPhoto(index));
                            return false;
                        }
                    }).into(preview);
                });
            } catch (IOException | SecurityException e) {
                failed(request, e, () -> selectPhoto(index));
            }
        });
    }

    private void failed(int request, Exception error, Runnable again) {
        runOnUiThread(() -> {
            if (generation == request) message(getString(R.string.ftp_archive_error, error.getLocalizedMessage()), again);
        });
    }

    private void message(String text, Runnable again) {
        status.setText(text);
        status.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        retry.setVisibility(again == null ? View.GONE : View.VISIBLE);
        retry.setOnClickListener(again == null ? null : v -> again.run());
    }

    private int nextRequest() {
        if (task != null) task.cancel(true);
        return ++generation;
    }

    private void clearPreview() {
        images.clear(preview);
        if (previewFile != null) {
            previewFile.delete();
            previewFile = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (folders.isEmpty()) {
            super.onBackPressed();
        } else {
            folders.remove(folders.size() - 1);
            selectedName = null;
            openFolder();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList("folders", new ArrayList<>(folders));
        out.putString("photo", selectedName);
        out.putString("query", search.getText().toString());
    }

    @Override
    protected void onDestroy() {
        nextRequest();
        worker.shutdownNow();
        clearPreview();
        super.onDestroy();
    }
}
