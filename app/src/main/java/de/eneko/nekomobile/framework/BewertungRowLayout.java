package de.eneko.nekomobile.framework;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

/** Zwei Drittel für Maße, ein Drittel für die sichtbaren Nutzerangaben. */
public class BewertungRowLayout extends LinearLayout {
    public BewertungRowLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        View masse = getChildAt(0);
        View namen = getChildAt(1);
        int padding = getPaddingTop() + getPaddingBottom();
        int drittel = Math.max((masse.getMeasuredHeight() + 1) / 2, namen.getMeasuredHeight());
        int hoehe = resolveSize(Math.max(getMinimumHeight(), padding + 3 * drittel), heightSpec);
        int inhalt = Math.max(0, hoehe - padding);
        int breite = getMeasuredWidth();
        int innenbreite = MeasureSpec.makeMeasureSpec(breite - getPaddingLeft() - getPaddingRight(), MeasureSpec.EXACTLY);
        namen.measure(innenbreite, MeasureSpec.makeMeasureSpec(inhalt / 3, MeasureSpec.EXACTLY));
        masse.measure(innenbreite, MeasureSpec.makeMeasureSpec(inhalt - inhalt / 3, MeasureSpec.EXACTLY));
        setMeasuredDimension(breite, hoehe);
    }
}
