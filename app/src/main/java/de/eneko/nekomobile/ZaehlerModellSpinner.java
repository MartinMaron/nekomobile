package de.eneko.nekomobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.support.v7.app.AlertDialog;
import android.support.v7.widget.AppCompatSpinner;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SpinnerAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.regex.Pattern;

import de.eneko.nekomobile.beans.hlpta.ZaehlerModel;

public class ZaehlerModellSpinner extends AppCompatSpinner {
    private AlertDialog dialog;
    private String geraeteart;

    public void setGeraeteart(String geraeteart) {
        this.geraeteart = geraeteart;
    }

    public ZaehlerModellSpinner(Context context, AttributeSet attrs) {
        super(context, attrs, android.support.v7.appcompat.R.attr.spinnerStyle, android.widget.Spinner.MODE_DIALOG);
    }

    private enum Gruppe {
        FAMILIE("Hersteller und Produktfamilie", "Sontex", "Qundis", "Superaqua", "Exim", "QDS"),
        ANSCHLUSS("Anschluss und Kompatibilität", "Koax", "ista", "Allmess", "Techem", "ABB",
                "Brunata", "Deltamess", "Minol MB 3", "MUK Pollux", "Metrona", "MOE"),
        LAENGE("Baulänge", "60", "80", "110", "130", "150", "200", "260", "270", "300"),
        DURCHFLUSS("Durchfluss Qn", "0,6", "1,5", "2,5", "3,5", "6", "10", "15");

        final String titel;
        final String[] werte;

        Gruppe(String titel, String... werte) {
            this.titel = titel;
            this.werte = werte;
        }

        Pattern suchmuster(String wert) {
            String muster;
            if (this == LAENGE) {
                muster = "(?<![\\d.,])" + wert + "\\s*mm\\b";
            } else if (this == DURCHFLUSS) {
                muster = "\\bqn\\s*" + wert.replace(",", "[,.]") + "(?!\\d|[.,]\\d)";
            } else {
                muster = "\\b" + wert.replace(" ", "\\s+").replace("Deltamess", "Delta\\s*mess") + "\\b";
            }
            return Pattern.compile(muster, Pattern.CASE_INSENSITIVE);
        }
    }

    @Override
    public boolean performClick() {
        SpinnerAdapter models = getAdapter();
        if (models == null || dialog != null) return true;
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        Context context = builder.getContext();
        ListView list = new ListView(context);
        list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        LayoutInflater inflater = LayoutInflater.from(context);
        LinearLayout filters = (LinearLayout) inflater.inflate(R.layout.zaehlermodell_filter, list, false);
        list.addHeaderView(filters, null, false);
        ArrayAdapter<Integer> positions = new ArrayAdapter<Integer>(context, R.layout.list_item_zaehlermodell) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                return models.getDropDownView(getItem(position), recycled, parent);
            }
        };
        list.setAdapter(positions);
        List<CheckBox> badges = new ArrayList<>();
        BitSet[] active = new BitSet[Gruppe.values().length];
        Runnable refresh = () -> {
            BitSet visible = new BitSet();
            visible.set(0, models.getCount());
            for (BitSet filter : active) {
                if (filter != null) visible.and(filter);
            }
            positions.setNotifyOnChange(false);
            positions.clear();
            for (int i = visible.nextSetBit(0); i >= 0; i = visible.nextSetBit(i + 1)) positions.add(i);
            list.clearChoices();
            positions.notifyDataSetChanged();
            int selected = positions.getPosition(getSelectedItemPosition());
            if (selected >= 0) list.setItemChecked(selected + list.getHeaderViewsCount(), true);
        };
        SharedPreferences preferences = context.getSharedPreferences("zaehlermodell_filter", Context.MODE_PRIVATE);
        for (Gruppe gruppe : Gruppe.values()) {
            String key = geraeteart + "/" + gruppe.name();
            String saved = preferences.getString(key, null);
            View row = inflater.inflate(R.layout.zaehlermodell_filtergruppe, filters, false);
            ((TextView) row.findViewById(R.id.filterTitel)).setText(gruppe.titel);
            ViewGroup strip = row.findViewById(R.id.filterBadges);
            for (String wert : gruppe.werte) {
                Pattern pattern = gruppe.suchmuster(wert);
                BitSet matches = new BitSet();
                for (int i = 0; i < models.getCount(); i++) {
                    String name = ((ZaehlerModel) models.getItem(i)).getBezeichnung();
                    if (pattern.matcher(name).find()) matches.set(i);
                }
                if (matches.isEmpty()) continue;
                CheckBox badge = (CheckBox) inflater.inflate(R.layout.zaehlermodell_badge, strip, false);
                badge.setText(gruppe == Gruppe.LAENGE ? wert + " mm" : wert);
                if (wert.equals(saved)) {
                    badge.setChecked(true);
                    active[gruppe.ordinal()] = matches;
                }
                badge.setTag(gruppe);
                badges.add(badge);
                strip.addView(badge);
                badge.setOnClickListener(v -> {
                    for (CheckBox other : badges) {
                        if (other != badge && other.getTag() == gruppe) other.setChecked(false);
                    }
                    active[gruppe.ordinal()] = badge.isChecked() ? matches : null;
                    if (badge.isChecked()) {
                        preferences.edit().putString(key, wert).apply();
                    } else {
                        preferences.edit().remove(key).apply();
                    }
                    refresh.run();
                });
            }
            if (strip.getChildCount() > 0) filters.addView(row);
        }
        TextView empty = filters.findViewById(R.id.filterKeineTreffer);
        positions.registerDataSetObserver(new android.database.DataSetObserver() {
            @Override public void onChanged() {
                empty.setVisibility(positions.isEmpty() ? VISIBLE : GONE);
            }
        });
        refresh.run();
        list.setOnItemClickListener((parent, view, index, id) -> {
            Integer position = (Integer) parent.getItemAtPosition(index);
            if (position != null) {
                setSelection(position);
                dialog.dismiss();
            }
        });
        dialog = builder.setTitle(R.string.model_picker_title).setView(list)
                .setNegativeButton(android.R.string.cancel, null).create();
        dialog.setOnDismissListener(ignored -> dialog = null);
        dialog.show();
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (dialog != null) dialog.dismiss();
        super.onDetachedFromWindow();
    }
}
