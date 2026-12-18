package de.eneko.nekomobile.activities.nekoauskunft;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.support.v7.app.ActionBar;
import android.support.v7.app.AppCompatActivity;
import android.view.MenuItem;

import de.eneko.nekomobile.R;

public class NekoliegenschaftdetailActivity extends AppCompatActivity {
    private static final String ADDRESS = "objektadresse";

    static Intent forProperty(Context context, String guid, String address) {
        return new Intent(context, NekoliegenschaftdetailActivity.class)
                .putExtra("BUD_GUID", guid)
                .putExtra(ADDRESS, address);
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_neko_liegenschaft_detail);
        ActionBar bar = getSupportActionBar();
        if (bar != null) {
            bar.setDisplayHomeAsUpEnabled(true);
            String address = getIntent().getStringExtra(ADDRESS);
            if (address != null && !address.trim().isEmpty()) {
                String[] lines = address.trim().split("\\s*[\\r\\n]+\\s*", 2);
                bar.setTitle(lines[0]);
                if (lines.length > 1) bar.setSubtitle(lines[1].replace('\n', ' '));
            }
        }
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
