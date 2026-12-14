package de.eneko.nekomobile.activities.models.viewHolder;

import android.view.View;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.eneko.nekomobile.GlobalConst;
import de.eneko.nekomobile.R;
import de.eneko.nekomobile.activities.models.Basemodel;
import de.eneko.nekomobile.activities.models.RouteModel;

public class RouteViewHolder extends BaseViewHolder{
    private static final Pattern FILE_TIMESTAMP = Pattern.compile("^[0-9]{4}\\.[0-9]{2}\\.[0-9]{2}_([0-9]{12})");
    private static final DateTimeFormatter COMPACT_TIMESTAMP = DateTimeFormatter
            .ofPattern("uuuuMMddHHmm", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale.GERMANY);
    private TextView txtvRouteName = null;
    private TextView txtvDatum = null;
    private TextView txtvErstellDatum = null;

    public RouteViewHolder(View pView, Basemodel pModel) {
        super(pView, pModel);
    }

    @Override
    public RouteModel getBasemodel() {
        return (RouteModel) super.getBasemodel();
    }

    @Override
    public void updateView() {
        getBasemodel().load();
        setTxtvRouteName(mView.findViewById(R.id.txtvRouteName));
        setTxtvDatum(mView.findViewById(R.id.txtvDatum));
        setTxtvErstellDatum(mView.findViewById(R.id.txtvErstelldatum));
        getTxtvRouteName().setText(getBasemodel().getBezeichnung());
        String date = new SimpleDateFormat(GlobalConst.dateFormat).format(getBasemodel().getDatum());
        getTxtvDatum().setText(date);
        String created = createdFromFileName(getBasemodel().getBean().getAndroidFileName());
        if (created == null) created = mView.getResources().getString(R.string.tour_unknown_date);
        getTxtvErstellDatum().setText(mView.getResources().getString(R.string.tour_created, created));
    }

    static String createdFromFileName(String fileName) {
        if (fileName == null) return null;
        Matcher match = FILE_TIMESTAMP.matcher(fileName);
        if (!match.find()) return null;
        try {
            return LocalDateTime.parse(match.group(1), COMPACT_TIMESTAMP).format(DISPLAY_TIME);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    // region controls

    public TextView getTxtvRouteName() {
        return txtvRouteName;
    }

    public void setTxtvRouteName(TextView txtvRouteName) {
        this.txtvRouteName = txtvRouteName;
    }

    public TextView getTxtvDatum() {
        return txtvDatum;
    }

    public void setTxtvDatum(TextView txtvDatum) {
        this.txtvDatum = txtvDatum;
    }

    public TextView getTxtvErstellDatum() {
        return txtvErstellDatum;
    }

    public void setTxtvErstellDatum(TextView txtvErstellDatum) {
        this.txtvErstellDatum = txtvErstellDatum;
    }
// endregion controls

}
