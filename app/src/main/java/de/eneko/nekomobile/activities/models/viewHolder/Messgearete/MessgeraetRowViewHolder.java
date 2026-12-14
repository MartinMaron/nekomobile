package de.eneko.nekomobile.activities.models.viewHolder.Messgearete;


import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.support.v4.content.ContextCompat;
import android.support.v4.graphics.ColorUtils;
import android.view.View;
import android.widget.ImageView;

import de.eneko.nekomobile.R;
import de.eneko.nekomobile.activities.detail.Messgeraete.MessgaeretAustauschActivity;
import de.eneko.nekomobile.activities.detail.Messgeraete.MessgaeretNeuActivity;
import de.eneko.nekomobile.activities.list.MessgeraetListActivity;
import de.eneko.nekomobile.activities.models.MessgeraetModel;
import de.eneko.nekomobile.controllers.CurrentObjectNavigation;
import de.eneko.nekomobile.framework.FormatHelper;

public class MessgeraetRowViewHolder extends MessgeraetBaseViewHolder{

    public MessgeraetRowViewHolder(View pView, MessgeraetModel pBean) {
        this(pView, pBean,null);
    }

    public MessgeraetRowViewHolder(View pView, MessgeraetModel pBean, Activity pActivity) {
        super(pView, pBean, pActivity);
    }

    @Override
    public MessgeraetListActivity getActivity() {
        return (MessgeraetListActivity) mActivity;
    }

    @Override
    public void updateView() {
        super.updateView();
        setIvStatus(mView.findViewById(R.id.ivStatus));
        setTvNummer(mView.findViewById(R.id.tvNummer));
        setTvRaum(mView.findViewById(R.id.tvRaum));
        setTvLetzterWert(mView.findViewById(R.id.tvLetzterWert));
        setIvStatus(mView.findViewById(R.id.ivStatus));
        setIvDetail(mView.findViewById(R.id.ivDetail));
        getTvRaum().setFocusable(false);


        int fill = getBasemodel().getArtColor();
        GradientDrawable card = (GradientDrawable) mView.getBackground().mutate();
        int deviceColor = ContextCompat.getColor(mView.getContext(), fill == 0 ? R.color.home_surface : fill);
        card.setColor(deviceColor);
        int neutral = ContextCompat.getColor(mView.getContext(), R.color.meter_value_surface);
        int valueColor = fill == 0 ? neutral : ColorUtils.blendARGB(neutral, deviceColor, 0.30f);
        ((GradientDrawable) getTvAktuell().getBackground().mutate()).setColor(valueColor);
        ((GradientDrawable) getTvStichtag().getBackground().mutate()).setColor(valueColor);
        int headingColor = ContextCompat.getColor(mView.getContext(),
                "HKV".equals(getBasemodel().getBean().getArt()) ? R.color.hkv_heading : R.color.navy);
        getTvRaum().setTextColor(headingColor);
        getTvNummer().setTextColor(headingColor);
        if (getTvOrt() != null) getTvOrt().setTextColor(headingColor);
        getIvDetail().setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                CurrentObjectNavigation.getInstance().setMessgeraet(getBasemodel().getBean());

                if (getBasemodel().getBean().isNew()) {
                    Intent  intent = new Intent(view.getContext(), MessgaeretNeuActivity.class);
                    view.getContext().startActivity(intent);
                }else{
                    Intent  intent = new Intent(view.getContext(), MessgaeretAustauschActivity.class);
                    view.getContext().startActivity(intent);
                }
            }
        });

        loadData();

        if (getIvDetail() !=null) setImage(getIvDetail());
    }

    @Override
    protected void loadData(){



        String nummer = getBasemodel().getBean().getNummer();
        String neueNummer = getBasemodel().getNeueNummer();
        boolean hatNeueNummer = neueNummer != null && !neueNummer.trim().isEmpty();
        boolean zweiZeilen = hatNeueNummer && nummer != null && !nummer.trim().isEmpty();
        getTvNummer().setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                mView.getResources().getDimension(R.dimen.sp_faktor_10) * (zweiZeilen ? 0.7f : 1f));
        if (hatNeueNummer) {
            String neu = "Neu: " + neueNummer.trim();
            SpannableString nummern = new SpannableString(zweiZeilen ? nummer + "\n" + neu : neu);
            int start = nummern.length() - neu.length();
            int farbRessource = getBasemodel().getArtColor();
            int farbe = ContextCompat.getColor(mView.getContext(),
                    farbRessource == 0 ? R.color.home_surface : farbRessource);
            int nachtmodus = mView.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            int ton = nachtmodus == Configuration.UI_MODE_NIGHT_YES ? Color.WHITE : Color.BLACK;
            int alpha = ColorUtils.calculateMinimumAlpha(ton, farbe, 4.5f);
            int schriftfarbe = ColorUtils.compositeColors(
                    ColorUtils.setAlphaComponent(ton, alpha < 0 ? 255 : alpha), farbe);
            int flags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
            nummern.setSpan(new ForegroundColorSpan(schriftfarbe), start, nummern.length(), flags);
            if (zweiZeilen) {
                nummern.setSpan(new RelativeSizeSpan(1.25f), start, nummern.length(), flags);
            }
            getTvNummer().setText(nummern);
        } else {
            getTvNummer().setText(nummer);
        }
        getTvRaum().setText(getBasemodel().getRaum());
        getTvLetzterWert().setText(getBasemodel().getLetzterWertText());
        String art = getBasemodel().getBean().getArt();
        int fractionDigits = ("HKV".equals(art) || "WMZ".equals(art) || "STZ".equals(art)) ? 1 : 3;
        getTvAktuell().setText(getBasemodel().getAktuellValue() == -1.0 ? "" : FormatHelper.formatDisplayDouble(getBasemodel().getAktuellValue(), fractionDigits));
        getTvStichtag().setText(getBasemodel().getStichtagValue() == -1.0 ? "" : FormatHelper.formatDisplayDouble(getBasemodel().getStichtagValue(), fractionDigits));
        validate();
    }


    @Override
    protected void createLayout() {

    }

    private void validate()
    {
        double aktuell = getBasemodel().getAktuellValue();
        double stichtag = getBasemodel().getStichtagValue();
        boolean belowStichtag = !"HKV".equals(getBasemodel().getBean().getArt())
                && aktuell != -1.0 && stichtag != -1.0 && aktuell < stichtag;
        Double letzterWert = getBasemodel().getBean().getLetzter_wert();
        boolean belowLastReading = aktuell != -1.0 && letzterWert != null && letzterWert != -1.0 && aktuell < letzterWert;
        int normal = ContextCompat.getColor(mView.getContext(), R.color.black);
        int warning = ContextCompat.getColor(mView.getContext(), R.color.red);
        getTvAktuell().setTextColor(belowLastReading || belowStichtag ? warning : normal);
        getTvStichtag().setTextColor(belowStichtag ? warning : normal);
        Boolean hasError = false;

        // falls gerät fortlaufend und aktueller Wert gefüllt muss der aktuelle Wert grösser sein als der letzte Wert.
        if (getBasemodel().getBean().getFortlaufend() && belowLastReading) {
            if (getIvStatus() !=null) getIvStatus().setImageResource(R.drawable.icon_alert);
            if (getTvLetzterWert() !=null) getTvLetzterWert().setTextColor(ContextCompat.getColor(getActivity(), R.color.red));
            hasError = true;
        }

        if (!getBasemodel().getAustauschGrund().equals("X") &&
                (getBasemodel().getNeueNummer().equals("") || getBasemodel().getZielmodel() == -1.0)){
            if (getIvStatus() !=null) getIvStatus().setImageResource(R.drawable.icon_alert);
            if (getTvLetzterWert() !=null) {
                getTvLetzterWert().setTextColor(ContextCompat.getColor(getActivity(), R.color.red));
                getTvLetzterWert().setText("Kein Model oder Nummer eingetragen");
            }
            hasError = true;
        }


        if (!hasError){
            if (getTvLetzterWert() !=null) getTvLetzterWert().setText(getBasemodel().getLetzterWertText());
            if (getTvLetzterWert() !=null) getTvLetzterWert().setTextColor(ContextCompat.getColor(getActivity(), R.color.navy));
            if (getIvStatus() !=null)  getIvStatus().setImageDrawable(null);
        }






    }

    private void setImage(ImageView iv){
        if (this.getBasemodel().getBean().isDone()){
            iv.setImageResource(R.drawable.icon_montage_ok);
        }else {
            if (getBasemodel().getBean().isNew()) {
                iv.setImageResource(R.drawable.icon_montage_new);
            }else {
                if (getBasemodel().getBean().isWithError()) {
                    iv.setImageResource(R.drawable.icon_montage_error);
                }else{
                    // getBean().isUnDone()
                    if (this.getBasemodel().getTodo().getArt().equals("FUN_CHK") && this.getBasemodel().getBean().isForFunkCheck()
                            && getBasemodel().getBean().getFunkSontex()) {
                            if(getBasemodel().getBean().getFunkfehler_offen() == true){
                                iv.setImageResource(R.drawable.icon_ablesung_sontex_open);
                            } else {
                                iv.setImageResource(R.drawable.icon_ablesung_sontex_funk);
                            }
                    } else {
                        iv.setImageResource(R.drawable.icon_montage);
                    }
                }
            }
        }
    }




}
