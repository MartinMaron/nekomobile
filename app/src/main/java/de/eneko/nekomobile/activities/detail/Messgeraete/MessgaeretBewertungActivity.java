package de.eneko.nekomobile.activities.detail.Messgeraete;

import android.content.Intent;
import android.os.Bundle;
import android.support.v7.app.AppCompatActivity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.support.v7.app.AlertDialog;

import com.bumptech.glide.Glide;

import de.eneko.nekomobile.beans.hlpta.Webes_Grundparameter;

import de.eneko.nekomobile.R;
import de.eneko.nekomobile.activities.PictureViewActivity;
import de.eneko.nekomobile.activities.models.viewHolder.Messgearete.BewertungViewHolder;
import de.eneko.nekomobile.beans.Messgeraet;
import de.eneko.nekomobile.controllers.CurrentObjectNavigation;
import de.eneko.nekomobile.controllers.Dict;

public class MessgaeretBewertungActivity extends AppCompatActivity implements MenuItem.OnMenuItemClickListener {

    protected BewertungViewHolder viewHolder = null;
    protected MenuItem showBookPictureMenuItem = null;
    protected MenuItem showBookPicture2MenuItem = null;

    public BewertungViewHolder getViewHolder() {
        return viewHolder;
    }

    public void setViewHolder(BewertungViewHolder viewHolder) {
        this.viewHolder = viewHolder;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.detail_bewertung);
        createViewHolder();
        findViewById(R.id.chooseGrundparameter).setOnClickListener(v -> zeigeGrundparameter());
    }

    protected void createViewHolder(){
        Messgeraet obj = CurrentObjectNavigation.getInstance().getMessgeraet();
        viewHolder = new BewertungViewHolder( null,obj.getBaseModel(), this){

            @Override
            protected void loadData(){
                super.loadData();
                createLayout();
            }

            @Override
            protected void createLayout() {

                if (getBasemodel().getTodo().getArt().equals(Dict.TODO_MONTAGE_HKV)
                        || getBasemodel().getBean().getTodo().getArt().equals(Dict.TODO_FUNK_CHECK))
                {
                    if (getBasemodel().getArt().equals("HKV"))
                    {
                        getLbGrundparameter().setVisibility(View.VISIBLE);
                        getEtGrundparameter().setVisibility(View.VISIBLE);
                    }
                }
            }
        };
        viewHolder.updateView();
    }

    protected void exit() {
        Intent intent = new Intent(this, MessgaeretAustauschActivity.class);
        startActivity(intent);
    }

    @Override
    public void onBackPressed() {
        exit();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        viewHolder.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.bewertung_detail_menu, menu);
        showBookPictureMenuItem = menu.findItem(R.id.showPicture);
        showBookPictureMenuItem.setOnMenuItemClickListener(this);
        showBookPicture2MenuItem = menu.findItem(R.id.showPictureBook);
        showBookPicture2MenuItem.setOnMenuItemClickListener(this);
        return true;
    }

    private static int zeichnung(String code, boolean front) {
        switch (code) {
            case "11": return front ? R.drawable.webesfront11 : R.drawable.abmessung11;
            case "12": return front ? R.drawable.webesfront12 : R.drawable.abmessung12;
            case "13": return front ? R.drawable.webesfront13 : R.drawable.abmessung13;
            case "14": return front ? R.drawable.webesfront14 : R.drawable.abmessung14;
            case "21": return front ? R.drawable.webesfront21 : R.drawable.abmessung21;
            case "22": return front ? R.drawable.webesfront22 : R.drawable.abmessung22;
            case "23": return front ? R.drawable.webesfront23 : R.drawable.abmessung23;
            case "24": return front ? R.drawable.webesfront24 : R.drawable.abmessung24;
            case "31": return front ? R.drawable.webesfront31 : R.drawable.abmessung31;
            case "32": return front ? R.drawable.webesfront32 : R.drawable.abmessung32;
            case "33": return front ? R.drawable.webesfront33 : R.drawable.abmessung33;
            case "41": return front ? R.drawable.webesfront41 : R.drawable.abmessung41;
            case "42": return front ? R.drawable.webesfront42 : R.drawable.abmessung42;
            case "43": return front ? R.drawable.webesfront43 : R.drawable.abmessung43;
            case "51": return front ? R.drawable.webesfront51 : R.drawable.abmessung51;
            case "52": return front ? R.drawable.webesfront52 : R.drawable.abmessung52;
            case "61": return front ? R.drawable.webesfront61 : R.drawable.abmessung61;
            case "71": return front ? R.drawable.webesfront71 : R.drawable.abmessung71;
            case "72": return front ? R.drawable.webesfront72 : R.drawable.abmessung72;
            case "73": return front ? R.drawable.webesfront73 : R.drawable.abmessung73;
            case "74": return front ? R.drawable.webesfront74 : R.drawable.abmessung74;
            case "75": return front ? R.drawable.webesfront75 : R.drawable.abmessung75;
            case "76": return front ? R.drawable.webesfront76 : R.drawable.abmessung76;
            case "81": return front ? R.drawable.webesfront81 : R.drawable.abmessung81;
            case "82": return front ? R.drawable.webesfront82 : R.drawable.abmessung82;
            case "83": return front ? R.drawable.webesfront83 : R.drawable.abmessung83;
            case "91": return front ? R.drawable.webesfront91 : R.drawable.abmessung91;
            default: return 0;
        }
    }

    private void zeigeZeichnung(int resource) {
        startActivity(new Intent(this, PictureViewActivity.class).putExtra("PICTURE_ID", resource));
    }

    private void bindeZeichnung(ImageView bild, int resource) {
        Glide.with(this).load(resource).into(bild);
        bild.setOnClickListener(v -> zeigeZeichnung(resource));
    }

    private void zeigeGrundparameter() {
        ListView liste = new ListView(this);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.webes_parameter_title)
                .setView(liste)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        liste.setAdapter(new ArrayAdapter<Webes_Grundparameter>(this, R.layout.list_item_webes_parameter,
                Dict.getInstance().getWebesGrundparameters()) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                View row = recycled == null
                        ? getLayoutInflater().inflate(R.layout.list_item_webes_parameter, parent, false) : recycled;
                Webes_Grundparameter parameter = getItem(position);
                TextView name = row.findViewById(R.id.webesName);
                name.setText(parameter.toString());
                name.setOnClickListener(v -> {
                    viewHolder.getEtGrundparameter().setText(parameter.getId(), false);
                    dialog.dismiss();
                });
                bindeZeichnung(row.findViewById(R.id.webesFront), zeichnung(parameter.getId(), true));
                bindeZeichnung(row.findViewById(R.id.webesDimensions), zeichnung(parameter.getId(), false));
                return row;
            }
        });
        dialog.show();
    }

    @Override
    public boolean onMenuItemClick(MenuItem menuItem) {
        String code = viewHolder.getEtGrundparameter().getText().toString();
        int resource = zeichnung(code, menuItem.getItemId() == R.id.showPicture);
        if (resource == 0) return false;
        zeigeZeichnung(resource);
        return true;
    }

    public boolean onOptionsItemSelected(MenuItem item) {
        switch (item.getItemId()) {
            case R.id.menu_item_save:
                viewHolder.save();
                exit();
                return true;
            case R.id.showPicture:
//                int pictureId = -1;
//
//                if (viewHolder.getEtGrundparameter().getText().toString().equals(""))
//                {
//                    Toast.makeText(viewHolder.getActivity(),"kein Grundparameter ausgesucht",Toast.LENGTH_SHORT);
//                    return false;
//                }
//                switch (viewHolder.getEtGrundparameter().getText().toString().substring(0,2)) {
//                    case "11":
//                        Toast.makeText(viewHolder.getActivity(),"Grundparameter 11",Toast.LENGTH_SHORT);
//                        pictureId = R.drawable.bew_11_gp;
//                        break;
//
//                    default:
//                        Toast.makeText(viewHolder.getActivity(),"Grundparameter  unbekannt",Toast.LENGTH_SHORT);
//                        return false;
//                }
//                Intent intent;
//                intent = new Intent(viewHolder.getActivity(), PictureViewActivity.class);
//                intent.putExtra("PICTURE_ID",pictureId);
//                viewHolder.getActivity().startActivity(intent);

                return true;
        }
        return false;
    }
}
