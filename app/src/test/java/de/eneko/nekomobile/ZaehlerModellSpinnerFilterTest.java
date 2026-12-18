package de.eneko.nekomobile;

import org.junit.Test;

import java.util.regex.Pattern;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ZaehlerModellSpinnerFilterTest {
    @Test public void findetModell1565MitHerstellerUndBaulaenge() {
        String modell = "Qundis KWZ Ap.110mm Qn 1,5";
        assertTrue(ZaehlerModellSpinner.Gruppe.FAMILIE.suchmuster("Qundis").matcher(modell).find());
        Pattern laenge = ZaehlerModellSpinner.Gruppe.LAENGE.suchmuster("110");
        assertTrue(laenge.matcher(modell).find());
        assertTrue(laenge.matcher("Baulänge 110 mm").find());
        assertFalse(laenge.matcher("1110 mm").find());
        assertFalse(laenge.matcher("0.110 mm").find());
        assertFalse(laenge.matcher("0,110 mm").find());
    }
}
