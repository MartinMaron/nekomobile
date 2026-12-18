package de.eneko.nekomobile.activities.nekoauskunft;

import android.content.Context;
import android.os.Bundle;
import android.support.v4.app.LoaderManager;
import android.support.v4.content.AsyncTaskLoader;
import android.support.v4.content.Loader;
import android.support.v7.app.ActionBar;
import android.support.v7.app.AppCompatActivity;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import de.eneko.nekomobile.CredentialStore;
import de.eneko.nekomobile.R;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class NekoliegenschaftListActivity extends AppCompatActivity
        implements LoaderManager.LoaderCallbacks<NekoliegenschaftListActivity.Result> {
    private static final String QUERY = "query";
    private EditText query;
    private TextView status;
    private ArrayAdapter<Property> rows;
    private String submitted;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_neko_liegenschaften);
        ActionBar bar = getSupportActionBar();
        if (bar != null) bar.setDisplayHomeAsUpEnabled(true);
        query = findViewById(R.id.nekoPropertyQuery);
        status = findViewById(R.id.nekoPropertyStatus);
        ListView list = findViewById(R.id.nekoPropertyResults);
        rows = new ArrayAdapter<>(this, R.layout.neko_property_row);
        list.setAdapter(rows);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Property property = rows.getItem(position);
            if (property != null) {
                startActivity(NekoliegenschaftdetailActivity.forProperty(this, property.guid, property.address));
            }
        });
        findViewById(R.id.nekoPropertySubmit).setOnClickListener(v -> submit());
        query.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            submit();
            return true;
        });
        if (saved != null && saved.containsKey(QUERY)) {
            submitted = saved.getString(QUERY);
            showStatus(getString(R.string.neko_property_loading));
            getSupportLoaderManager().initLoader(0, saved, this);
        }
    }

    private void submit() {
        String term = query.getText().toString().trim();
        if (term.codePointCount(0, term.length()) < 3) {
            query.setError(getString(R.string.neko_property_empty_query));
            return;
        }
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(query.getWindowToken(), 0);
        submitted = term;
        rows.clear();
        showStatus(getString(R.string.neko_property_loading));
        Bundle args = new Bundle();
        args.putString(QUERY, term);
        getSupportLoaderManager().restartLoader(0, args, this);
    }

    private void showStatus(String text) {
        status.setText(text);
        status.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override public Loader<Result> onCreateLoader(int id, Bundle args) {
        return new SearchLoader(this, args.getString(QUERY));
    }

    @Override public void onLoadFinished(Loader<Result> loader, Result result) {
        rows.clear();
        rows.addAll(result.addresses);
        showStatus(result.error != null ? result.error :
                (rows.isEmpty() ? getString(R.string.neko_property_empty) : ""));
    }

    @Override public void onLoaderReset(Loader<Result> loader) { }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (submitted != null) out.putString(QUERY, submitted);
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private static class Property {
        final String guid;
        final String address;

        Property(JSONObject json) {
            guid = value(json, "BUD_GUID");
            address = label(json);
        }

        @Override public String toString() {
            return address;
        }
    }

    static class Result {
        final List<Property> addresses = new ArrayList<>();
        String error;
    }

    private static class SearchLoader extends AsyncTaskLoader<Result> {
        private static final OkHttpClient CLIENT = new OkHttpClient.Builder().followRedirects(false).build();
        private static final HttpUrl ENDPOINT = HttpUrl.parse(
                "https://nekoweb.e-neko.eu/api/nekomobile/liegenschaften/search");
        private final String term;
        private volatile Call call;
        private Result cached;

        SearchLoader(Context context, String term) {
            super(context);
            this.term = term;
        }

        @Override protected void onStartLoading() {
            if (cached == null) forceLoad();
            else deliverResult(cached);
        }

        @Override public Result loadInBackground() {
            Result result = new Result();
            try {
                String token = CredentialStore.read(getContext()).nekoApiToken;
                if (token.isEmpty() || !token.matches("[!-~]+")) {
                    result.error = "Bitte in den Einstellungen ein gültiges NEKO-API-Token hinterlegen.";
                    return result;
                }
                Request request = new Request.Builder()
                        .url(ENDPOINT.newBuilder().addQueryParameter("q", term).build())
                        .header("Authorization", "Bearer " + token)
                        .header("Accept", "application/json").build();
                call = CLIENT.newCall(request);
                if (isLoadInBackgroundCanceled()) return result;
                try (Response response = call.execute()) {
                    if (response.code() == 401 || response.code() == 403) {
                        result.error = "Zugriff verweigert (HTTP " + response.code()
                                + "). Bitte NEKO-API-Token und Berechtigung prüfen.";
                    } else if (!response.isSuccessful()) {
                        result.error = "Suche fehlgeschlagen (HTTP " + response.code() + ").";
                    } else if (response.body() == null) {
                        result.error = "Die NEKO-API hat keine Suchantwort geliefert.";
                    } else {
                        JSONArray data = new JSONObject(response.body().string()).getJSONArray("data");
                        for (int i = 0; i < data.length(); i++) {
                            result.addresses.add(new Property(data.getJSONObject(i)));
                        }
                    }
                }
            } catch (IOException e) {
                result.error = "Suche fehlgeschlagen: " + e.getLocalizedMessage();
            } catch (JSONException e) {
                result.addresses.clear();
                result.error = "Die Suchantwort der NEKO-API konnte nicht gelesen werden.";
            } finally {
                call = null;
            }
            return result;
        }

        @Override public void deliverResult(Result result) {
            if (isReset()) return;
            cached = result;
            super.deliverResult(result);
        }

        @Override public void cancelLoadInBackground() {
            super.cancelLoadInBackground();
            Call running = call;
            if (running != null) running.cancel();
        }

        @Override protected void onReset() {
            super.onReset();
            cancelLoad();
            cached = null;
        }
    }

    private static String value(JSONObject object, String key) {
        return object == null || object.isNull(key) ? "" : object.optString(key).trim();
    }

    private static String label(JSONObject property) {
        JSONObject address = property.optJSONObject("objektadresse");
        String postal = value(address, "adresstext").replace("\r\n", "\n");
        if (postal.isEmpty()) {
            String street = (value(address, "strasse") + " " + value(address, "hausnummer")).trim();
            String town = (value(address, "postleitzahl") + " " + value(address, "ort")).trim();
            postal = (street + "\n" + town).trim();
        }
        return postal.isEmpty() ? "Keine Objektadresse hinterlegt" : postal;
    }
}
