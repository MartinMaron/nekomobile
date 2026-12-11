package de.eneko.nekomobile.activities.models.viewHolder;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class RouteViewHolderTest {
    @Test
    public void usesCreationDayEvenWhenTourDayDiffers() {
        assertEquals("10.12.2026, 03:19", RouteViewHolder.createdFromFileName(
                "2026.12.11_20261210031952969.neko.xml"));
    }

    @Test
    public void acceptsTimestampWithMinutePrecision() {
        assertEquals("11.12.2026, 08:25", RouteViewHolder.createdFromFileName(
                "2026.12.11_202612110825_Tour.neko.xml"));
    }

    @Test
    public void rejectsInvalidCreationDay() {
        assertNull(RouteViewHolder.createdFromFileName("2026.12.11_202602300825.neko.xml"));
    }
}
