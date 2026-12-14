package de.eneko.nekomobile.activities.list;


import android.content.Intent;
import android.os.Bundle;
import android.support.v7.app.AppCompatActivity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ListView;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.stream.Collectors;

import de.eneko.nekomobile.GlobalConst;
import de.eneko.nekomobile.R;
import de.eneko.nekomobile.controllers.ApartmentPhotos;
import de.eneko.nekomobile.activities.adapter.NutzerTodosListViewAdapter;
import de.eneko.nekomobile.activities.models.NutzerModel;
import de.eneko.nekomobile.beans.ToDo;
import de.eneko.nekomobile.controllers.CurrentObjectNavigation;
import de.eneko.nekomobile.controllers.FileHandler;

public class NutzerTodosListActivity extends AppCompatActivity implements AdapterView.OnItemClickListener {

    private NutzerTodosListViewAdapter mAdapter = null;
    private ArrayList<ToDo> datasource = new ArrayList<ToDo>();
    private ListView mListView = null;
    private static final String SELECTED_PHOTO = "selectedPhoto";
    private ApartmentPhotoGallery gallery;

    @Override
    public void onItemClick(AdapterView<?> adapterView, View view, int i, long l) {
        Object item = adapterView.getItemAtPosition(i);
        if (!(item instanceof ToDo)) return;
        ToDo todo = (ToDo) item;
        CurrentObjectNavigation.getInstance().setNutzerTodo(todo);
        Intent intent = null;
        switch (todo.getArt()){
            case "WAR_RWM": case "MON_RWM":
                intent = new Intent(view.getContext(), RauchmelderWartungListActivity.class);
                view.getContext().startActivity(intent);
                break;
            case "ABL_ALL": case "ABL_ZWI":
                intent = new Intent(view.getContext(), MessgeraetAblesungListActivity.class);
                view.getContext().startActivity(intent);
                break;
            case "MON_WMZ": case "MON_WWZ": case "MON_KWZ":case "MON_HKV":
                intent = new Intent(view.getContext(), MessgeraetMontageListActivity.class);
                view.getContext().startActivity(intent);
                break;
            case "FUN_CHK":
                intent = new Intent(view.getContext(), MessgeraetFunkCheckListActivity.class);
                view.getContext().startActivity(intent);
                break;
            case "INF_GER":
                intent = new Intent(view.getContext(), MessgeraetInfoListActivity.class);
                view.getContext().startActivity(intent);
                break;
            default:
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_list_view);


        datasource.addAll(CurrentObjectNavigation.getInstance().getNutzer().getToDos().stream()
                .sorted(Comparator.comparing(ToDo::getArt))
                .collect(Collectors.toList()));
        mAdapter = new NutzerTodosListViewAdapter(this,datasource);
        mListView = findViewById(R.id.listView);
        NutzerModel resident = CurrentObjectNavigation.getInstance().getNutzer().getBaseModel();
        resident.load();
        gallery = new ApartmentPhotoGallery(this, mListView, new ApartmentPhotos(
                new File(GlobalConst.PATH_NEKOMOBILE_PICTURES),
                resident.getBean().getLiegenschaft().getAdresseOneLine(), resident.getWohnungsnummerMitLage()),
                savedInstanceState == null ? null : savedInstanceState.getString(SELECTED_PHOTO));
        mListView.setAdapter(mAdapter);
        mListView.setOnItemClickListener(this);

        android.support.v7.app.ActionBar mActionBar = getSupportActionBar();
        mActionBar.setSubtitle("Subtitle");

    }

    @Override
    protected void onResume() {
        super.onResume();
        CurrentObjectNavigation.getInstance().getNutzer().getBaseModel().load();
        NutzerModel nutzerModel = CurrentObjectNavigation.getInstance().getNutzer().getBaseModel();
        this.setTitle(nutzerModel.getDisplay());
        if (nutzerModel.hasZwischenAblesung())
        {
           this.getSupportActionBar().setSubtitle(nutzerModel.getDisplayZwischenablesung());
        }else {
            if (!nutzerModel.getNutzerNameNeuerInNeko().equals("")) {
                this.getSupportActionBar().setSubtitle(nutzerModel.getNutzerNameNeuerInNeko());
            }
        }
        mAdapter.notifyDataSetChanged();
        gallery.refresh();
    }
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(SELECTED_PHOTO, gallery.getSelectedName());
    }

    @Override
    protected void onDestroy() {
        gallery.close();
        super.onDestroy();
    }

    protected void exit(){
        FileHandler.getInstance().saveFile(this);
        Intent intent = new Intent(this, NutzerListActivity.class);
        startActivity(intent);
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        exit();
    }
}
