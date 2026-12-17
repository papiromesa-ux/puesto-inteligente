package com.puestointeligente.app;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Cámara privada dentro de la app: las fotos solo se guardan cifradas en almacenamiento interno. */
public class CameraActivity extends Activity {
    private static final int REQ_PERM = 401;

    private FrameLayout root;
    private TextureView textureView;
    private View gridView;
    private FrameLayout flashOverlay;
    private FrameLayout savingOverlay;
    private FrameLayout flashBtnSlot;
    private FrameLayout switchBtnSlot;
    private FrameLayout shutterBtn;
    private LinearLayout topBar;
    private LinearLayout bottomBar;

    private HandlerThread bgThread;
    private Handler bgHandler;
    private Handler mainHandler;

    private CameraManager manager;
    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private ImageReader imageReader;
    private String cameraId;
    private CameraCharacteristics characteristics;
    private Size previewSize;
    private int lensFacing = CameraCharacteristics.LENS_FACING_BACK;
    private boolean flashAvailable = false;
    private boolean flashEnabled = false;
    private boolean hasFront = false;
    private boolean hasBack = false;
    private boolean capturing = false;
    private boolean saving = false;
    private boolean finishWhenSaved = false;
    private boolean resumed = false;
    private boolean surfaceReady = false;
    private int jpegOrientation = 90;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
            getWindow().setStatusBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        mainHandler = new Handler(getMainLooper());
        manager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        scanCameras();
        buildUi();
        setContentView(root);

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_PERM);
        }
    }

    private void scanCameras() {
        hasBack = false;
        hasFront = false;
        if (manager == null) return;
        try {
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics ch = manager.getCameraCharacteristics(id);
                Integer face = ch.get(CameraCharacteristics.LENS_FACING);
                if (face == null) continue;
                if (face == CameraCharacteristics.LENS_FACING_BACK) hasBack = true;
                if (face == CameraCharacteristics.LENS_FACING_FRONT) hasFront = true;
            }
        } catch (Exception ignored) {}
        if (!hasBack && hasFront) lensFacing = CameraCharacteristics.LENS_FACING_FRONT;
        if (!hasBack && !hasFront) lensFacing = CameraCharacteristics.LENS_FACING_BACK;
    }

    // ------------------------------------------------------------------
    // Interfaz
    // ------------------------------------------------------------------

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        textureView = new TextureView(this);
        textureView.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(textureView);

        gridView = new GridOverlayView(this);
        gridView.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(gridView);

        // Degradados superior e inferior para que los controles se lean bien
        View topShade = new View(this);
        topShade.setBackground(Ui.gradient(new int[]{0xB3000000, 0x00000000}, 0, 0, 0, this,
                GradientDrawable.Orientation.TOP_BOTTOM));
        FrameLayout.LayoutParams tslp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 150));
        tslp.gravity = Gravity.TOP;
        root.addView(topShade, tslp);

        View bottomShade = new View(this);
        bottomShade.setBackground(Ui.gradient(new int[]{0x00000000, 0xCC000000}, 0, 0, 0, this,
                GradientDrawable.Orientation.TOP_BOTTOM));
        FrameLayout.LayoutParams bslp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 190));
        bslp.gravity = Gravity.BOTTOM;
        root.addView(bottomShade, bslp);

        // Barra superior
        topBar = Ui.row(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 8));

        FrameLayout closeBtn = glassCircleButton("close", 46, v -> finish());
        closeBtn.setContentDescription("Cerrar cámara");
        topBar.addView(closeBtn);

        LinearLayout titleCol = Ui.column(this);
        titleCol.setGravity(Gravity.CENTER);
        TextView title = Ui.textCenter(this, "Cámara privada", 12.5f, Color.WHITE);
        TextView sub = Ui.textCenter(this, "Cifrada · solo en esta app", 8.2f, 0xCCFFFFFF);
        titleCol.addView(title);
        titleCol.addView(Ui.space(this, 2));
        titleCol.addView(sub);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        topBar.addView(titleCol, tclp);

        flashBtnSlot = new FrameLayout(this);
        topBar.addView(flashBtnSlot, Ui.lp(Ui.dp(this, 46), Ui.dp(this, 46)));
        topBar.addView(Ui.space(this, 8));
        switchBtnSlot = new FrameLayout(this);
        topBar.addView(switchBtnSlot, Ui.lp(Ui.dp(this, 46), Ui.dp(this, 46)));

        FrameLayout.LayoutParams tblp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.gravity = Gravity.TOP;
        root.addView(topBar, tblp);

        // Barra inferior con obturador
        bottomBar = Ui.column(this);
        bottomBar.setGravity(Gravity.CENTER_HORIZONTAL);
        bottomBar.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 20));

        TextView hint = Ui.textCenter(this, "Toca el botón para capturar", 9.5f, 0xCCFFFFFF);
        bottomBar.addView(hint);
        bottomBar.addView(Ui.space(this, 12));

        LinearLayout shutterRow = Ui.row(this);
        shutterRow.setGravity(Gravity.CENTER);
        shutterRow.addView(new View(this), Ui.lp(Ui.dp(this, 46), Ui.dp(this, 46)));
        shutterRow.addView(Ui.space(this, 28));
        shutterBtn = new FrameLayout(this);
        shutterBtn.setClickable(true);
        shutterBtn.setFocusable(true);
        shutterBtn.setContentDescription("Capturar foto");
        GradientDrawable sbg = new GradientDrawable();
        sbg.setShape(GradientDrawable.OVAL);
        sbg.setColors(new int[]{0xFFFFFFFF, 0xFFE9F3E4});
        sbg.setStroke(Ui.dp(this, 4), 0xB3FFFFFF);
        shutterBtn.setBackground(sbg);
        shutterBtn.setElevation(Ui.dp(this, 4));
        View inner = new View(this);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setShape(GradientDrawable.OVAL);
        ibg.setColor(0xFF0B5A3C);
        inner.setBackground(ibg);
        inner.setLayoutParams(new FrameLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 54), Gravity.CENTER));
        shutterBtn.addView(inner);
        shutterBtn.setOnClickListener(v -> takePhoto());
        shutterRow.addView(shutterBtn, Ui.lp(Ui.dp(this, 76), Ui.dp(this, 76)));
        shutterRow.addView(Ui.space(this, 28));
        // Espacio simétrico (galería fue reemplazada por privacidad: sin acceso a galería)
        TextView privateTag = Ui.textCenter(this, "🔒", 15f, 0xE6FFFFFF);
        privateTag.setGravity(Gravity.CENTER);
        shutterRow.addView(privateTag, Ui.lp(Ui.dp(this, 46), Ui.dp(this, 46)));
        bottomBar.addView(shutterRow, Ui.lpWrap());

        FrameLayout.LayoutParams bblp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bblp.gravity = Gravity.BOTTOM;
        root.addView(bottomBar, bblp);

        // Destello blanco al capturar
        flashOverlay = new FrameLayout(this);
        flashOverlay.setBackgroundColor(Color.WHITE);
        flashOverlay.setAlpha(0f);
        flashOverlay.setClickable(false);
        root.addView(flashOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Capa "Guardando foto cifrada…"
        savingOverlay = new FrameLayout(this);
        savingOverlay.setBackgroundColor(0xB3021711);
        savingOverlay.setClickable(true);
        savingOverlay.setFocusable(true);
        savingOverlay.setVisibility(View.GONE);
        GlassView saveCard = new GlassView(this);
        saveCard.setRadius(24);
        saveCard.setGlassColors(0xF7FBFFF6, 0xE6D5F5DF);
        saveCard.setPadding(Ui.dp(this, 22), Ui.dp(this, 18), Ui.dp(this, 22), Ui.dp(this, 18));
        LinearLayout scol = Ui.column(this);
        scol.setGravity(Gravity.CENTER_HORIZONTAL);
        scol.addView(new GlyphView(this, "lock", 30, Ui.INK),
                new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
        scol.addView(Ui.space(this, 10));
        scol.addView(Ui.textCenter(this, "Guardando foto cifrada…", 11f, Ui.INK));
        saveCard.addView(scol, Ui.lpMatchWrap());
        savingOverlay.addView(saveCard, new FrameLayout.LayoutParams(Ui.dp(this, 250),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        root.addView(savingOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Márgenes del sistema (edge-to-edge en Android 15)
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            topBar.setPadding(Ui.dp(this, 14), top + Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
            bottomBar.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16),
                    bottom + Ui.dp(this, 16));
            return insets;
        });

        updateFlashButton();
        updateSwitchButton();

        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
                surfaceReady = true;
                configureTransform(width, height);
                if (resumed && hasPermission()) openCamera();
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
                configureTransform(width, height);
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
                surfaceReady = false;
                closeCamera();
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        });
    }

    private FrameLayout glassCircleButton(String glyph, int sizeDp, View.OnClickListener click) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColors(new int[]{0x66FFFFFF, 0x33FFFFFF});
        bg.setStroke(Ui.dp(this, 1), 0x88FFFFFF);
        f.setBackground(Ui.ripple(bg, 0x55FFFFFF));
        f.addView(new GlyphView(this, glyph, sizeDp * 0.48f, Color.WHITE),
                new FrameLayout.LayoutParams(Ui.dp(this, sizeDp * 0.48f), Ui.dp(this, sizeDp * 0.48f), Gravity.CENTER));
        f.setClickable(true);
        f.setFocusable(true);
        f.setOnClickListener(click);
        return f;
    }

    private FrameLayout glassCircleButton(String glyph, float sizeDp, View.OnClickListener click) {
        int size = Math.round(sizeDp);
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColors(new int[]{0x59FFFFFF, 0x26FFFFFF});
        bg.setStroke(Ui.dp(this, 1), 0x88FFFFFF);
        f.setBackground(Ui.ripple(bg, 0x55FFFFFF));
        float inner = sizeDp * 0.5f;
        f.addView(new GlyphView(this, glyph, inner, Color.WHITE),
                new FrameLayout.LayoutParams(Ui.dp(this, inner), Ui.dp(this, inner), Gravity.CENTER));
        f.setClickable(true);
        f.setFocusable(true);
        f.setOnClickListener(click);
        return f;
    }

    private void updateFlashButton() {
        flashBtnSlot.removeAllViews();
        boolean front = lensFacing == CameraCharacteristics.LENS_FACING_FRONT;
        boolean usable = flashAvailable && !front;
        String glyph = usable && flashEnabled ? "flash" : "flash";
        FrameLayout btn = glassCircleButton(glyph, 46, v -> toggleFlash());
        GlyphView gv = null;
        if (btn.getChildCount() > 0 && btn.getChildAt(0) instanceof GlyphView) gv = (GlyphView) btn.getChildAt(0);
        if (gv != null) gv.setTint(usable && flashEnabled ? Ui.NEON_GREEN : (usable ? Color.WHITE : 0x66FFFFFF));
        if (usable && flashEnabled) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColors(new int[]{0xCC0B5A3C, 0x99073B29});
            bg.setStroke(Ui.dp(this, 1.2f), 0xFFA8FF7A);
            btn.setBackground(Ui.ripple(bg, 0x55A8FF7A));
            if (gv != null) gv.setTint(Ui.NEON_GREEN);
        }
        flashBtnSlot.addView(btn, new FrameLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
    }

    private void updateSwitchButton() {
        switchBtnSlot.removeAllViews();
        FrameLayout btn = glassCircleButton("flip", 46, v -> switchLens());
        if (!(hasBack && hasFront)) btn.setAlpha(0.4f);
        switchBtnSlot.addView(btn, new FrameLayout.LayoutParams(Ui.dp(this, 46), Ui.dp(this, 46)));
    }

    private void toggleFlash() {
        if (!flashAvailable || lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            toast("El flash no está disponible en esta cámara");
            return;
        }
        if (saving || capturing) return;
        flashEnabled = !flashEnabled;
        updateFlashButton();
        startPreview();
    }

    private void switchLens() {
        if (!(hasBack && hasFront)) {
            toast("Este teléfono no tiene otra cámara");
            return;
        }
        if (saving || capturing) return;
        lensFacing = lensFacing == CameraCharacteristics.LENS_FACING_BACK
                ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
        previewSize = null;
        closeCamera();
        if (surfaceReady && resumed) {
            mainHandler.postDelayed(this::openCamera, 120);
        }
        updateSwitchButton();
    }

    private boolean hasPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERM) {
            boolean ok = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (ok) {
                if (resumed && surfaceReady) openCamera();
            } else {
                toast("Sin permiso de cámara no puedo tomar fotos");
                finish();
            }
        }
    }

    // ------------------------------------------------------------------
    // Ciclo de vida
    // ------------------------------------------------------------------

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        startBgThread();
        if (textureView.isAvailable()) {
            surfaceReady = true;
            if (hasPermission()) openCamera();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        closeCamera();
        if (bgThread != null) {
            bgThread.quitSafely();
            try { bgThread.join(400); } catch (InterruptedException ignored) {}
            bgThread = null;
            bgHandler = null;
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!isFinishing()) {
            App.cameraBackgrounded = true;
            // Si la app sale a segundo plano desde la cámara privada, se cierra la cámara
            // para que al volver se pida el PIN (salvo que se esté guardando una foto).
            if (!saving) finish();
            else finishWhenSaved = true;
        }
    }

    private void startBgThread() {
        if (bgThread != null) return;
        bgThread = new HandlerThread("camara-privada");
        bgThread.start();
        bgHandler = new Handler(bgThread.getLooper());
    }

    // ------------------------------------------------------------------
    // Camera2
    // ------------------------------------------------------------------

    private void openCamera() {
        if (manager == null || !hasPermission() || cameraDevice != null || !surfaceReady) return;
        startBgThread();
        try {
            cameraId = null;
            CameraCharacteristics chosen = null;
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics ch = manager.getCameraCharacteristics(id);
                Integer face = ch.get(CameraCharacteristics.LENS_FACING);
                if (face != null && face == lensFacing) {
                    cameraId = id;
                    chosen = ch;
                    break;
                }
            }
            if (cameraId == null) {
                toast("No se encontró una cámara disponible");
                finish();
                return;
            }
            characteristics = chosen;
            Boolean flash = chosen.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            flashAvailable = flash != null && flash;
            if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) flashEnabled = false;
            updateFlashButton();

            StreamConfigurationMap map = chosen.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size jpegSize = null;
            if (map != null) {
                Size[] sizes = map.getOutputSizes(android.graphics.ImageFormat.JPEG);
                if (sizes != null) {
                    List<Size> list = new ArrayList<>(Arrays.asList(sizes));
                    Collections.sort(list, (a, b) -> Long.compare((long) a.getWidth() * a.getHeight(),
                            (long) b.getWidth() * b.getHeight()));
                    // Preferimos el tamaño más grande hasta ~12MP para buena calidad sin agotar memoria
                    for (Size s : list) {
                        long px = (long) s.getWidth() * s.getHeight();
                        if (px <= 4200000L) jpegSize = s;
                    }
                    if (jpegSize == null) jpegSize = list.get(0);
                }
            }
            if (jpegSize == null) jpegSize = new Size(1280, 960);

            // Tamaño de vista previa: 16:9 cercano a 720p/1080p, sin superar 1080p
            previewSize = null;
            if (map != null) {
                Size[] psizes = map.getOutputSizes(SurfaceTexture.class);
                if (psizes != null && psizes.length > 0) {
                    double bestDiff = Double.MAX_VALUE;
                    for (Size s : psizes) {
                        long px = (long) s.getWidth() * s.getHeight();
                        if (px < 640L * 480L || px > 1920L * 1080L) continue;
                        int sw = Math.max(s.getWidth(), s.getHeight());
                        int sh = Math.min(s.getWidth(), s.getHeight());
                        double diff = Math.abs(sw / (double) Math.max(1, sh) - 16.0 / 9.0);
                        if (diff < bestDiff) { bestDiff = diff; previewSize = s; }
                    }
                }
            }
            if (previewSize == null) previewSize = new Size(1280, 720);

            // Calculamos orientación JPEG para pantalla bloqueada en vertical
            int sensorOrientation = chosen.get(CameraCharacteristics.SENSOR_ORIENTATION) == null ? 90
                    : chosen.get(CameraCharacteristics.SENSOR_ORIENTATION);
            if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
                jpegOrientation = (sensorOrientation + 360) % 360;
                jpegOrientation = (360 - jpegOrientation) % 360;
            } else {
                jpegOrientation = sensorOrientation;
            }

            if (imageReader != null) {
                imageReader.close();
                imageReader = null;
            }
            imageReader = ImageReader.newInstance(jpegSize.getWidth(), jpegSize.getHeight(),
                    android.graphics.ImageFormat.JPEG, 2);
            imageReader.setOnImageAvailableListener(this::onJpegAvailable, bgHandler);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                manager.openCamera(cameraId, new CameraDevice.StateCallback() {
                    @Override public void onOpened(CameraDevice camera) {
                        cameraDevice = camera;
                        if (surfaceReady) createSession();
                        else closeCamera();
                    }
                    @Override public void onDisconnected(CameraDevice camera) {
                        camera.close();
                        if (cameraDevice == camera) cameraDevice = null;
                    }
                    @Override public void onError(CameraDevice camera, int error) {
                        camera.close();
                        if (cameraDevice == camera) cameraDevice = null;
                        mainHandler.post(() -> {
                            toast("No se pudo abrir la cámara (error " + error + ")");
                        });
                    }
                }, bgHandler);
            }
        } catch (SecurityException se) {
            toast("Permiso de cámara denegado");
        } catch (CameraAccessException | IllegalArgumentException e) {
            toast("No se pudo iniciar la cámara en este teléfono");
        } catch (Exception e) {
            toast("No se pudo iniciar la cámara");
        }
    }

    private void configureTransform(int viewWidth, int viewHeight) {
        // La vista previa se pide en vertical (buffer con lados intercambiados) y se escala
        // de forma uniforme para cubrir la pantalla sin deformar (recorte tipo centro).
        if (textureView == null || previewSize == null || viewWidth <= 0 || viewHeight <= 0) return;
        try {
            int bufferW = previewSize.getHeight();
            int bufferH = previewSize.getWidth();
            float scale = Math.max(viewWidth / (float) bufferW, viewHeight / (float) bufferH);
            Matrix matrix = new Matrix();
            matrix.setScale(scale * bufferW / viewWidth, scale * bufferH / viewHeight,
                    viewWidth / 2f, viewHeight / 2f);
            if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
                matrix.postScale(-1f, 1f, viewWidth / 2f, viewHeight / 2f);
            }
            textureView.setTransform(matrix);
        } catch (Exception ignored) {}
    }

    private void createSession() {
        CameraDevice device = cameraDevice;
        if (device == null || imageReader == null || textureView.getSurfaceTexture() == null) return;
        try {
            SurfaceTexture texture = textureView.getSurfaceTexture();
            if (texture == null) return;
            Size pv = previewSize == null ? new Size(1280, 720) : previewSize;
            texture.setDefaultBufferSize(pv.getWidth(), pv.getHeight());
            Surface previewSurface = new Surface(texture);
            List<Surface> surfaces = new ArrayList<>();
            surfaces.add(previewSurface);
            surfaces.add(imageReader.getSurface());
            device.createCaptureSession(surfaces, new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession session) {
                    if (cameraDevice == null) return;
                    captureSession = session;
                    final int vw = textureView.getWidth();
                    final int vh = textureView.getHeight();
                    mainHandler.post(() -> configureTransform(vw, vh));
                    startPreview();
                }
                @Override public void onConfigureFailed(CameraCaptureSession session) {
                    mainHandler.post(() -> toast("No se pudo preparar la vista previa"));
                }
            }, bgHandler);
        } catch (CameraAccessException | IllegalStateException e) {
            mainHandler.post(() -> toast("No se pudo preparar la cámara"));
        }
    }

    private Surface previewSurfaceForTransform;

    private void startPreview() {
        if (cameraDevice == null || captureSession == null) return;
        try {
            SurfaceTexture texture = textureView.getSurfaceTexture();
            if (texture == null) return;
            Size pv = previewSize == null ? new Size(1280, 720) : previewSize;
            texture.setDefaultBufferSize(pv.getWidth(), pv.getHeight());
            Surface previewSurface = new Surface(texture);
            CaptureRequest.Builder builder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            builder.addTarget(previewSurface);
            builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
            captureSession.setRepeatingRequest(builder.build(), null, bgHandler);
        } catch (Exception ignored) {}
    }

    private void takePhoto() {
        if (saving || capturing) return;
        final CameraDevice device = cameraDevice;
        final CameraCaptureSession session = captureSession;
        if (device == null || session == null || imageReader == null) {
            toast("La cámara aún se está preparando");
            return;
        }
        try {
            capturing = true;
            CaptureRequest.Builder builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            builder.addTarget(imageReader.getSurface());
            builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            builder.set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation);
            if (flashEnabled && flashAvailable && lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_SINGLE);
            }
            // Animación del obturador y destello
            shutterBtn.animate().scaleX(0.86f).scaleY(0.86f).setDuration(70).withEndAction(() ->
                    shutterBtn.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
            flashOverlay.animate().cancel();
            flashOverlay.setAlpha(0.85f);
            flashOverlay.animate().alpha(0f).setDuration(260).start();

            session.capture(builder.build(), new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureCompleted(CameraCaptureSession s, CaptureRequest request,
                                                         TotalCaptureResult result) {
                    // El JPEG llega por ImageReader; si por alguna razón no llega, liberamos el obturador
                    bgHandler.postDelayed(() -> {
                        if (capturing && !saving) capturing = false;
                    }, 2500);
                }
                @Override public void onCaptureFailed(CameraCaptureSession s, CaptureRequest request,
                                                      CaptureFailure failure) {
                    capturing = false;
                    mainHandler.post(() -> toast("No se pudo capturar la foto. Intenta de nuevo."));
                }
            }, bgHandler);
        } catch (Exception e) {
            capturing = false;
            toast("No se pudo capturar la foto. Intenta de nuevo.");
        }
    }

    private void onJpegAvailable(ImageReader reader) {
        Image image = null;
        try {
            image = reader.acquireLatestImage();
            if (image == null) return;
            if (saving) return;
            saving = true;
            Image.Plane[] planes = image.getPlanes();
            if (planes == null || planes.length == 0) return;
            ByteBuffer buffer = planes[0].getBuffer();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            image.close();
            image = null;
            capturing = false;
            mainHandler.post(() -> savingOverlay.setVisibility(View.VISIBLE));
            Models.Photo photo = PhotoStore.importCameraJpeg(getApplicationContext(), bytes);
            mainHandler.post(() -> {
                saving = false;
                savingOverlay.setVisibility(View.GONE);
                if (photo != null) {
                    toast("Foto guardada cifrada");
                    Intent data = new Intent();
                    data.putExtra("photo_file", photo.filename);
                    setResult(RESULT_OK, data);
                    finish();
                } else {
                    toast("No se pudo guardar la foto. Intenta de nuevo.");
                    if (finishWhenSaved) finish();
                }
            });
        } catch (Exception e) {
            mainHandler.post(() -> {
                saving = false;
                if (savingOverlay != null) savingOverlay.setVisibility(View.GONE);
                toast("No se pudo guardar la foto. Intenta de nuevo.");
            });
        } finally {
            if (image != null) {
                try { image.close(); } catch (Exception ignored) {}
            }
        }
    }

    private void closeCamera() {
        capturing = false;
        try {
            if (captureSession != null) {
                captureSession.close();
                captureSession = null;
            }
        } catch (Exception ignored) {}
        try {
            if (cameraDevice != null) {
                cameraDevice.close();
                cameraDevice = null;
            }
        } catch (Exception ignored) {}
        try {
            if (imageReader != null) {
                imageReader.close();
                imageReader = null;
            }
        } catch (Exception ignored) {}
        if (savingOverlay != null) savingOverlay.setVisibility(View.GONE);
    }

    private void toast(String msg) {
        try {
            android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {}
    }

    /** Cuadrícula 3x3 para encuadrar la foto. */
    private static class GridOverlayView extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint framePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        GridOverlayView(Context c) {
            super(c);
            paint.setColor(0x66FFFFFF);
            paint.setStrokeWidth(Ui.dp(c, 0.8f));
            framePaint.setColor(0x99FFFFFF);
            framePaint.setStrokeWidth(Ui.dp(c, 2f));
            framePaint.setStyle(android.graphics.Paint.Style.STROKE);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float padX = w * 0.055f;
            float padY = h * 0.16f;
            float left = padX, right = w - padX, top = padY, bottom = h - padY;
            // Líneas de tercios
            for (int i = 1; i <= 2; i++) {
                float x = left + (right - left) * i / 3f;
                canvas.drawLine(x, top, x, bottom, paint);
                float y = top + (bottom - top) * i / 3f;
                canvas.drawLine(left, y, right, y, paint);
            }
            // Esquinas
            float corner = Math.min(w, h) * 0.055f;
            int save = canvas.save();
            android.graphics.Path path = new android.graphics.Path();
            // Sup izq
            path.moveTo(left, top + corner); path.lineTo(left, top); path.lineTo(left + corner, top);
            // Sup der
            path.moveTo(right - corner, top); path.lineTo(right, top); path.lineTo(right, top + corner);
            // Inf der
            path.moveTo(right, bottom - corner); path.lineTo(right, bottom); path.lineTo(right - corner, bottom);
            // Inf izq
            path.moveTo(left + corner, bottom); path.lineTo(left, bottom); path.lineTo(left, bottom - corner);
            canvas.drawPath(path, framePaint);
            canvas.restoreToCount(save);
        }
    }
}
