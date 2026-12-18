package de.eneko.nekomobile.controllers;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class MeterCatalogTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();
    private static final String EMPTY = "-1@empty@True@ALL@ @ @ @ @ @ false@false@false@ @";
    private static final String OLD = "1@Modell A@True@WWZ@ @123@ @ @1@False@False@False@ @";
    private static final String NEW = "2@Wärmezähler B@True@WMZ@ @234@ @ @1@False@False@False@ @";

    @Test public void downloadSendsNekoTokenOnlyInAuthorizationHeader() throws IOException {
        okhttp3.Request request = MeterCatalog.downloadRequest("test-token");
        assertEquals("Bearer test-token", request.header("Authorization"));
        assertEquals("application/xml", request.header("Accept"));
        assertEquals("https://nekoweb.e-neko.eu/api/dict/gaeretemodelle/nekomobile", request.url().toString());
    }

    @Test public void emptyOrInvalidTokenStopsDownload() {
        for (String token : new String[]{"", " ", "two words", "a\nb"}) {
            try {
                MeterCatalog.downloadRequest(token);
                fail("Invalid token accepted");
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("NEKO-API-Token"));
            }
        }
    }

    private String xml(String row) {
        return "<array name=\"zaehler_modele\"><item>" + EMPTY + "</item><item>" + row + "</item></array>";
    }

    @Test public void updateSurvivesOfflineRestartAndKeepsHistoricalAssignment() throws Exception {
        MeterCatalog catalog = MeterCatalog.parse(xml(NEW));
        catalog.retainHistoricalModels(MeterCatalog.bundled(new String[]{EMPTY, OLD}));
        Path path = folder.getRoot().toPath().resolve("catalog");
        catalog.save(path);
        MeterCatalog offline = MeterCatalog.read(path);
        assertEquals(catalog.updated, offline.updated);
        assertEquals(2, offline.active.size());
        assertEquals("Wärmezähler B", offline.active.get(1).getBezeichnung());
        assertEquals("Modell A", offline.byId.get(1).getBezeichnung());
    }

    @Test public void rejectsTruncatedDuplicateAndMalformedUpdates() throws Exception {
        for (String invalid : new String[]{xml(NEW).replace("</array>", ""), xml(EMPTY),
                xml("2@short"), xml(NEW).replace("@WMZ@", "@ @"), "<!DOCTYPE array>" + xml(NEW)}) {
            try {
                MeterCatalog.parse(invalid);
                fail("Invalid catalog accepted");
            } catch (IOException expected) {
                assertNotNull(expected.getMessage());
            }
        }
    }
}
