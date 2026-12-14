package de.eneko.nekomobile.controllers;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;
import android.support.v4.content.FileProvider;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;

public class PhotoHandler {
    private static final String TAG = PhotoHandler.class.getName();
    public static final int REQUEST_CAPTURE_IMAGE = 100;
    private static ArrayList<File> photofiles = null;


    public void openMeterCamera(String relativePath, String altDatei, String neuDatei,
                                String alt, String neu, Activity parent) {
        if (!de.eneko.nekomobile.BuildConfig.DEBUG) {
            openCameraIntent(relativePath, neuDatei == null ? altDatei : neuDatei, parent);
            return;
        }
        Intent intent = new Intent().setClassName(parent, "de.eneko.nekomobile.MeterCameraActivity");
        intent.putExtra("altLabel", alt);
        intent.putExtra("neuLabel", neu);
        intent.putExtra("altPrefix", relativePath + altDatei);
        if (neuDatei != null) intent.putExtra("neuPrefix", relativePath + neuDatei);
        intent.putExtra("directory", de.eneko.nekomobile.GlobalConst.PATH_NEKOMOBILE_PICTURES);
        parent.startActivityForResult(intent, REQUEST_CAPTURE_IMAGE);
    }

    public void registerMeterPhoto(File photo) {
        photofiles.add(photo);
    }

    public void openCameraIntent(String relativeNekoPath, String filename, Activity parent) {
        Intent pictureIntent = new Intent(
                MediaStore.ACTION_IMAGE_CAPTURE);
        if(pictureIntent.resolveActivity(parent.getPackageManager()) != null){
            //Create a file to store the image
            File photoFile = null;
            try {
                photoFile = FileFactory.getInstance().createJpgFile(relativeNekoPath,filename);
            } catch (IOException ex) {
                // Error occurred while creating the File
                System.err.print(ex.getMessage());
                return;
            }
            if (photoFile != null && photoFile.exists()) {
                try {
                    photofiles.add(photoFile);
                    Uri photoURI = FileProvider.getUriForFile(parent,"de.eneko.nekomobile.provider", photoFile);
                    pictureIntent.putExtra(MediaStore.EXTRA_OUTPUT,
                            photoURI);
                    pictureIntent.putExtra("filename",photoFile.getAbsolutePath());
                    parent.startActivityForResult(pictureIntent,
                            REQUEST_CAPTURE_IMAGE);
                }catch (Exception e)
                {
                    Log.e(TAG, "foto geht nicht", e);
                }
            }
        }
    }

    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        try {
            if (resultCode != Activity.RESULT_OK) {
                return;
            }
        } catch (Exception e){
            System.out.println (e.toString());
        }

    }

    public void compressFiles(){
    for (int i = 0;i< photofiles.size();i++){
            if (photofiles.get(i).length() > 0) saveBitmapToFile(photofiles.get(i));
        }
        photofiles.clear();
    }

    public File saveBitmapToFile(File file) {
        File resized = null;
        Bitmap bitmap = null;
        try {
            long modified = file.lastModified();
            long length = file.length();
            String orientation = new ExifInterface(file.getPath()).getAttribute(ExifInterface.TAG_ORIENTATION);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), bounds);
            int sample = 1;
            while (bounds.outWidth / sample / 2 >= 100 && bounds.outHeight / sample / 2 >= 100) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            bitmap = BitmapFactory.decodeFile(file.getPath(), options);
            if (bitmap == null) return null;
            resized = File.createTempFile("nekomobile-", ".part", file.getParentFile());
            try (FileOutputStream stream = new FileOutputStream(resized)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 100, stream)) return null;
            }
            if (orientation != null) {
                ExifInterface output = new ExifInterface(resized.getPath());
                output.setAttribute(ExifInterface.TAG_ORIENTATION, orientation);
                output.saveAttributes();
            }
            if (!file.isFile() || file.lastModified() != modified || file.length() != length) return null;
            Files.move(resized.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            return file;
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Foto konnte nicht verkleinert werden", e);
            return null;
        } finally {
            if (bitmap != null) bitmap.recycle();
            if (resized != null) resized.delete();
        }
    }

    private static PhotoHandler instance = null;
    private PhotoHandler()
    {

    }

    public static synchronized PhotoHandler getInstance()
    {
        //Wenn die Instanz null ist wurde Sie noch nicht generiert.
        if (instance == null)
        {
            //Generierung der Instanz bei ersten Aufruf des FileHandlers
            instance = new PhotoHandler();
            photofiles = new ArrayList<File>();
        }

        //Rueckgabe der einzigen Instanz.
        return instance;
    }


}
