package de.eneko.nekomobile.activities.list;

import android.app.ListActivity;
import android.content.Intent;
import android.os.Bundle;
import android.support.v7.widget.Toolbar;
import de.eneko.nekomobile.R;
import android.view.View;
import android.widget.TextView;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.Comparator;

import de.eneko.nekomobile.MainActivity;
import de.eneko.nekomobile.activities.adapter.FileListViewAdapter;
import de.eneko.nekomobile.beans.Route;
import de.eneko.nekomobile.controllers.CurrentObjectNavigation;
import de.eneko.nekomobile.controllers.FileHandler;

public class FileListActivity extends ListActivity {

    private FileListViewAdapter mAdapter = null;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tour_list);
        getWindow().setStatusBarColor(getColor(R.color.home_primary));
        Toolbar toolbar = findViewById(R.id.tourToolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());
        FileHandler handler = FileHandler.getInstance();
        ArrayList<String> errors = handler.preLoadAllRoutes();
        ArrayList<Route> routes = new ArrayList<>(handler.getAllRoutes());
        routes.sort(Comparator.comparing(Route::getDatum));

        if (!errors.isEmpty()) {
            String report = getString(R.string.tour_read_errors) + "\n\n"
                    + android.text.TextUtils.join("\n\n", errors);
            if (routes.isEmpty()) {
                TextView empty = findViewById(android.R.id.empty);
                empty.setText(report);
            } else {
                TextView footer = (TextView) getLayoutInflater().inflate(
                        R.layout.tour_read_errors, getListView(), false);
                footer.setText(report);
                getListView().addFooterView(footer, null, false);
            }
        }
        mAdapter = new FileListViewAdapter(this, routes);
        setListAdapter(mAdapter);
    }

    @Override
    protected void onListItemClick(ListView list, View view, int position, long id) {
        CurrentObjectNavigation.getInstance().setRoute(mAdapter.getItem(position));
        startActivity(new Intent(this, LiegenschaftListActivity.class));
    }

    protected void exit(){
        FileHandler.getInstance().saveFile(this);
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        exit();
    }
}
