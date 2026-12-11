package de.eneko.nekomobile.controllers;


import android.app.Activity;
import android.util.Log;
import android.widget.Toast;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.stream.Collectors;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import de.eneko.nekomobile.GlobalConst;
import de.eneko.nekomobile.beans.Route;
import de.eneko.nekomobile.framework.ftp.FTPManager;


/**
 * Diese Klasse ist ein Singleton.
 * Es existiert nur ein einziges Objekt
 * zur Laufzeit welches die Klasse FileHandler
 * selbst generiert.
 * <p/>
 * Sie dient zur Speicherung der Notizen
 * und regelt den Zugriff auf den Geraetespeicher
 * und die SD-Karte.
 * <p/>
 * Desweiteren enthaelt eine Liste der gespeicherten
 * Notizen.
 * Created by rKasper on 22.05.2015.
 */
public class FileHandler
{
    private static final String TAG = FileHandler.class.getName();
    private static FileHandler instance = null;
    private ArrayList<Route> allRoutes = new ArrayList<>();

    private FTPManager mFTPManager = null;

    private FileHandler(){}
    public static synchronized FileHandler getInstance()
    {
        //Wenn die Instanz null ist wurde Sie noch nicht generiert.
        if (instance == null)
        {
            //Generierung der Instanz bei ersten Aufruf des FileHandlers

            instance = new FileHandler();
        }

        //Rueckgabe der einzigen Instanz.
        return instance;
    }

    public ArrayList<Route> getAllRoutes()
    {
        return this.allRoutes;
    }

    public void saveFile(Activity sourceActivity)
    {
        Route route = CurrentObjectNavigation.getInstance().getRoute();
        if(route != null) {
            try {
                File nFile = FileFactory.getInstance().createXmlFile(route.getAndroidFileName());
                File file = new File(GlobalConst.PATH_NEKOMOBILE + "/" + route.getAndroidFileName());
                nFile.renameTo(file);

                InputStream fileInputStream = new FileInputStream(file);
                DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
                DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
                Document document = dBuilder.newDocument();
                document.appendChild(route.toXmlElement(document));

                // create the xml file
                //transform the DOM Object to an XML File
                TransformerFactory transformerFactory = TransformerFactory.newInstance();
                Transformer transformer = transformerFactory.newTransformer();
                DOMSource domSource = new DOMSource(document);
                StreamResult streamResult = new StreamResult(file);

                // If you use
                // StreamResult result = new StreamResult(System.out);
                // the output will be pushed to the standard output ...
                // You can use that for debugging
                transformer.transform(domSource, streamResult);

            } catch (Exception e) {
                Toast.makeText(sourceActivity, TAG + ":" + e.getMessage(), Toast.LENGTH_SHORT).show();
                e.printStackTrace();
            }
        }
    }

    public ArrayList<String> preLoadAllRoutes() {
        ArrayList<String> errors = new ArrayList<>();
        allRoutes.clear();
        File dir = new File(GlobalConst.PATH_NEKOMOBILE);
        File[] files;
        try {
            files = dir.listFiles(file -> file.isFile() && file.getName().endsWith("neko.xml")
                    && !file.getName().startsWith(".trashed"));
        } catch (SecurityException ex) {
            files = null;
        }
        if (files == null) {
            errors.add(dir.getAbsolutePath() + " – Tourenordner nicht lesbar.");
            return errors;
        }

        Arrays.sort(files);
        Calendar cutoff = Calendar.getInstance();
        cutoff.add(Calendar.DATE, GlobalConst.DAYS_TO_ARCHIVE);
        for (File file : files) {
            try {
                Route route = readRoute(file);
                if (route.getDatum().after(cutoff.getTime())) allRoutes.add(route);
            } catch (Exception ex) {
                String reason = ex.getMessage();
                if (ex instanceof org.xml.sax.SAXParseException) {
                    int line = ((org.xml.sax.SAXParseException) ex).getLineNumber();
                    reason = "Ungültiges XML" + (line > 0 ? " in Zeile " + line : "") + ".";
                }
                errors.add(file.getName() + " – " + (reason == null ? "Datei nicht lesbar." : reason));
                Log.w(TAG, "Tourdatei nicht gelesen: " + file.getName(), ex);
            }
        }
        return errors;
    }

    private Route readRoute(File file) throws Exception {
        try (java.io.BufferedInputStream input = new java.io.BufferedInputStream(new FileInputStream(file))) {
            input.mark(4);
            int first = input.read();
            if (first < 0 || (first == 0xef && input.read() == 0xbb && input.read() == 0xbf && input.read() < 0)) {
                throw new java.io.IOException("Datei ist leer.");
            }
            input.reset();
            DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
            Element element = builder.parse(input).getDocumentElement();
            if (!"route".equalsIgnoreCase(element.getTagName())) {
                throw new java.io.IOException("Das XML enthält keine Tour.");
            }
            Route route = new Route();
            route.updateRouteFromXmlElement(element, true);
            if (route.getDatum() == null) throw new java.io.IOException("Tourdatum fehlt oder ist ungültig.");
            route.setAndroidFileName(file.getName());
            return route;
        }
    }

    public void archiveAllFiles() {
        moveFilesToArchive(GlobalConst.PATH_NEKOMOBILE);
        moveFilesToArchive(GlobalConst.PATH_SONTEX);
        moveFilesToArchive(GlobalConst.PATH_QUNDIS);
    }

    // region moveFiles

    private void moveFilesToArchive(String pHomeDevicePath)
    {
        //new java.util.Date(result.lastModified())
        String archivePath = pHomeDevicePath + "/archive";
        File dir = new File(pHomeDevicePath);
        if (dir != null && dir.listFiles() != null && dir.listFiles().length > 0) {
            for (File loopfile : Arrays.stream(dir.listFiles()).collect(Collectors.toList())) {
                if (GlobalConst.isRetiredTransferFile(loopfile.getName())) continue;
                if (loopfile.isFile() && loopfile.exists()) {
                    archiveFile(archivePath, loopfile);
                }
            }
        }

    }
    private void archiveFile(String archivePath, File file) {
        File folder = new File(archivePath);
        if (!folder.exists()) {folder.mkdir();}
        SimpleDateFormat zeitformat = new SimpleDateFormat("dd.MM.yyyy_HH");
        String lastModifiedString = zeitformat.format(new Date(file.lastModified()));
        file.renameTo(new File(archivePath,lastModifiedString + "_" + file.getName()));
        file.delete();
    }

    public FTPManager getFTPManager() {
        return mFTPManager;
    }

    public void setFTPManager(FTPManager FTPManager) {
        mFTPManager = FTPManager;
    }





}
