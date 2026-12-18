package com.puestointeligente.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;
import android.util.LruCache;

import com.puestointeligente.app.Models.Photo;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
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

/**
 * Fotos y videos privados: se guardan cifrados con AES-GCM dentro de filesDir/private_photos.
 * La llave vive en el Android Keystore del teléfono. Nada se sube ni se copia a la galería.
 *
 * Formato PIF1: foto cifrada en bloque (compatible con versiones anteriores).
 * Formato PIF2: archivo grande (videos) cifrado por bloques de 128 KB para no llenar la memoria.
 */
public final class PhotoStore {
    private static final String TAG = "PhotoStore";
    private static final String KEY_ALIAS = "puesto_private_photos_v1";
    private static final int MAGIC_PIF1 = 0x50494631; // "PIF1"
    private static final int MAGIC_PIF2 = 0x50494632; // "PIF2"
    private static final int MAX_STORED_DIM = 2048;
    private static final int STREAM_CHUNK = 128 * 1024;

    public static final ExecutorService IO = Executors.newFixedThreadPool(3);
    public static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(48);

    private PhotoStore() {}

    /** Resultado de guardar o importar: la foto/video o un motivo legible del fallo. */
    public static class SaveResult {
        public Photo photo;
        public String error;

        public boolean ok() { return photo != null; }

        static SaveResult ok(Photo p) {
            SaveResult r = new SaveResult();
            r.photo = p;
            return r;
        }

        static SaveResult fail(String msg) {
            SaveResult r = new SaveResult();
            r.error = msg;
            return r;
        }
    }

    public static File photosDir(Context c) {
        File d = new File(c.getFilesDir(), "private_photos");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ------------------------------------------------------------------
    // Llave del Keystore (se repara sola si quedó dañada o invalidada)
    // ------------------------------------------------------------------

    private static synchronized SecretKey loadOrCreateKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        try {
            if (ks.containsAlias(KEY_ALIAS)) {
                KeyStore.Entry e = ks.getEntry(KEY_ALIAS, null);
                if (e instanceof KeyStore.SecretKeyEntry) {
                    SecretKey k = ((KeyStore.SecretKeyEntry) e).getSecretKey();
                    if (k != null) return k;
                }
                // La entrada existe pero no sirve: se borra para generar una nueva.
                try { ks.deleteEntry(KEY_ALIAS); } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            Log.e(TAG, "La llave privada no se pudo leer; se regenerará", e);
            try { ks.deleteEntry(KEY_ALIAS); } catch (Exception ignored) {}
        }
        try {
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build();
            kg.init(spec);
            return kg.generateKey();
        } catch (Exception e) {
            Log.e(TAG, "No se pudo crear la llave de 256 bits; se intenta con 128", e);
            try {
                KeyStore ks2 = KeyStore.getInstance("AndroidKeyStore");
                ks2.load(null);
                ks2.deleteEntry(KEY_ALIAS);
            } catch (Exception ignored) {}
            KeyGenerator kg2 = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build();
            kg2.init(spec);
            return kg2.generateKey();
        }
    }

    // ------------------------------------------------------------------
    // Cifrado / descifrado
    // ------------------------------------------------------------------

    private static void writeInt(FileOutputStream out, int v) throws IOException {
        out.write((v >>> 24) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write(v & 0xFF);
    }

    private static byte[] readAll(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    private static void replaceFile(File tmp, File out) throws IOException {
        if (out.exists()) out.delete();
        if (!tmp.renameTo(out)) {
            try (FileInputStream in = new FileInputStream(tmp); FileOutputStream fos = new FileOutputStream(out)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                fos.getFD().sync();
            }
            tmp.delete();
        }
    }

    /** Cifra bytes (formato PIF1) y los guarda con el nombre indicado. */
    private static void encryptBytesOrThrow(Context c, byte[] plain, String filename) throws Exception {
        SecretKey key = loadOrCreateKey();
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        byte[] ct = cipher.doFinal(plain);
        File tmp = new File(photosDir(c), filename + ".tmp");
        File out = new File(photosDir(c), filename);
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            writeInt(fos, MAGIC_PIF1);
            fos.write(iv);
            fos.write(ct);
            fos.getFD().sync();
        }
        replaceFile(tmp, out);
    }

    /** Compatibilidad: devuelve true si pudo cifrar y guardar. */
    public static boolean encryptToFile(Context c, byte[] plain, String filename) {
        try {
            encryptBytesOrThrow(c, plain, filename);
            return true;
        } catch (Throwable e) {
            Log.e(TAG, "No se pudo cifrar " + filename, e);
            new File(photosDir(c), filename + ".tmp").delete();
            return false;
        }
    }

    private static byte[] chunkIv(byte[] base, int counter) {
        byte[] iv = new byte[12];
        System.arraycopy(base, 0, iv, 0, 8);
        iv[8] = (byte) (counter >>> 24);
        iv[9] = (byte) (counter >>> 16);
        iv[10] = (byte) (counter >>> 8);
        iv[11] = (byte) counter;
        return iv;
    }

    /** Cifra un archivo por bloques (formato PIF2) sin cargarlo completo en memoria. */
    private static void encryptFilePif2(File src, File out, SecretKey key) throws Exception {
        File tmp = new File(out.getParentFile(), out.getName() + ".tmp");
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream fos = new FileOutputStream(tmp)) {
            byte[] baseIv = new byte[12];
            new SecureRandom().nextBytes(baseIv);
            DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(fos, 64 * 1024));
            dos.writeInt(MAGIC_PIF2);
            dos.write(baseIv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            byte[] buf = new byte[STREAM_CHUNK];
            int n, counter = 0;
            while ((n = in.read(buf)) > 0) {
                cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, chunkIv(baseIv, counter++)));
                byte[] ct = cipher.doFinal(buf, 0, n);
                dos.writeInt(ct.length);
                dos.write(ct);
            }
            dos.writeInt(0);
            dos.flush();
            fos.getFD().sync();
        } catch (Exception e) {
            tmp.delete();
            throw e;
        }
        replaceFile(tmp, out);
    }

    /** Descifra (PIF1 o PIF2) hacia un archivo temporal en claro. Devuelve true si tuvo éxito. */
    public static boolean decryptToFile(Context c, String filename, File dest) {
        File f = new File(photosDir(c), filename);
        if (!f.exists()) return false;
        try (DataInputStream dis = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 64 * 1024))) {
            int magic = dis.readInt();
            SecretKey key = loadOrCreateKey();
            if (magic == MAGIC_PIF1) {
                byte[] iv = new byte[12];
                dis.readFully(iv);
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = dis.read(buf)) > 0) bos.write(buf, 0, n);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
                byte[] pt = cipher.doFinal(bos.toByteArray());
                try (FileOutputStream out = new FileOutputStream(dest)) {
                    out.write(pt);
                    out.getFD().sync();
                }
                return true;
            }
            if (magic == MAGIC_PIF2) {
                byte[] baseIv = new byte[12];
                dis.readFully(baseIv);
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                int counter = 0;
                try (FileOutputStream out = new FileOutputStream(dest)) {
                    while (true) {
                        int len = dis.readInt();
                        if (len == 0) break;
                        if (len < 16 || len > STREAM_CHUNK + 128) throw new IOException("bloque inválido");
                        byte[] ct = new byte[len];
                        dis.readFully(ct);
                        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, chunkIv(baseIv, counter++)));
                        out.write(cipher.doFinal(ct));
                    }
                    out.getFD().sync();
                }
                return true;
            }
            Log.e(TAG, "Formato desconocido al descifrar " + filename);
            return false;
        } catch (Throwable e) {
            Log.e(TAG, "No se pudo descifrar " + filename, e);
            if (dest.exists()) dest.delete();
            return false;
        }
    }

    public static byte[] decryptFile(Context c, String filename) {
        File tmp = null;
        try {
            tmp = File.createTempFile("dec", ".bin", c.getCacheDir());
            if (!decryptToFile(c, filename, tmp)) return null;
            return readAll(tmp);
        } catch (Throwable e) {
            Log.e(TAG, "decryptFile " + filename, e);
            return null;
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    public static void deleteFile(Context c, String filename) {
        CACHE.remove(cacheKey(filename, 360));
        CACHE.remove(cacheKey(filename, 1600));
        String thumb = filename + ".thumb";
        CACHE.remove(cacheKey(thumb, 360));
        File f = new File(photosDir(c), filename);
        if (f.exists()) f.delete();
        File t = new File(photosDir(c), thumb);
        if (t.exists()) t.delete();
    }

    // ------------------------------------------------------------------
    // Miniaturas y visor
    // ------------------------------------------------------------------

    private static String cacheKey(String filename, int max) { return filename + "@" + max; }

    private static int calculateInSampleSize(int w, int h, int req) {
        int sample = 1;
        float limit = req * 1.6f;
        while (sample < 32 && Math.max(w, h) / (float) sample > limit) sample *= 2;
        return sample;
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
        } catch (Throwable e) {
            Log.e(TAG, "No se pudo cargar la imagen " + filename, e);
            return null;
        }
    }

    public static Bitmap loadFull(Context c, String filename) {
        return loadBitmap(c, filename, 1600);
    }

    public static Bitmap loadThumb(Context c, String filename) {
        return loadBitmap(c, filename, 360);
    }

    /** Miniatura de una foto o video privado. */
    public static Bitmap loadThumb(Context c, Photo p) {
        if (p == null) return null;
        if (p.isVideo()) {
            Bitmap b = loadBitmap(c, p.filename + ".thumb", 360);
            if (b != null) return b;
            return null;
        }
        return loadBitmap(c, p.filename, 360);
    }

    // ------------------------------------------------------------------
    // Procesar imágenes
    // ------------------------------------------------------------------

    private static byte[] processImageToJpeg(File src, int maxDim, int quality, boolean mirror) throws Exception {
        int rotation = 0;
        boolean flip = false;
        try {
            ExifInterface exif = new ExifInterface(src.getAbsolutePath());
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
        } catch (Exception e) {
            Log.w(TAG, "EXIF no disponible", e);
        }

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(src.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalStateException("la imagen está dañada o no es compatible");
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim);
        opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bmp = BitmapFactory.decodeFile(src.getAbsolutePath(), opts);
        if (bmp == null) throw new IllegalStateException("no se pudo leer la imagen");
        try {
            Matrix m = new Matrix();
            if (rotation != 0) m.postRotate(rotation);
            if (flip) m.postScale(-1, 1);
            if (mirror) m.postScale(-1, 1);
            int big = Math.max(bmp.getWidth(), bmp.getHeight());
            if (big > maxDim) {
                float s = maxDim / (float) big;
                m.postScale(s, s);
            }
            if (!m.isIdentity()) {
                Bitmap t = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (t != bmp) {
                    bmp.recycle();
                    bmp = t;
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out);
            return out.toByteArray();
        } finally {
            if (!bmp.isRecycled()) bmp.recycle();
        }
    }

    private static String describe(Throwable t) {
        if (t instanceof OutOfMemoryError) return "no hay memoria suficiente";
        if (t instanceof IOException) return "no se pudo escribir en el almacenamiento";
        String m = t.getMessage();
        if (m != null && !m.isEmpty() && m.length() <= 60) return m;
        return "error inesperado (" + t.getClass().getSimpleName() + ")";
    }

    private static SaveResult storeImageAndRow(Context c, byte[] jpeg, String prefix, byte[] thumb,
                                               String kind, long durationMs) {
        String filename = prefix + "_" + System.currentTimeMillis() + "_"
                + (1000 + new SecureRandom().nextInt(9000)) + ".pi";
        try {
            encryptBytesOrThrow(c, jpeg, filename);
        } catch (Throwable e) {
            Log.e(TAG, "No se pudo cifrar la imagen", e);
            new File(photosDir(c), filename + ".tmp").delete();
            return SaveResult.fail("no se pudo cifrar en este teléfono");
        }
        if (thumb != null) {
            try {
                encryptBytesOrThrow(c, thumb, filename + ".thumb");
            } catch (Throwable e) {
                Log.w(TAG, "No se pudo guardar la miniatura", e);
                deleteFile(c, filename);
                return SaveResult.fail("no se pudo cifrar la miniatura");
            }
        }
        Photo p = Store.get().addPhoto(filename, "", kind, durationMs);
        if (p == null) {
            deleteFile(c, filename);
            return SaveResult.fail("no se pudo registrar en la base de datos");
        }
        return SaveResult.ok(p);
    }

    /** Guarda una foto capturada por la cámara privada (JPEG crudo de Camera2). */
    public static SaveResult saveCameraPhoto(Context c, byte[] jpeg, boolean mirrorFront) {
        if (jpeg == null || jpeg.length < 100) return SaveResult.fail("la cámara no entregó la imagen");
        File tmp = null;
        try {
            tmp = File.createTempFile("capture", ".jpg", c.getCacheDir());
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(jpeg);
            }
            byte[] jpg = processImageToJpeg(tmp, MAX_STORED_DIM, 86, mirrorFront);
            return storeImageAndRow(c, jpg, "foto", null, "photo", 0);
        } catch (Throwable t) {
            Log.e(TAG, "saveCameraPhoto", t);
            return SaveResult.fail(describe(t));
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    /** Importa una foto existente del teléfono (archivo temporal ya copiado). */
    public static SaveResult importImageFile(Context c, File src) {
        if (src == null || !src.exists() || src.length() < 16) return SaveResult.fail("el archivo está vacío");
        try {
            byte[] jpg = processImageToJpeg(src, MAX_STORED_DIM, 88, false);
            return storeImageAndRow(c, jpg, "foto", null, "photo", 0);
        } catch (Throwable t) {
            Log.e(TAG, "importImageFile", t);
            return SaveResult.fail(describe(t));
        }
    }

    // ------------------------------------------------------------------
    // Videos
    // ------------------------------------------------------------------

    public static long videoDurationMs(File f) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(f.getAbsolutePath());
            String d = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d == null) return 0;
            return Long.parseLong(d);
        } catch (Exception e) {
            Log.w(TAG, "No se pudo leer la duración del video", e);
            return 0;
        } finally {
            try { mmr.release(); } catch (Exception ignored) {}
        }
    }

    private static byte[] makeVideoThumb(File src) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(src.getAbsolutePath());
            Bitmap frame = mmr.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) frame = mmr.getFrameAtTime(0);
            if (frame == null) return null;
            int rotation = 0;
            try {
                String r = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                if (r != null) rotation = Integer.parseInt(r);
            } catch (Exception ignored) {}
            int w = frame.getWidth(), h = frame.getHeight();
            int side = Math.max(w, h);
            Matrix m = new Matrix();
            if (rotation != 0) m.postRotate(rotation);
            if (side > 512) {
                float s = 512f / side;
                m.postScale(s, s);
            }
            if (!m.isIdentity()) {
                Bitmap t = Bitmap.createBitmap(frame, 0, 0, w, h, m, true);
                if (t != frame) {
                    frame.recycle();
                    frame = t;
                }
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            frame.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            frame.recycle();
            return bos.toByteArray();
        } catch (Throwable t) {
            Log.w(TAG, "No se pudo crear la miniatura del video", t);
            return null;
        } finally {
            try { mmr.release(); } catch (Exception ignored) {}
        }
    }

    /** Cifra un video (archivo temporal MP4) y lo registra como video privado. */
    public static SaveResult saveVideoFile(Context c, File src, long durationMs, String prefix) {
        if (src == null || !src.exists() || src.length() < 512) return SaveResult.fail("el video quedó vacío");
        String filename = (prefix == null ? "video" : prefix) + "_" + System.currentTimeMillis() + "_"
                + (1000 + new SecureRandom().nextInt(9000)) + ".pi";
        File out = new File(photosDir(c), filename);
        try {
            encryptFilePif2(src, out, loadOrCreateKey());
        } catch (Throwable t) {
            Log.e(TAG, "No se pudo cifrar el video", t);
            new File(photosDir(c), filename + ".tmp").delete();
            out.delete();
            return SaveResult.fail(describe(t));
        }
        byte[] thumb = null;
        try {
            thumb = makeVideoThumb(src);
        } catch (Throwable t) {
            Log.w(TAG, "Miniatura de video no disponible", t);
        }
        if (thumb != null) {
            try {
                encryptBytesOrThrow(c, thumb, filename + ".thumb");
            } catch (Throwable t) {
                Log.w(TAG, "No se pudo guardar la miniatura del video", t);
                new File(photosDir(c), filename + ".thumb").delete();
            }
        }
        Photo p = Store.get().addPhoto(filename, "", "video", durationMs);
        if (p == null) {
            deleteFile(c, filename);
            return SaveResult.fail("no se pudo registrar en la base de datos");
        }
        return SaveResult.ok(p);
    }
}
