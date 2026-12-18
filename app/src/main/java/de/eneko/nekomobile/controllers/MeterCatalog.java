package de.eneko.nekomobile.controllers;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import de.eneko.nekomobile.beans.hlpta.ZaehlerModel;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

final class MeterCatalog {
    private static final String URL = "https://nekoweb.e-neko.eu/api/dict/gaeretemodelle/nekomobile";
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder().followRedirects(false).build();
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    final long updated;
    final ArrayList<ZaehlerModel> active = new ArrayList<>();
    final Map<Integer, ZaehlerModel> byId = new LinkedHashMap<>();
    private final Map<Integer, String> rows = new LinkedHashMap<>();

    private MeterCatalog(long updated) {
        this.updated = updated;
    }

    private void add(String row, boolean available) throws IOException {
        String[] f = row.split("@", -1);
        if (f.length < 13 || f[1].trim().isEmpty() || f[3].trim().isEmpty()
                || row.contains("\n") || row.contains("\r")) throw invalid();
        ZaehlerModel model;
        try {
            model = new ZaehlerModel(f[0], f[1], f[2], f[3], f[4], f[5], f[6],
                    f[7], f[8], f[9], f[10], f[11], f[12]);
        } catch (NumberFormatException e) {
            throw invalid();
        }
        if (rows.put(model.getId(), row) != null) throw invalid();
        byId.put(model.getId(), model);
        if (available) active.add(model);
    }

    private static IOException invalid() {
        return new IOException("Die Modellliste ist unvollständig oder ungültig.");
    }

    static MeterCatalog bundled(String[] rows) {
        MeterCatalog catalog = new MeterCatalog(0);
        try {
            for (String row : rows) catalog.add(row, true);
        } catch (IOException e) {
            throw new IllegalStateException("Fehler in der mitgelieferten Modellliste", e);
        }
        return catalog;
    }

    static Request downloadRequest(String nekoApiToken) throws IOException {
        if (nekoApiToken == null || !nekoApiToken.matches("[!-~]+")) {
            throw new IOException("Bitte ein gültiges NEKO-API-Token in den Einstellungen hinterlegen.");
        }
        return new Request.Builder().url(URL)
                .header("Authorization", "Bearer " + nekoApiToken)
                .header("Accept", "application/xml").build();
    }

    static MeterCatalog download(String nekoApiToken) throws IOException {
        try (Response response = CLIENT.newCall(downloadRequest(nekoApiToken)).execute()) {
            if (response.code() == 401 || response.code() == 403) {
                throw new IOException("Zugriff verweigert (HTTP " + response.code() + "). Bitte NEKO-API-Token prüfen.");
            }
            if (!response.isSuccessful()) throw new IOException("Server meldet HTTP " + response.code());
            if (response.body() == null || response.body().source().request(MAX_BYTES + 1L)) throw invalid();
            return parse(response.body().string());
        }
    }

    static MeterCatalog parse(String xml) throws IOException {
        if (xml.contains("<!DOCTYPE")) throw invalid();
        try {
            Element root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new InputSource(new StringReader(xml))).getDocumentElement();
            if (!"array".equals(root.getTagName()) || !"zaehler_modele".equals(root.getAttribute("name"))) throw invalid();
            MeterCatalog catalog = new MeterCatalog(System.currentTimeMillis());
            for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node.getNodeType() == Node.COMMENT_NODE) continue;
                if (node.getNodeType() == Node.TEXT_NODE && node.getNodeValue().trim().isEmpty()) continue;
                if (!"item".equals(node.getNodeName()) || node.getChildNodes().getLength() != 1
                        || node.getFirstChild().getNodeType() != Node.TEXT_NODE) throw invalid();
                catalog.add(node.getTextContent(), true);
            }
            catalog.checkActive();
            return catalog;
        } catch (ParserConfigurationException | SAXException e) {
            throw invalid();
        }
    }

    private void checkActive() throws IOException {
        if (active.size() < 2 || !active.stream().anyMatch(m -> m.getId() == -1
                && "ALL".equals(m.getArt()) && m.getAustauschmodel())) throw invalid();
    }

    void retainHistoricalModels(MeterCatalog previous) throws IOException {
        for (Map.Entry<Integer, String> entry : previous.rows.entrySet()) {
            if (!byId.containsKey(entry.getKey())) add(entry.getValue(), false);
        }
    }

    void save(Path path) throws IOException {
        Path temp = Files.createTempFile(path.getParent(), "modelle-", ".tmp");
        try {
            try (BufferedWriter out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                out.write(updated + " " + active.size());
                out.newLine();
                for (String row : rows.values()) {
                    out.write(row);
                    out.newLine();
                }
            }
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static MeterCatalog read(Path path) throws IOException {
        try (BufferedReader in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String header = in.readLine();
            String[] parts = header == null ? new String[0] : header.split(" ");
            if (parts.length != 2) throw invalid();
            MeterCatalog catalog = new MeterCatalog(Long.parseLong(parts[0]));
            int count = Integer.parseInt(parts[1]);
            String row;
            while ((row = in.readLine()) != null) catalog.add(row, catalog.active.size() < count);
            if (catalog.updated <= 0 || catalog.active.size() != count) throw invalid();
            catalog.checkActive();
            return catalog;
        } catch (NumberFormatException e) {
            throw invalid();
        }
    }
}
