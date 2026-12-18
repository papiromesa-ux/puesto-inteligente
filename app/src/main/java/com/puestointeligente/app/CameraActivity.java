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
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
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
import android.widget.Space;
import android.widget.TextView;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Cámara privada dentro de la app: fotos y videos solo se guardan en el almacenamiento privado de la app. */
public class CameraActivity extends Activity {
    private static final String TAG = "CameraActivity";
    private static final int REQ_PERM = 401;
    private static final int REQ_AUDIO = 402;
    private static final long MAX_VIDEO_MS = 5 * 60 * 1000L;

    private FrameLayout root;
    private TextureView textureView;
    private View gridView;
    private FrameLayout flashOverlay;
    private FrameLayout savingOverlay;
    private TextView savingText;
    private FrameLayout flashBtnSlot;
    private FrameLayout switchBtnSlot;
    private FrameLayout shutterBtn;
    private View shutterInner;
    private GradientDrawable shutterInnerBg;
    private LinearLayout topBar;
    private LinearLayout bottomBar;
    private TextView hintText;
    private TextView timerText;
    private TextView subtitle;
    private TextView photoModeBtn;
    private TextView videoModeBtn;
    private LinearLayout modeToggle;

    private HandlerThread bgThread;
    private Handler bgHandler;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private CameraManager manager;
    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private ImageReader imageReader;
    private CameraCharacteristics characteristics;
    private String cameraId;
    private Size previewSize;
    private Size videoSize = new Size(1280, 720);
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

    // Video
    private boolean videoMode = false;
    private boolean recording = false;
    private MediaRecorder recorder;
    private File recordingFile;
    private Surface recordingPreviewSurface;
    private long recordingStart = 0;
    private Handler timerHandler;
    private boolean audioRequested = false;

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
        } catch (Exception e) {
            Log.w(TAG, "No se pudieron leer las cámaras", e);
        }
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
        FrameLayout.LayoutParams bslp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 230));
        bslp.gravity = Gravity.BOTTOM;
        root.addView(bottomShade, bslp);

        // Barra superior
        topBar = Ui.row(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 8));

        FrameLayout closeBtn = glassCircleButton("close", 50, v -> finish());
        closeBtn.setContentDescription("Cerrar cámara");
        topBar.addView(closeBtn);

        LinearLayout titleCol = Ui.column(this);
        titleCol.setGravity(Gravity.CENTER);
        TextView title = Ui.textCenter(this, "Cámara privada", 14.5f, Color.WHITE);
        subtitle = Ui.textCenter(this, "Foto privada · solo en esta app", 10f, 0xCCFFFFFF);
        titleCol.addView(title);
        titleCol.addView(Ui.space(this, 2));
        titleCol.addView(subtitle);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        topBar.addView(titleCol, tclp);

        flashBtnSlot = new FrameLayout(this);
        topBar.addView(flashBtnSlot, Ui.lp(Ui.dp(this, 50), Ui.dp(this, 50)));
        topBar.addView(Ui.space(this, 8));
        switchBtnSlot = new FrameLayout(this);
        topBar.addView(switchBtnSlot, Ui.lp(Ui.dp(this, 50), Ui.dp(this, 50)));

        FrameLayout.LayoutParams tblp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.gravity = Gravity.TOP;
        root.addView(topBar, tblp);

        // Barra inferior: pista, obturador, temporizador y selector Foto/Video
        bottomBar = Ui.column(this);
        bottomBar.setGravity(Gravity.CENTER_HORIZONTAL);
        bottomBar.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 18));

        hintText = Ui.textCenter(this, "Toca el botón para capturar", 11.5f, 0xE6FFFFFF);
        bottomBar.addView(hintText);
        bottomBar.addView(Ui.space(this, 10));

        LinearLayout shutterRow = Ui.row(this);
        shutterRow.setGravity(Gravity.CENTER);
        FrameLayout timerSlot = new FrameLayout(this);
        timerText = Ui.textCenter(this, "00:00", 13f, 0xFFFFFFFF);
        timerText.setVisibility(View.INVISIBLE);
        timerSlot.addView(timerText, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        shutterRow.addView(timerSlot, Ui.lp(Ui.dp(this, 58), Ui.dp(this, 46)));
        shutterRow.addView(Ui.space(this, 14));
        shutterBtn = new FrameLayout(this);
        shutterBtn.setClickable(true);
        shutterBtn.setFocusable(true);
        shutterBtn.setContentDescription("Capturar");
        GradientDrawable sbg = new GradientDrawable();
        sbg.setShape(GradientDrawable.OVAL);
        sbg.setColors(new int[]{0xFFFFFFFF, 0xFFE9F3E4});
        sbg.setStroke(Ui.dp(this, 4), 0xB3FFFFFF);
        shutterBtn.setBackground(sbg);
        shutterBtn.setElevation(Ui.dp(this, 4));
        shutterInner = new View(this);
        shutterInnerBg = new GradientDrawable();
        shutterInner.setBackground(shutterInnerBg);
        shutterInner.setLayoutParams(new FrameLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 54), Gravity.CENTER));
        shutterBtn.addView(shutterInner);
        shutterBtn.setOnClickListener(v -> onShutter());
        shutterRow.addView(shutterBtn, Ui.lp(Ui.dp(this, 84), Ui.dp(this, 84)));
        shutterRow.addView(Ui.space(this, 14));
        // Espacio simétrico al temporizador
        FrameLayout lockSlot = new FrameLayout(this);
        lockSlot.addView(new GlyphView(this, "lock", 16, 0xB3FFFFFF),
                new FrameLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16), Gravity.CENTER));
        shutterRow.addView(lockSlot, Ui.lp(Ui.dp(this, 58), Ui.dp(this, 46)));
        bottomBar.addView(shutterRow, Ui.lpWrap());
        bottomBar.addView(Ui.space(this, 8));

        // Selector Foto / Video
        GlassView toggleWrap = new GlassView(this);
        toggleWrap.setRadius(100);
        toggleWrap.setGlassColors(0x66000000, 0x99000000);
        toggleWrap.setInteractive(false);
        toggleWrap.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        photoModeBtn = modeButton("Foto", v -> setVideoMode(false));
        videoModeBtn = modeButton("Video", v -> setVideoMode(true));
        modeToggle = Ui.row(this);
        modeToggle.setGravity(Gravity.CENTER);
        modeToggle.addView(photoModeBtn);
        modeToggle.addView(Ui.space(this, 4));
        modeToggle.addView(videoModeBtn);
        toggleWrap.addView(modeToggle, Ui.lpWrap());
        bottomBar.addView(toggleWrap, Ui.lpWrap());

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

        // Capa "Guardando…"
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
        savingText = Ui.textCenter(this, "Guardando foto…", 13.5f, Ui.INK);
        scol.addView(savingText);
        saveCard.addView(scol, Ui.lpMatchWrap());
        savingOverlay.addView(saveCard, new FrameLayout.LayoutParams(Ui.dp(this, 310),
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
                    bottom + Ui.dp(this, 14));
            return insets;
        });

        updateFlashButton();
        updateSwitchButton();
        updateModeUi();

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

    private TextView modeButton(String label, View.OnClickListener click) {
        TextView btn = Ui.textCenter(this, label, 13.5f, 0xCCFFFFFF);
        btn.setPadding(Ui.dp(this, 22), Ui.dp(this, 10), Ui.dp(this, 22), Ui.dp(this, 10));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(click);
        return btn;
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
        boolean usable = flashAvailable && !front && !videoMode;
        FrameLayout btn = glassCircleButton("flash", 50, v -> toggleFlash());
        GlyphView gv = (btn.getChildCount() > 0 && btn.getChildAt(0) instanceof GlyphView) ? (GlyphView) btn.getChildAt(0) : null;
        if (gv != null) gv.setTint(usable && flashEnabled ? Ui.NEON_GREEN : (usable ? Color.WHITE : 0x66FFFFFF));
        if (usable && flashEnabled) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColors(new int[]{0xCC0B5A3C, 0x99073B29});
            bg.setStroke(Ui.dp(this, 1.2f), 0xFFA8FF7A);
            btn.setBackground(Ui.ripple(bg, 0x55A8FF7A));
            if (gv != null) gv.setTint(Ui.NEON_GREEN);
        }
        if (!usable) btn.setAlpha(0.45f);
        flashBtnSlot.addView(btn, new FrameLayout.LayoutParams(Ui.dp(this, 50), Ui.dp(this, 50)));
    }

    private void updateSwitchButton() {
        switchBtnSlot.removeAllViews();
        FrameLayout btn = glassCircleButton("flip", 50, v -> switchLens());
        if (!(hasBack && hasFront) || recording || saving) btn.setAlpha(0.4f);
        switchBtnSlot.addView(btn, new FrameLayout.LayoutParams(Ui.dp(this, 50), Ui.dp(this, 50)));
    }

    private void updateModeUi() {
        // Estilo de los botones Foto / Video
        styleModeButton(photoModeBtn, !videoMode);
        styleModeButton(videoModeBtn, videoMode);
        subtitle.setText(videoMode ? "Video privado · solo en esta app" : "Foto privada · solo en esta app");
        float alpha = (recording || saving) ? 0.45f : 1f;
        modeToggle.setAlpha(alpha);
        updateFlashButton();
        updateSwitchButton();
        updateRecordingUi();
    }

    private void styleModeButton(TextView btn, boolean selected) {
        btn.setTextColor(selected ? Ui.NEON : 0xCCFFFFFF);
        if (selected) {
            GradientDrawable g = Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 100, 1.2f, 0x99A8FF7A, this,
                    GradientDrawable.Orientation.TOP_BOTTOM);
            btn.setBackground(Ui.ripple(g, 0x55A8FF7A));
            btn.setElevation(Ui.dp(this, 2));
        } else {
            btn.setBackground(Ui.ripple(Ui.pill(0x00000000, 0, 0, this), 0x33FFFFFF));
            btn.setElevation(0);
        }
    }

    private void updateRecordingUi() {
        if (hintText == null || shutterInnerBg == null) return;
        if (recording) {
            hintText.setText("Grabando · toca para detener");
            timerText.setVisibility(View.VISIBLE);
            shutterInnerBg.setShape(GradientDrawable.RECTANGLE);
            shutterInnerBg.setColor(0xFFE5484D);
            shutterInnerBg.setCornerRadius(Ui.dp(this, 7));
            shutterInner.animate().scaleX(0.62f).scaleY(0.62f).setDuration(150).start();
        } else {
            hintText.setText(videoMode ? "Toca para grabar video" : "Toca el botón para capturar");
            timerText.setVisibility(View.INVISIBLE);
            shutterInnerBg.setShape(GradientDrawable.OVAL);
            shutterInnerBg.setCornerRadius(100);
            shutterInnerBg.setColor(videoMode ? 0xFFE5484D : 0xFF0B5A3C);
            shutterInner.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
        }
    }

    private String formatDuration(long ms) {
        long totalSec = Math.max(0, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60);
    }

    private void startTimer() {
        stopTimer();
        timerHandler = new Handler(Looper.getMainLooper());
        timerHandler.post(new Runnable() {
            @Override public void run() {
                if (!recording) return;
                long elapsed = System.currentTimeMillis() - recordingStart;
                timerText.setText(formatDuration(elapsed));
                if (elapsed >= MAX_VIDEO_MS) {
                    stopRecordingAndSave();
                    return;
                }
                timerHandler.postDelayed(this, 200);
            }
        });
    }

    private void stopTimer() {
        if (timerHandler != null) {
            timerHandler.removeCallbacksAndMessages(null);
            timerHandler = null;
        }
    }

    private void vibrate(int ms) {
        hostVibrate(ms);
    }

    private void hostVibrate(int ms) {
        try {
            if (Prefs.get().haptic()) {
                android.os.Vibrator v = (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null && v.hasVibrator()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(android.os.VibrationEffect.createOneShot(Math.max(1, ms),
                                android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                    } else {
                        v.vibrate(Math.max(1, ms));
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private void setVideoMode(boolean on) {
        if (recording || saving || on == videoMode) return;
        vibrate(8);
        videoMode = on;
        updateModeUi();
        if (videoMode && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                && !audioRequested) {
            audioRequested = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
        }
    }

    private void onShutter() {
        if (saving) return;
        if (videoMode) {
            if (recording) stopRecordingAndSave();
            else startRecording();
        } else {
            takePhoto();
        }
    }

    private void toggleFlash() {
        if (recording || saving) return;
        if (videoMode) {
            toast("El flash no está disponible al grabar video");
            return;
        }
        if (!flashAvailable || lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            toast("El flash no está disponible en esta cámara");
            return;
        }
        if (capturing) return;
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
        if (recording) {
            toast("Detén la grabación antes de cambiar de cámara");
            return;
        }
        vibrate(8);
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
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_PERM) {
            if (granted) {
                if (resumed && surfaceReady) openCamera();
            } else {
                toast("Sin permiso de cámara no puedo tomar fotos ni videos");
                finish();
            }
        } else if (requestCode == REQ_AUDIO) {
            if (!granted) toast("Grabarás video sin sonido (sin permiso de micrófono)");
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
        if (recording) stopRecordingAndSave();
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
            // para que al volver se pida el desbloqueo (salvo que se esté guardando).
            if (!saving) finish();
            else finishWhenSaved = true;
        }
    }

    @Override
    protected void onDestroy() {
        stopTimer();
        closeCamera();
        super.onDestroy();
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

            // Tamaño de grabación de video: hasta 720p
            videoSize = null;
            if (map != null) {
                Size[] vs = map.getOutputSizes(MediaRecorder.class);
                if (vs != null && vs.length > 0) {
                    Size under = null, smallest = null;
                    for (Size s : vs) {
                        int w = Math.max(s.getWidth(), s.getHeight());
                        int h = Math.min(s.getWidth(), s.getHeight());
                        long px = (long) w * h;
                        if (smallest == null || px < (long) Math.max(smallest.getWidth(), smallest.getHeight())
                                * Math.min(smallest.getWidth(), smallest.getHeight())) {
                            smallest = s;
                        }
                        if (w <= 1280 && h <= 720) {
                            if (under == null || px > (long) Math.max(under.getWidth(), under.getHeight())
                                    * Math.min(under.getWidth(), under.getHeight())) {
                                under = s;
                            }
                        }
                    }
                    videoSize = under != null ? under : smallest;
                }
            }
            if (videoSize == null) videoSize = new Size(1280, 720);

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

            // La app está fija en vertical: JPEG_ORIENTATION = orientación del sensor
            Integer so = chosen.get(CameraCharacteristics.SENSOR_ORIENTATION);
            jpegOrientation = so == null ? 90 : so;

            if (imageReader != null) {
                imageReader.close();
                imageReader = null;
            }
            imageReader = ImageReader.newInstance(jpegSize.getWidth(), jpegSize.getHeight(),
                    android.graphics.ImageFormat.JPEG, 2);
            imageReader.setOnImageAvailableListener(this::onJpegAvailable, bgHandler);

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
                    Log.e(TAG, "Error al abrir la cámara: " + error);
                    camera.close();
                    if (cameraDevice == camera) cameraDevice = null;
                    mainHandler.post(() -> toast("No se pudo abrir la cámara (error " + error + ")"));
                }
            }, bgHandler);
        } catch (SecurityException se) {
            toast("Permiso de cámara denegado");
        } catch (CameraAccessException | IllegalArgumentException e) {
            Log.e(TAG, "No se pudo iniciar la cámara", e);
            toast("No se pudo iniciar la cámara en este teléfono");
        } catch (Exception e) {
            Log.e(TAG, "No se pudo iniciar la cámara", e);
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

    /** Crea la sesión de vista previa + ImageReader (fotos). Cierra cualquier sesión anterior. */
    private void createSession() {
        final CameraDevice device = cameraDevice;
        if (device == null || imageReader == null || textureView.getSurfaceTexture() == null) return;
        try {
            if (captureSession != null) {
                try { captureSession.close(); } catch (Exception ignored) {}
                captureSession = null;
            }
            SurfaceTexture texture = textureView.getSurfaceTexture();
            if (texture == null) return;
            Size pv = previewSize == null ? new Size(1280, 720) : previewSize;
            texture.setDefaultBufferSize(pv.getWidth(), pv.getHeight());
            final Surface previewSurface = new Surface(texture);
            List<Surface> surfaces = new ArrayList<>();
            surfaces.add(previewSurface);
            surfaces.add(imageReader.getSurface());
            device.createCaptureSession(surfaces, new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession session) {
                    if (cameraDevice == null) {
                        try { session.close(); } catch (Exception ignored) {}
                        return;
                    }
                    captureSession = session;
                    final int vw = textureView.getWidth();
                    final int vh = textureView.getHeight();
                    mainHandler.post(() -> configureTransform(vw, vh));
                    startPreview();
                }
                @Override public void onConfigureFailed(CameraCaptureSession session) {
                    Log.e(TAG, "No se pudo configurar la sesión de vista previa");
                    mainHandler.post(() -> toast("No se pudo preparar la vista previa"));
                }
            }, bgHandler);
        } catch (CameraAccessException | IllegalStateException e) {
            Log.e(TAG, "createSession falló", e);
            mainHandler.post(() -> toast("No se pudo preparar la cámara"));
        }
    }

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
        } catch (Exception e) {
            Log.w(TAG, "startPreview falló", e);
        }
    }

    // ------------------------------------------------------------------
    // Fotos
    // ------------------------------------------------------------------

    private void takePhoto() {
        if (saving || capturing || recording) return;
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
            vibrate(10);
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
                    if (bgHandler == null) return;
                    bgHandler.postDelayed(() -> {
                        if (capturing && !saving && !recording) {
                            capturing = false;
                            mainHandler.post(() -> toast("La cámara tardó demasiado. Intenta de nuevo."));
                        }
                    }, 4000);
                }
                @Override public void onCaptureFailed(CameraCaptureSession s, CaptureRequest request,
                                                      CaptureFailure failure) {
                    Log.e(TAG, "Captura fallida: reason=" + (failure == null ? -1 : failure.getReason()));
                    capturing = false;
                    mainHandler.post(() -> toast("No se pudo capturar la foto. Intenta de nuevo."));
                }
            }, bgHandler);
        } catch (Exception e) {
            Log.e(TAG, "takePhoto falló", e);
            capturing = false;
            toast("No se pudo capturar la foto. Intenta de nuevo.");
        }
    }

    private void onJpegAvailable(ImageReader reader) {
        Image image = null;
        byte[] bytes;
        try {
            image = reader.acquireLatestImage();
            if (image == null) return;
            if (saving || videoMode || recording) return; // finally lo cierra
            Image.Plane[] planes = image.getPlanes();
            if (planes == null || planes.length == 0) {
                Log.e(TAG, "El JPEG de la cámara no trajo planos");
                failCapture("la cámara no entregó la imagen");
                return;
            }
            ByteBuffer buffer = planes[0].getBuffer();
            bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
        } catch (Throwable t) {
            Log.e(TAG, "No se pudo leer el JPEG de la cámara", t);
            failCapture("no se pudo leer la imagen de la cámara");
            return;
        } finally {
            if (image != null) {
                try { image.close(); } catch (Exception ignored) {}
            }
        }
        if (bytes == null || bytes.length < 100) {
            failCapture("la cámara entregó una imagen vacía");
            return;
        }
        capturing = false;
        saving = true;
        final byte[] jpeg = bytes;
        final boolean mirror = lensFacing == CameraCharacteristics.LENS_FACING_FRONT;
        mainHandler.post(() -> {
            if (savingText != null) savingText.setText("Guardando foto…");
            if (savingOverlay != null) savingOverlay.setVisibility(View.VISIBLE);
        });
        final Context appCtx = getApplicationContext();
        PhotoStore.IO.execute(() -> {
            PhotoStore.SaveResult r = PhotoStore.saveCameraPhoto(appCtx, jpeg, mirror);
            mainHandler.post(() -> onPhotoSaved(r));
        });
    }

    private void failCapture(String reason) {
        Log.e(TAG, "Captura fallida: " + reason);
        mainHandler.post(() -> {
            capturing = false;
            saving = false;
            if (savingOverlay != null) savingOverlay.setVisibility(View.GONE);
            toast("No se pudo guardar la foto: " + reason);
            if (finishWhenSaved) finish();
        });
    }

    private void onPhotoSaved(PhotoStore.SaveResult r) {
        saving = false;
        capturing = false;
        if (savingOverlay != null) savingOverlay.setVisibility(View.GONE);
        if (r != null && r.ok()) {
            toast("Foto guardada en Fotos privadas");
            Intent data = new Intent();
            data.putExtra("media_kind", "photo");
            data.putExtra("photo_file", r.photo.filename);
            setResult(RESULT_OK, data);
            finish();
        } else {
            String msg = (r == null || r.error == null) ? "error inesperado" : r.error;
            Log.e(TAG, "No se pudo guardar la foto: " + msg);
            toast("No se pudo guardar la foto: " + msg);
            if (finishWhenSaved) finish();
        }
    }

    // ------------------------------------------------------------------
    // Videos
    // ------------------------------------------------------------------

    private void startRecording() {
        if (recording || saving) return;
        final CameraDevice device = cameraDevice;
        if (device == null || textureView.getSurfaceTexture() == null) {
            toast("La cámara aún se está preparando");
            return;
        }
        File out = null;
        MediaRecorder rec = null;
        Surface recSurface = null;
        try {
            out = File.createTempFile("vid", ".mp4", getCacheDir());
            rec = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? new MediaRecorder(this) : new MediaRecorder();
            boolean useAudio = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            if (useAudio) {
                rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            }
            rec.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            Size vs = videoSize == null ? new Size(1280, 720) : videoSize;
            rec.setVideoSize(vs.getWidth(), vs.getHeight());
            rec.setVideoFrameRate(30);
            int bitrate = (int) Math.max(2_000_000L, Math.min(12_000_000L, (long) vs.getWidth() * vs.getHeight() * 4L));
            rec.setVideoEncodingBitRate(bitrate);
            rec.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            if (useAudio) {
                rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                rec.setAudioEncodingBitRate(96000);
                rec.setAudioSamplingRate(44100);
                rec.setAudioChannels(1);
            }
            rec.setOutputFile(out.getAbsolutePath());
            rec.setOrientationHint(jpegOrientation);
            rec.prepare();
            recSurface = rec.getSurface();
        } catch (Throwable t) {
            Log.e(TAG, "No se pudo preparar la grabación", t);
            try { if (rec != null) rec.release(); } catch (Exception ignored) {}
            if (out != null) out.delete();
            toast("No se pudo iniciar la grabación en este teléfono");
            return;
        }
        try {
            SurfaceTexture texture = textureView.getSurfaceTexture();
            Size pv = previewSize == null ? new Size(1280, 720) : previewSize;
            texture.setDefaultBufferSize(pv.getWidth(), pv.getHeight());
            final Surface previewSurface = new Surface(texture);
            final MediaRecorder finalRec = rec;
            final File finalOut = out;
            final Surface finalRecSurface = recSurface;
            if (captureSession != null) {
                try { captureSession.stopRepeating(); } catch (Exception ignored) {}
                try { captureSession.abortCaptures(); } catch (Exception ignored) {}
                try { captureSession.close(); } catch (Exception ignored) {}
                captureSession = null;
            }
            vibrate(12);
            final List<Surface> surfaces = new ArrayList<>();
            surfaces.add(previewSurface);
            surfaces.add(finalRecSurface);
            device.createCaptureSession(surfaces, new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession session) {
                    if (cameraDevice == null) {
                        releaseRecorder(finalRec, finalOut, finalRecSurface, previewSurface);
                        return;
                    }
                    captureSession = session;
                    try {
                        final int vw = textureView.getWidth(), vh = textureView.getHeight();
                        mainHandler.post(() -> configureTransform(vw, vh));
                        finalRec.start();
                        recordingStart = System.currentTimeMillis();
                        CaptureRequest.Builder b = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                        b.addTarget(previewSurface);
                        b.addTarget(finalRecSurface);
                        b.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                        b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
                        b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                        b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
                        session.setRepeatingRequest(b.build(), null, bgHandler);
                        mainHandler.post(() -> onRecordingStarted(finalRec, finalOut, previewSurface));
                    } catch (Throwable t) {
                        Log.e(TAG, "No se pudo iniciar la grabación", t);
                        try { finalRec.reset(); } catch (Exception ignored) {}
                        releaseRecorder(finalRec, finalOut, finalRecSurface, previewSurface);
                        mainHandler.post(() -> {
                            toast("No se pudo iniciar la grabación");
                            if (resumed && cameraDevice != null) createSession();
                        });
                    }
                }
                @Override public void onConfigureFailed(CameraCaptureSession session) {
                    Log.e(TAG, "No se pudo configurar la sesión de grabación");
                    releaseRecorder(finalRec, finalOut, finalRecSurface, previewSurface);
                    mainHandler.post(() -> {
                        toast("No se pudo preparar la grabación");
                        if (resumed && cameraDevice != null) createSession();
                    });
                }
            }, bgHandler);
        } catch (Throwable t) {
            Log.e(TAG, "createCaptureSession para video falló", t);
            releaseRecorder(rec, out, recSurface, null);
            toast("No se pudo iniciar la grabación");
        }
    }

    private void releaseRecorder(MediaRecorder rec, File out, Surface recSurface, Surface previewSurface) {
        if (rec != null) {
            try { rec.reset(); } catch (Exception ignored) {}
            try { rec.release(); } catch (Exception ignored) {}
        }
        if (recSurface != null) {
            try { recSurface.release(); } catch (Exception ignored) {}
        }
        if (previewSurface != null) {
            try { previewSurface.release(); } catch (Exception ignored) {}
        }
        if (out != null) out.delete();
    }

    private void onRecordingStarted(MediaRecorder rec, File out, Surface previewSurface) {
        if (isFinishing() || !resumed) {
            try { rec.stop(); } catch (Exception ignored) {}
            releaseRecorder(rec, out, null, previewSurface);
            return;
        }
        recorder = rec;
        recordingFile = out;
        recordingPreviewSurface = previewSurface;
        recording = true;
        startTimer();
        updateModeUi();
        updateSwitchButton();
        vibrate(16);
    }

    private void stopRecordingAndSave() {
        if (!recording && recorder == null) return;
        recording = false;
        stopTimer();
        long duration = Math.max(0, System.currentTimeMillis() - recordingStart);
        MediaRecorder rec = recorder;
        recorder = null;
        File f = recordingFile;
        recordingFile = null;
        Surface ps = recordingPreviewSurface;
        recordingPreviewSurface = null;
        try { if (captureSession != null) captureSession.stopRepeating(); } catch (Exception ignored) {}
        boolean ok = false;
        if (rec != null) {
            try {
                rec.stop();
                ok = true;
            } catch (Throwable t) {
                Log.e(TAG, "MediaRecorder.stop falló", t);
            }
            try { rec.reset(); } catch (Exception ignored) {}
            try { rec.release(); } catch (Exception ignored) {}
        }
        if (ps != null) {
            try { ps.release(); } catch (Exception ignored) {}
        }
        vibrate(12);
        if (!ok || f == null || !f.exists() || f.length() < 1024) {
            if (f != null) f.delete();
            toast("El video quedó demasiado corto; intenta de nuevo");
            updateModeUi();
            if (resumed && cameraDevice != null) createSession();
            return;
        }
        beginSaveVideo(f, duration);
    }

    private void beginSaveVideo(final File f, final long duration) {
        saving = true;
        capturing = false;
        if (savingText != null) savingText.setText("Guardando video…");
        if (savingOverlay != null) savingOverlay.setVisibility(View.VISIBLE);
        updateModeUi();
        final Context appCtx = getApplicationContext();
        PhotoStore.IO.execute(() -> {
            PhotoStore.SaveResult r = PhotoStore.saveVideoFile(appCtx, f, duration, "video");
            f.delete();
            mainHandler.post(() -> onVideoSaved(r));
        });
    }

    private void onVideoSaved(PhotoStore.SaveResult r) {
        saving = false;
        if (savingOverlay != null) savingOverlay.setVisibility(View.GONE);
        updateModeUi();
        if (r != null && r.ok()) {
            toast("Video guardado en Fotos privadas");
            Intent data = new Intent();
            data.putExtra("media_kind", "video");
            data.putExtra("photo_file", r.photo.filename);
            setResult(RESULT_OK, data);
            finish();
        } else {
            String msg = (r == null || r.error == null) ? "error inesperado" : r.error;
            Log.e(TAG, "No se pudo guardar el video: " + msg);
            toast("No se pudo guardar el video: " + msg);
            if (finishWhenSaved) {
                finish();
                return;
            }
            if (resumed && cameraDevice != null && surfaceReady) createSession();
        }
    }

    private void closeCamera() {
        capturing = false;
        recording = false;
        stopTimer();
        if (recorder != null) {
            try { recorder.reset(); } catch (Exception ignored) {}
            try { recorder.release(); } catch (Exception ignored) {}
            recorder = null;
        }
        if (recordingFile != null) {
            try { recordingFile.delete(); } catch (Exception ignored) {}
            recordingFile = null;
        }
        if (recordingPreviewSurface != null) {
            try { recordingPreviewSurface.release(); } catch (Exception ignored) {}
            recordingPreviewSurface = null;
        }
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
        if (savingOverlay != null && !saving) savingOverlay.setVisibility(View.GONE);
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
            path.moveTo(left, top + corner); path.lineTo(left, top); path.lineTo(left + corner, top);
            path.moveTo(right - corner, top); path.lineTo(right, top); path.lineTo(right, top + corner);
            path.moveTo(right, bottom - corner); path.lineTo(right, bottom); path.lineTo(right - corner, bottom);
            path.moveTo(left + corner, bottom); path.lineTo(left, bottom); path.lineTo(left, bottom - corner);
            canvas.drawPath(path, framePaint);
            canvas.restoreToCount(save);
        }
    }
}
