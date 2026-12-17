package com.puestointeligente.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import com.puestointeligente.app.Models.Photo;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

/**
 * Fotos privadas: se guardan cifradas con AES-GCM dentro de filesDir/private_photos.
 * La llave vive en el Android Keystore del teléfono. Nada se sube ni se copia a la galería.
 */
public final class PhotoStore {
    private PhotoStore() {}

    private static final String KEY_ALIAS = "puesto_private_photos_v1";
    private static final int MAGIC = 0x50494631; // PIF1
    private static final int MAX_STORED_DIM = 2048;

    public static final ExecutorService IO = Executors.newFixedThreadPool(3);
    public static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(48);

    public static File photosDir(Context c) {
        File d = new File(c.getFilesDir(), "private_photos");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static synchronized SecretKey getOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) {
            KeyStore.Entry e = ks.getEntry(KEY_ALIAS, null);
            if (e instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) e).getSecretKey();
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }

    private static void writeInt(FileOutputStream out, int v) throws IOException {
        out.write((v >>> 24) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write(v & 0xFF);
    }

    private static byte[] readAll(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    /** Cifra bytes y los guarda con el nombre indicado. Devuelve true si tuvo éxito. */
    public static boolean encryptToFile(Context c, byte[] plain, String filename) {
        File tmp = new File(photosDir(c), filename + ".tmp");
        File out = new File(photosDir(c), filename);
        try {
            SecretKey key = getOrCreateKey();
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] ct = cipher.doFinal(plain);
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                writeInt(fos, MAGIC);
                fos.write(iv);
                fos.write(ct);
                fos.getFD().sync();
            }
            if (out.exists()) out.delete();
            if (!tmp.renameTo(out)) {
                // respaldo por si el sistema de archivos no permite rename
                try (FileInputStream in = new FileInputStream(tmp); FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                }
                tmp.delete();
            }
            return true;
        } catch (Exception e) {
            tmp.delete();
            return false;
        }
    }

    public static byte[] decryptFile(Context c, String filename) {
        File f = new File(photosDir(c), filename);
        if (!f.exists()) return null;
        try {
            byte[] all = readAll(f);
            if (all.length < 20) return null;
            int magic = ((all[0] & 0xFF) << 24) | ((all[1] & 0xFF) << 16) | ((all[2] & 0xFF) << 8) | (all[3] & 0xFF);
            if (magic != MAGIC) return null;
            byte[] iv = new byte[12];
            System.arraycopy(all, 4, iv, 0, 12);
            byte[] ct = new byte[all.length - 16];
            System.arraycopy(all, 16, ct, 0, ct.length);
            SecretKey key = getOrCreateKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return cipher.doFinal(ct);
        } catch (Exception e) {
            return null;
        }
    }

    public static void deleteFile(Context c, String filename) {
        CACHE.remove(cacheKey(filename, 360));
        CACHE.remove(cacheKey(filename, 1600));
        File f = new File(photosDir(c), filename);
        if (f.exists()) f.delete();
    }

    private static String cacheKey(String filename, int max) { return filename + "@" + max; }

    private static int calculateInSampleSize(int w, int h, int req) {
        int sample = 1;
        while ((w / sample) > req * 2 || (h / sample) > req * 2) sample *= 2;
        return Math.max(1, sample);
    }

    /** Carga y descifra un bitmap optimizado para el tamaño pedido. */
    public static Bitmap loadBitmap(Context c, String filename, int maxSize) {
        String key = cacheKey(filename, maxSize);
        Bitmap cached = CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        byte[] data = decryptFile(c, filename);
        if (data == null) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxSize);
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (bmp == null) return null;
            int big = Math.max(bmp.getWidth(), bmp.getHeight());
            if (big > maxSize * 1.15f) {
                float scale = maxSize / (float) big;
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.getWidth() * scale)),
                        Math.max(1, Math.round(bmp.getHeight() * scale)), true);
                if (scaled != bmp) bmp.recycle();
                bmp = scaled;
            }
            CACHE.put(key, bmp);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    public static Bitmap loadFull(Context c, String filename) {
        return loadBitmap(c, filename, 1600);
    }

    public static Bitmap loadThumb(Context c, String filename) {
        return loadBitmap(c, filename, 360);
    }

    /**
     * Procesa el JPEG capturado por la cámara: corrige orientación EXIF, reduce a 2048 px,
     * recomprime, cifra y registra la foto. Se llama desde un hilo de fondo.
     */
    public static Photo importCameraJpeg(Context c, byte[] jpeg) {
        if (jpeg == null || jpeg.length < 100) return null;
        File tmp = null;
        Bitmap bmp = null;
        try {
            tmp = File.createTempFile("capture", ".jpg", c.getCacheDir());
            try (FileOutputStream fos = new FileOutputStream(tmp)) { fos.write(jpeg); }
            int rotation = 0;
            boolean flip = false;
            try {
                ExifInterface exif = new ExifInterface(tmp.getAbsolutePath());
                int o = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                switch (o) {
                    case ExifInterface.ORIENTATION_ROTATE_90: rotation = 90; break;
                    case ExifInterface.ORIENTATION_ROTATE_180: rotation = 180; break;
                    case ExifInterface.ORIENTATION_ROTATE_270: rotation = 270; break;
                    case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: flip = true; break;
                    case ExifInterface.ORIENTATION_FLIP_VERTICAL: rotation = 180; flip = true; break;
                    case ExifInterface.ORIENTATION_TRANSPOSE: rotation = 90; flip = true; break;
                    case ExifInterface.ORIENTATION_TRANSVERSE: rotation = 270; flip = true; break;
                    default: break;
                }
            } catch (Exception ignored) {}

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, bounds);
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = calculateInSampleSize(Math.max(1, bounds.outWidth), Math.max(1, bounds.outHeight), MAX_STORED_DIM);
            bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, opts);
            if (bmp == null) return null;

            Matrix m = new Matrix();
            if (rotation != 0) m.postRotate(rotation);
            if (flip) m.postScale(-1, 1);
            int bw = bmp.getWidth(), bh = bmp.getHeight();
            if (rotation == 90 || rotation == 270) { bw = bmp.getHeight(); bh = bmp.getWidth(); }
            if (rotation != 0 || flip) {
                Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (rotated != bmp) { bmp.recycle(); bmp = rotated; }
            }
            int big = Math.max(bmp.getWidth(), bmp.getHeight());
            if (big > MAX_STORED_DIM) {
                float s = MAX_STORED_DIM / (float) big;
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.getWidth() * s)),
                        Math.max(1, Math.round(bmp.getHeight() * s)), true);
                if (scaled != bmp) { bmp.recycle(); bmp = scaled; }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 86, out);
            byte[] jpg = out.toByteArray();
            String filename = "foto_" + System.currentTimeMillis() + "_" + (1000 + new SecureRandom().nextInt(9000)) + ".pi";
            if (!encryptToFile(c, jpg, filename)) return null;
            return Store.get().addPhoto(filename, "");
        } catch (Exception e) {
            return null;
        } finally {
            if (bmp != null && !bmp.isRecycled()) bmp.recycle();
            if (tmp != null) tmp.delete();
        }
    }
}
