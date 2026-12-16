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
    private static final long TARGET_PHOTO_BYTES = 400 * 1024;
    private static final long MAX_DECODE_PIXELS = 8_000_000;
    private static final int MIN_JPEG_QUALITY = 75;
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
            if (!file.isFile() || length == 0) return null;
            // Do not repeatedly recompress photos that already fit the budget.
            if (length <= TARGET_PHOTO_BYTES) return file;
            String orientation = new ExifInterface(file.getPath()).getAttribute(ExifInterface.TAG_ORIENTATION);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            // Bound bitmap memory for very large camera images, not the output resolution.
            while ((long) (bounds.outWidth / sample) * (bounds.outHeight / sample) > MAX_DECODE_PIXELS) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            bitmap = BitmapFactory.decodeFile(file.getPath(), options);
            if (bitmap == null) return null;
            resized = File.createTempFile("nekomobile-", ".part", file.getParentFile());
            while (true) {
                writeJpeg(bitmap, resized, 100, orientation);
                if (resized.length() <= TARGET_PHOTO_BYTES) break;
                writeJpeg(bitmap, resized, MIN_JPEG_QUALITY, orientation);
                if (resized.length() <= TARGET_PHOTO_BYTES) {
                    // Find the highest JPEG quality that fits, including EXIF metadata.
                    int best = MIN_JPEG_QUALITY;
                    int low = MIN_JPEG_QUALITY + 1;
                    int high = 99;
                    while (low <= high) {
                        int quality = (low + high) / 2;
                        writeJpeg(bitmap, resized, quality, orientation);
                        if (resized.length() <= TARGET_PHOTO_BYTES) {
                            best = quality;
                            low = quality + 1;
                        } else {
                            high = quality - 1;
                        }
                    }
                    writeJpeg(bitmap, resized, best, orientation);
                    break;
                }
                // Reduce dimensions only when good JPEG quality cannot fit.
                int width = Math.max(1, (int) (bitmap.getWidth() * 0.85));
                int height = Math.max(1, (int) (bitmap.getHeight() * 0.85));
                if (width == bitmap.getWidth() && height == bitmap.getHeight()) return null;
                Bitmap smaller = Bitmap.createScaledBitmap(bitmap, width, height, true);
                bitmap.recycle();
                bitmap = smaller;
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

    private void writeJpeg(Bitmap bitmap, File target, int quality, String orientation) throws IOException {
        try (FileOutputStream stream = new FileOutputStream(target)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)) {
                throw new IOException("JPEG konnte nicht gespeichert werden");
            }
        }
        if (orientation != null) {
            ExifInterface output = new ExifInterface(target.getPath());
            output.setAttribute(ExifInterface.TAG_ORIENTATION, orientation);
            output.saveAttributes();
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
