package de.eneko.nekomobile.controllers;

import android.content.Context;
import android.util.Log;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DateFormat;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import de.eneko.nekomobile.MainActivity;
import de.eneko.nekomobile.R;
import de.eneko.nekomobile.beans.hlpta.FunkCheck_Austauschgrund;
import de.eneko.nekomobile.beans.hlpta.FunkModel;
import de.eneko.nekomobile.beans.hlpta.Webes_Grundparameter;
import de.eneko.nekomobile.beans.hlpta.ZaehlerModel;

public class Dict {
    // Konstanten
    public static final String TODO_WARTUNG_RWM = "WAR_RWM";
    public static final String TODO_MONTAGE_HKV = "MON_HKV";
    public static final String TODO_MONTAGE_WMZ = "MON_WMZ";
    public static final String TODO_MONTAGE_WWZ = "MON_WWZ";
    public static final String TODO_MONTAGE_KWZ = "MON_KWZ";
    public static final String TODO_MONTAGE_RWM = "MON_RWM";
    public static final String TODO_ABLESUNG = "ABL_ALL";
    public static final String TODO_ZWISCHENABLESUNG = "ABL_ZWI";
    public static final String TODO_FUNK_CHECK = "FUN_CHK";
    public static final String TODO_INFO_RWM = "INF_RWM";
    public static final String TODO_INFO_GER = "INF_GER";


    private static Dict instance = null;
    private Dict(){}

    public static synchronized Dict getInstance()
    {
        if (instance == null) {instance = new Dict();}
        return instance;
    }

    public void initializeHelpers(MainActivity mainActivity) {
        loadCatalog(mainActivity);

        String[] _funkmodele = mainActivity.getResources().getStringArray(R.array.funk_modele);
        mFunkModels.clear();
        for (String strTemp : _funkmodele){
            String[] _line = strTemp.split(";");
            mFunkModels.add(new FunkModel(_line[0],_line[1],_line[2]));
        }

        String[] _FunkAustauschGrund = mainActivity.getResources().getStringArray(R.array.funk_austausch_grund);
        mFunkAustauschGrunds.clear();
        for (String strTemp : _FunkAustauschGrund){
            String[] _line = strTemp.split(";");
            mFunkAustauschGrunds.add(new FunkCheck_Austauschgrund(_line[0],_line[1]));
        }

        String[] _WebesGrundParameter = mainActivity.getResources().getStringArray(R.array.webes_grundparameter);
        mWebesGrundparameters.clear();
        for (String strTemp : _WebesGrundParameter){
            String[] _line = strTemp.split(";");
            mWebesGrundparameters.add(new Webes_Grundparameter(_line[0],_line[1]));
        }

    }

    private ArrayList<FunkCheck_Austauschgrund> mFunkAustauschGrunds = new ArrayList<>();
    public ArrayList<FunkCheck_Austauschgrund> getFunkAustauschGrunds() {
        return mFunkAustauschGrunds;
    }
    public FunkCheck_Austauschgrund getFunkAustauschGrund(String Id) {
        FunkCheck_Austauschgrund ret_val = null;
        if (! Id.equals("")) {
            ArrayList<FunkCheck_Austauschgrund> q2 = new ArrayList<FunkCheck_Austauschgrund>();
            List<FunkCheck_Austauschgrund> q = Dict.getInstance().getFunkAustauschGrunds().stream()
                    .filter(item -> item.getId().equals(Id))
                    .collect(Collectors.toList());
            ret_val = q.size() > 0 ? q.get(0) : null ;
        }
        return  ret_val;
    }

    private volatile MeterCatalog catalog;

    private Path catalogPath(Context context) {
        return context.getFilesDir().toPath().resolve("zaehlermodelle-v1.txt");
    }

    private synchronized void loadCatalog(Context context) {
        if (catalog != null) return;
        Path path = catalogPath(context);
        if (Files.exists(path)) {
            try {
                catalog = MeterCatalog.read(path);
                return;
            } catch (IOException e) {
                Log.w("Dict", "Lokaler Modellkatalog konnte nicht gelesen werden", e);
            }
        }
        catalog = MeterCatalog.bundled(context.getResources().getStringArray(R.array.zaehler_modele));
    }

    public void updateCatalog(Context context, String nekoApiToken) throws IOException {
        MeterCatalog next = MeterCatalog.download(nekoApiToken);
        synchronized (this) {
            loadCatalog(context);
            next.retainHistoricalModels(catalog);
            next.save(catalogPath(context));
            catalog = next;
        }
    }

    public String catalogStatus(Context context) {
        loadCatalog(context);
        MeterCatalog current = catalog;
        String source = current.updated == 0 ? "Mitgelieferte Liste" : "Zuletzt aktualisiert am "
                + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(current.updated));
        long count = current.active.stream().filter(model -> model.getId() != -1).count();
        return source + " · " + count + " Modelle";
    }

    public ArrayList<ZaehlerModel> getZaehlerModels() {
        MeterCatalog current = catalog;
        return current == null ? new ArrayList<>() : new ArrayList<>(current.active);
    }

    public ZaehlerModel getZaehlerModel(Integer modelId) {
        MeterCatalog current = catalog;
        return current == null || modelId == null || modelId == 0 ? null : current.byId.get(modelId);
    }

    private ArrayList<FunkModel> mFunkModels = new ArrayList<>();
    public ArrayList<FunkModel> getFunkModels() {
        List<ZaehlerModel> q = Dict.getInstance().getZaehlerModels().stream()
                .collect(Collectors.toList());



        return mFunkModels;
    }
    public FunkModel getFunkModel(String funkModelId) {
        FunkModel ret_val = null;
        if (!funkModelId.equals("")) {
            List<FunkModel> q = Dict.getInstance().getFunkModels().stream()
                    .filter(item -> item.getId().equals(funkModelId))
                    .collect(Collectors.toList());
            ret_val = q.size() > 0 ? q.get(0) : null ;
        }
        return  ret_val;
    }

    private ArrayList<Webes_Grundparameter> mWebesGrundparameters = new ArrayList<>();
    public ArrayList<Webes_Grundparameter> getWebesGrundparameters() {
        return mWebesGrundparameters;
    }
    public Webes_Grundparameter getWebesGrundparameter(String id) {
        Webes_Grundparameter ret_val = null;
        if (!id.equals("")) {
            List<Webes_Grundparameter> q = Dict.getInstance().getWebesGrundparameters().stream()
                    .filter(item -> item.getId().equals(id))
                    .collect(Collectors.toList());
            ret_val = q.size() > 0 ? q.get(0) : null ;
        }
        return  ret_val;
    }

}


