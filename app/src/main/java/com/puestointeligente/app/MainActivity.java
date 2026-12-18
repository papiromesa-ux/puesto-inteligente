package com.puestointeligente.app;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.app.RecoverableSecurityException;
import android.content.ClipData;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import com.puestointeligente.app.Models.Order;
import com.puestointeligente.app.Models.OrderItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Actividad principal: navegación de vidrio, candado, hojas de pedido y cobro. */
public class MainActivity extends Activity {
    private static final String TAG = "MainActivity";
    private static final int REQ_PERM_CAMERA = 201;
    private static final int REQ_PERM_MIC = 202;
    private static final int REQ_PERM_STORAGE = 203;
    private static final int REQ_CAMERA_ACT = 301;
    private static final int REQ_PICK_MEDIA = 302;
    private static final int REQ_DELETE_MEDIA = 303;
    private static final int REQ_CONFIRM_CREDENTIAL = 304;

    private static final String[] TABS = {"home", "orders", "photos", "assistant", "settings"};
    private static final String[] TAB_LABELS = {"Pedido", "Pedidos", "Fotos", "Asistente", "Ajustes"};
    private static final String[] TAB_ICONS = {"bag", "receipt", "camera", "sparkles", "gear"};

    private Prefs prefs;
    private Store store;

    private FrameLayout root;
    private FrameLayout screenContainer;
    private LinearLayout navBar;
    private LinearLayout[] navItems;
    private GlyphView[] navIcons;
    private TextView[] navLabels;
    private String currentTab = "home";

    private HomeScreen home;
    private OrdersScreen orders;
    private PhotosScreen photos;
    private AssistantScreen assistant;
    private SettingsScreen settings;
    private CatalogScreen catalog;
    private CalculatorScreen calculator;

    private Runnable pendingMicCallback;
    private boolean launchingCamera = false;
    private boolean pendingLock = false;
    private boolean locked = false;
    /** true mientras la capa de bloqueo es solo para entrar a Fotos (no bloquea toda la app). */
    private boolean photosGate = false;
    /** true cuando el usuario ya desbloqueó para ver Fotos; se reinicia al salir de Fotos. */
    private boolean photosUnlocked = false;
    private boolean biometricPromptShowing = false;
    private boolean suppressDevicePrompt = false;
    private boolean launchingDeviceCredential = false;
    private boolean credentialEnabling = false;
    private CancellationSignal unlockSignal;
    private LockOverlay lockOverlay;
    private List<Uri> pendingDeleteUris;
    private boolean edgeInsetsKnown = false;
    private int insetTop = 0;
    private int insetBottom = 0;
    private int imeBottom = 0;

    // ------------------------------------------------------------------
    // Ciclo de vida
    // ------------------------------------------------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = Prefs.get();
        store = Store.get();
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
        buildUi();
        setContentView(root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insetTop = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).top;
                insetBottom = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).bottom;
                imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
                edgeInsetsKnown = true;
                updateEdgeLayout();
                return WindowInsets.CONSUMED;
            }
            return insets;
        });
        navigate("home");
        if (prefs.lockEnabled()) showLockOverlay();
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG_DEEP);

        LiquidBackgroundView liquid = new LiquidBackgroundView(this);
        root.addView(liquid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        screenContainer = new FrameLayout(this);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        slp.bottomMargin = Ui.dp(this, 82);
        root.addView(screenContainer, slp);

        GlassView navGlass = new GlassView(this);
        navGlass.setRadius(30);
        navGlass.setGlassColors(0xF7FBFFF6, 0xE6D5F5DF);
        navGlass.setInteractive(false);
        navGlass.setPadding(Ui.dp(this, 4), Ui.dp(this, 5), Ui.dp(this, 4), Ui.dp(this, 5));
        navItems = new LinearLayout[TABS.length];
        navIcons = new GlyphView[TABS.length];
        navLabels = new TextView[TABS.length];
        LinearLayout navRow = Ui.row(this);
        for (int i = 0; i < TABS.length; i++) {
            final String tab = TABS[i];
            LinearLayout item = Ui.column(this);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(Ui.dp(this, 3), Ui.dp(this, 6), Ui.dp(this, 3), Ui.dp(this, 6));
            item.setClickable(true);
            item.setFocusable(true);
            GlyphView icon = new GlyphView(this, TAB_ICONS[i], 24, Ui.INK);
            item.addView(icon);
            item.addView(Ui.space(this, 3));
            TextView label = Ui.textCenter(this, TAB_LABELS[i], 9.2f, Ui.INK);
            label.setSingleLine(true);
            label.setMaxLines(1);
            // Se ajusta solo entre 8 y 12 sp para que «Asistente» y las demás quepan en teléfonos angostos.
            label.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, TypedValue.COMPLEX_UNIT_SP);
            item.addView(label, Ui.lpMatchWrap());
            item.setOnClickListener(v -> {
                vibrate(8);
                navigate(tab);
            });
            navItems[i] = item;
            navIcons[i] = icon;
            navLabels[i] = label;
            navRow.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        navGlass.addView(navRow, Ui.lpMatchWrap());
        navBar = navRow; // referencia para visibilidad la guarda navGlassHolder
        navGlassHolder = navGlass;
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.gravity = Gravity.BOTTOM;
        nlp.leftMargin = Ui.dp(this, 12);
        nlp.rightMargin = Ui.dp(this, 12);
        nlp.bottomMargin = Ui.dp(this, 8);
        root.addView(navGlass, nlp);
    }

    private GlassView navGlassHolder;

    private void updateNavSelection() {
        String selected = "catalog".equals(currentTab) ? "settings"
                : "calculator".equals(currentTab) ? "home" : currentTab;
        for (int i = 0; i < TABS.length; i++) {
            boolean on = TABS[i].equals(selected);
            GradientDrawable g;
            if (on) {
                g = Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 100, 1, 0x99A8FF7A, this,
                        GradientDrawable.Orientation.TOP_BOTTOM);
            } else {
                g = Ui.pill(0x00000000, 0, 0, this);
            }
            navItems[i].setBackground(Ui.ripple(g, on ? 0x55A8FF7A : 0x2206150F));
            navIcons[i].setTint(on ? Ui.NEON : Ui.INK);
            navLabels[i].setTextColor(on ? Ui.NEON : Ui.INK);
        }
    }

    private void updateEdgeLayout() {
        if (navGlassHolder == null || screenContainer == null) return;
        FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) screenContainer.getLayoutParams();
        FrameLayout.LayoutParams nlp = (FrameLayout.LayoutParams) navGlassHolder.getLayoutParams();
        boolean isCatalog = "catalog".equals(currentTab);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && edgeInsetsKnown) {
            boolean keyboard = imeBottom > Ui.dp(this, 40);
            slp.topMargin = insetTop;
            slp.bottomMargin = keyboard ? imeBottom : (isCatalog ? insetBottom : insetBottom + Ui.dp(this, 82));
            screenContainer.setLayoutParams(slp);
            nlp.bottomMargin = Math.max(insetBottom, imeBottom) + Ui.dp(this, 8);
            nlp.leftMargin = Ui.dp(this, 12);
            nlp.rightMargin = Ui.dp(this, 12);
            navGlassHolder.setLayoutParams(nlp);
            navGlassHolder.setVisibility(!keyboard && !isCatalog ? View.VISIBLE : View.GONE);
        } else {
            slp.topMargin = 0;
            slp.bottomMargin = isCatalog ? 0 : Ui.dp(this, 82);
            screenContainer.setLayoutParams(slp);
            nlp.bottomMargin = Ui.dp(this, 8);
            navGlassHolder.setLayoutParams(nlp);
            navGlassHolder.setVisibility(isCatalog ? View.GONE : View.VISIBLE);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (assistant != null) assistant.onHostStop();
        if (!launchingCamera && prefs.lockEnabled() && prefs.lockOnLeave() && !locked) {
            pendingLock = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingLock && prefs.lockEnabled() && prefs.lockOnLeave() && !locked) {
            pendingLock = false;
            showLockOverlay();
            return;
        }
        // Si el diálogo del sistema se canceló al salir y volver, se ofrece otra vez.
        if (locked && lockOverlay != null && lockOverlay.isSystemMode() && systemUnlockActive()
                && !biometricPromptShowing && !suppressDevicePrompt && !launchingDeviceCredential) {
            root.postDelayed(this::promptDeviceUnlock, 320);
        }
    }

    @Override
    protected void onDestroy() {
        Ui.dismissAllDialogs();
        if (assistant != null) assistant.shutdown();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (locked) {
            if (photosGate) cancelPhotosGate();
            return;
        }
        if ("catalog".equals(currentTab)) {
            navigate("settings");
            return;
        }
        if (!"home".equals(currentTab)) {
            navigate("home");
            return;
        }
        super.onBackPressed();
    }

    // ------------------------------------------------------------------
    // Navegación y refresco
    // ------------------------------------------------------------------

    public void navigate(String dest) {
        if (dest == null) dest = "home";
        // Fotos privadas: si el candado está activo, pide desbloqueo del teléfono antes de mostrar nada.
        if ("photos".equals(dest) && !"photos".equals(currentTab) && prefs.lockEnabled() && !photosUnlocked) {
            requestPhotosGate();
            return;
        }
        navigateInternal(dest);
    }

    private void requestPhotosGate() {
        if (locked || isFinishing()) return;
        if (assistant != null) assistant.cancelListening();
        photosGate = true;
        showLockOverlay();
    }

    private void cancelPhotosGate() {
        photosGate = false;
        hideLockOverlay();
    }

    /** Se llama al desbloquear (huella, rostro, credencial del teléfono o PIN). */
    private void onLockUnlocked() {
        boolean gate = photosGate;
        photosGate = false;
        hideLockOverlay();
        if (gate) {
            photosUnlocked = true;
            navigateInternal("photos");
        }
    }

    private void navigateInternal(String dest) {
        if (assistant != null && "assistant".equals(currentTab) && !"assistant".equals(dest)) {
            assistant.cancelListening();
        }
        View v;
        switch (dest) {
            case "catalog":
                currentTab = "catalog";
                if (catalog == null) catalog = new CatalogScreen(this);
                else catalog.refresh();
                v = catalog.view();
                break;
            case "orders":
                currentTab = "orders";
                if (orders == null) orders = new OrdersScreen(this);
                else orders.refresh();
                v = orders.view();
                break;
            case "photos":
                currentTab = "photos";
                if (photos == null) photos = new PhotosScreen(this);
                else photos.refresh();
                v = photos.view();
                break;
            case "assistant":
                currentTab = "assistant";
                if (assistant == null) assistant = new AssistantScreen(this);
                else assistant.refresh();
                v = assistant.view();
                break;
            case "settings":
                currentTab = "settings";
                if (settings == null) settings = new SettingsScreen(this);
                else settings.refresh();
                v = settings.view();
                break;
            case "calculator":
                currentTab = "calculator";
                if (calculator == null) calculator = new CalculatorScreen(this);
                else calculator.refresh();
                v = calculator.view();
                break;
            default:
                currentTab = "home";
                if (home == null) home = new HomeScreen(this);
                else home.refresh();
                v = home.view();
                break;
        }
        if (!"photos".equals(dest)) photosUnlocked = false;
        hideKeyboardRoot();
        screenContainer.removeAllViews();
        screenContainer.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        updateNavSelection();
        updateEdgeLayout();
    }

    public void refreshAll() {
        onBrainDataChanged();
        if (assistant != null && "assistant".equals(currentTab)) assistant.refresh();
    }

    /** Refresca las pantallas de datos sin tocar el chat (para no perder respuestas en curso). */
    public void onBrainDataChanged() {
        if (home != null) home.refresh();
        if (orders != null) orders.refresh();
        if (photos != null) photos.refresh();
        if (settings != null) settings.refresh();
        if (catalog != null) catalog.refresh();
        if (calculator != null) calculator.refresh();
    }

    public void onChatCleared() {
        if (assistant != null) assistant.refresh();
    }

    public void openVoiceAssistant() {
        navigate("assistant");
        if (assistant != null) assistant.startVoiceShortcut();
    }

    // ------------------------------------------------------------------
    // Candado
    // ------------------------------------------------------------------

    public void lockNow() {
        if (!prefs.lockEnabled()) {
            toast("Activa el candado en Ajustes → Candado y privacidad");
            navigate("settings");
            return;
        }
        if (assistant != null) assistant.cancelListening();
        photosGate = false;
        photosUnlocked = false;
        showLockOverlay();
    }

    private void showLockOverlay() {
        if (locked || isFinishing()) return;
        locked = true;
        biometricPromptShowing = false;
        launchingDeviceCredential = false;
        suppressDevicePrompt = false;
        hiddenKeyboard();
        Ui.dismissAllDialogs();
        final boolean gate = photosGate;
        final boolean systemFirst = systemUnlockActive();
        lockOverlay = new LockOverlay(this, systemFirst, gate, new LockOverlay.Listener() {
            @Override public void onUnlocked() {
                onLockUnlocked();
            }
            @Override public void onUseSystemUnlock() {
                suppressDevicePrompt = false;
                promptDeviceUnlock();
            }
            @Override public void onCancelled() {
                cancelPhotosGate();
            }
        });
        root.addView(lockOverlay.view(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        if (systemFirst) {
            lockOverlay.reset();
            root.postDelayed(this::promptDeviceUnlock, 380);
        } else {
            lockOverlay.resetAndFocus();
        }
    }

    private void hideLockOverlay() {
        locked = false;
        pendingLock = false;
        photosGate = false;
        biometricPromptShowing = false;
        launchingDeviceCredential = false;
        suppressDevicePrompt = false;
        if (unlockSignal != null) {
            try { unlockSignal.cancel(); } catch (Exception ignored) {}
            unlockSignal = null;
        }
        App.cameraBackgrounded = false;
        if (lockOverlay != null) {
            try { root.removeView(lockOverlay.view()); } catch (Exception ignored) {}
            lockOverlay = null;
        }
        if (assistant != null) assistant.cancelListening();
        hiddenKeyboard();
    }

    public void openPinSetup() {
        final boolean changing = prefs.lockEnabled();
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.column(this);
        col.addView(Ui.text(this, changing ? "Cambiar PIN de la app" : "Activar candado", 18f, Ui.INK));
        col.addView(Ui.space(this, 6));
        TextView desc = Ui.text(this, "Crea un PIN de respaldo de 4 a 8 números. Lo normal será que desbloquees con la huella, "
                + "el rostro o el PIN/patrón de tu teléfono; este PIN sirve si ese bloqueo no está disponible. "
                + "Al guardarlo te mostraremos un código de recuperación.", 10.5f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.12f);
        col.addView(desc);
        col.addView(Ui.space(this, 12));

        col.addView(dialogLabel("PIN nuevo"));
        col.addView(Ui.space(this, 5));
        EditText pin1 = Ui.edit(this, "4 a 8 números", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin1.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        col.addView(pin1, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 10));

        col.addView(dialogLabel("Confirmar PIN"));
        col.addView(Ui.space(this, 5));
        EditText pin2 = Ui.edit(this, "Repite el PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin2.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        col.addView(pin2, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 12));

        col.addView(Ui.divider(this));
        col.addView(Ui.space(this, 12));
        LinearLayout btns = Ui.row(this);
        TextView cancel = Ui.lightButton(this, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView save = Ui.darkButton(this, changing ? "Guardar PIN" : "Activar candado", v -> {});
        btns.addView(save);
        col.addView(btns, Ui.lpMatchWrap());
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(sv, Ui.lpMatchWrap());

        final Dialog dlg = Ui.sheet(this, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        save.setOnClickListener(v -> {
            String p1 = Ui.str(pin1);
            String p2 = Ui.str(pin2);
            if (!LockUtil.validPin(p1)) {
                toast("El PIN debe tener de 4 a 8 números");
                return;
            }
            if (!p1.equals(p2)) {
                toast("Los dos PIN no coinciden");
                return;
            }
            hiddenKeyboard();
            String salt = LockUtil.newSaltHex();
            prefs.setPin(LockUtil.hashPin(p1, salt), salt, p1.length());
            String code = LockUtil.newRecoveryCode();
            String recSalt = LockUtil.newSaltHex();
            prefs.setRecovery(LockUtil.hashRecovery(code, recSalt), recSalt);
            dlg.dismiss();
            vibrate(20);
            toast(changing ? "PIN actualizado" : "Candado activado");
            showRecoveryCodeDialog(code, changing);
            refreshAll();
        });
        dlg.show();
    }

    public void disableLockWithConfirm() {
        confirm("¿Quitar candado?", "El PIN de la app y el desbloqueo con el teléfono se desactivarán. Cualquiera que tenga tu teléfono podrá abrir la app.", "Quitar candado", true, () -> {
            prefs.clearPin();
            if (locked) hideLockOverlay();
            vibrate(18);
            toast("Candado desactivado");
            refreshAll();
        });
    }

    public void resetRecoveryCode() {
        if (!prefs.lockEnabled()) {
            toast("Primero crea tu PIN");
            return;
        }
        confirm("¿Regenerar código de recuperación?", "El código anterior dejará de funcionar. Te mostraremos uno nuevo; guárdalo en un lugar seguro.", "Regenerar código", false, () -> {
            String code = LockUtil.newRecoveryCode();
            String salt = LockUtil.newSaltHex();
            prefs.setRecovery(LockUtil.hashRecovery(code, salt), salt);
            vibrate(14);
            showRecoveryCodeDialog(code, true);
        });
    }

    private void showRecoveryCodeDialog(String code, boolean changed) {
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        LinearLayout col = Ui.column(this);
        col.addView(Ui.text(this, changed ? "Tu nuevo código de recuperación" : "Guarda tu código de recuperación", 18f, Ui.INK));
        col.addView(Ui.space(this, 8));
        TextView desc = Ui.text(this, "Con este código puedes crear un PIN nuevo si olvidas el tuyo. Si lo usas, se generará otro código. "
                + "No lo compartas y guárdalo fuera de la app.", 10.5f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.12f);
        col.addView(desc);
        col.addView(Ui.space(this, 12));
        TextView codeView = Ui.textCenter(this, code, 24f, Ui.INK);
        codeView.setLetterSpacing(0.12f);
        codeView.setPadding(Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(this, 18));
        g.setColor(0xFFD9FFAF);
        g.setStroke(Ui.dp(this, 1.2f), 0x880B5A3C);
        codeView.setBackground(g);
        codeView.setTextIsSelectable(true);
        col.addView(codeView, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 14));
        TextView ok = Ui.darkButton(this, "Entendido, ya lo guardé", v -> {});
        col.addView(ok, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(this, card, true);
        dlg.setCanceledOnTouchOutside(false);
        ok.setOnClickListener(v -> dlg.dismiss());
        dlg.show();
    }

    /** El teléfono tiene huella/rostro o PIN/patrón/contraseña configurado. */
    public boolean hasDeviceLock() {
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isDeviceSecure();
        } catch (Exception e) {
            return false;
        }
    }

    /** El desbloqueo principal es el del teléfono (huella, rostro o credencial del dispositivo). */
    public boolean systemUnlockActive() {
        return prefs.lockEnabled() && prefs.systemUnlock()
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasDeviceLock();
    }

    /** Activa o desactiva el uso del bloqueo del propio teléfono como forma principal de desbloqueo. */
    public void toggleSystemUnlock() {
        if (!prefs.lockEnabled()) {
            toast("Primero crea tu PIN de respaldo");
            openPinSetup();
            return;
        }
        if (prefs.systemUnlock()) {
            prefs.setSystemUnlock(false);
            vibrate(10);
            toast("Bloqueo del teléfono desactivado; usarás el PIN de la app");
            if (settings != null) settings.refresh();
            if (locked && lockOverlay != null) lockOverlay.showPinMode(true, null);
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            toast("El bloqueo del teléfono necesita Android 9 o superior");
            return;
        }
        if (!hasDeviceLock()) {
            toast("Configura huella, rostro o PIN/patrón en los ajustes de tu teléfono");
            return;
        }
        promptDeviceUnlock(true);
    }

    private void promptDeviceUnlock() {
        promptDeviceUnlock(false);
    }

    /**
     * Abre el diálogo del sistema (huella, rostro o PIN/patrón/contraseña del teléfono).
     * enabling=true: se usa desde Ajustes para confirmar y activar el bloqueo del teléfono.
     */
    private void promptDeviceUnlock(final boolean enabling) {
        if (!enabling && (!locked || lockOverlay == null)) return;
        if (enabling && (locked || isFinishing())) return;
        if (biometricPromptShowing || launchingDeviceCredential) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !hasDeviceLock()) {
            if (enabling) {
                toast("Configura huella, rostro o PIN/patrón en los ajustes de tu teléfono");
            } else if (locked && lockOverlay != null) {
                if (lockOverlay.isSystemMode()) {
                    lockOverlay.setInfo("Tu teléfono no tiene bloqueo de pantalla; usa el PIN de la app.");
                } else {
                    lockOverlay.showPinMode(true, null);
                }
            }
            return;
        }
        suppressDevicePrompt = false;
        try {
            final CancellationSignal signal = new CancellationSignal();
            BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
                    .setTitle(enabling ? "Activar bloqueo del teléfono"
                            : photosGate ? "Desbloquear Fotos privadas" : "Desbloquear " + prefs.appName())
                    .setSubtitle(enabling ? "Confirma tu identidad para usar el bloqueo de tu teléfono"
                            : photosGate ? "Usa tu huella, rostro o el PIN/patrón de tu teléfono para ver tus fotos"
                            : "Usa tu huella, rostro o el PIN/patrón de tu teléfono");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
                        | android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                b.setDeviceCredentialAllowed(true);
            } else {
                // Android 9: la huella/rostro del sistema y el PIN/patrón del teléfono van en dos pasos.
                b.setNegativeButton("Usar PIN del teléfono", getMainExecutor(), (dialog, which) -> {
                    suppressDevicePrompt = true;
                    try { signal.cancel(); } catch (Exception ignored) {}
                    launchCredentialConfirm(enabling);
                });
            }
            unlockSignal = signal;
            biometricPromptShowing = true;
            b.build().authenticate(signal, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    biometricPromptShowing = false;
                    unlockSignal = null;
                    suppressDevicePrompt = false;
                    if (enabling) {
                        prefs.setSystemUnlock(true);
                        vibrate(18);
                        toast("Bloqueo del teléfono activado");
                        if (settings != null) settings.refresh();
                    } else {
                        vibrate(14);
                        onLockUnlocked();
                    }
                }

                @Override
                public void onAuthenticationError(int errorCode, CharSequence errString) {
                    biometricPromptShowing = false;
                    unlockSignal = null;
                    if (launchingDeviceCredential) return; // sigue en la pantalla de PIN/patrón del teléfono
                    boolean cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                            || errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                            || errorCode == 13
                            || errorCode == 4;
                    if (enabling) {
                        if (!cancelled) toast("No se pudo activar el bloqueo del teléfono");
                        if (settings != null) settings.refresh();
                        return;
                    }
                    suppressDevicePrompt = true;
                    if (locked && lockOverlay != null && lockOverlay.isSystemMode()) {
                        lockOverlay.setInfo(cancelled
                                ? "Puedes intentar de nuevo o usar el PIN de la app."
                                : "No se pudo verificar con el teléfono. Inténtalo de nuevo o usa el PIN de la app.");
                    }
                }

                @Override
                public void onAuthenticationFailed() {
                    if (!enabling && locked && lockOverlay != null) {
                        lockOverlay.setInfo("No te reconocí. Inténtalo de nuevo o usa el PIN de la app.");
                    }
                }
            });
        } catch (Throwable e) {
            biometricPromptShowing = false;
            unlockSignal = null;
            Log.e(TAG, "No se pudo abrir el desbloqueo del sistema", e);
            if (enabling) {
                toast("No se pudo abrir el bloqueo del teléfono en este dispositivo");
            } else if (locked && lockOverlay != null) {
                lockOverlay.showPinMode(true, "Usa tu PIN de respaldo para desbloquear");
            }
        }
    }

    /** Android 9: pantalla del sistema para PIN, patrón o contraseña del teléfono. */
    @SuppressWarnings("deprecation")
    private Intent credentialIntent(boolean enabling) {
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (km == null) return null;
            return km.createConfirmDeviceCredentialIntent(
                    enabling ? "Activar bloqueo del teléfono"
                            : photosGate ? "Desbloquear Fotos privadas" : "Desbloquear " + prefs.appName(),
                    enabling ? "Confirma el bloqueo de tu teléfono"
                            : photosGate ? "Usa tu PIN, patrón o contraseña del teléfono para ver tus fotos"
                            : "Usa tu PIN, patrón o contraseña del teléfono");
        } catch (Exception e) {
            return null;
        }
    }

    private void launchCredentialConfirm(final boolean enabling) {
        credentialEnabling = enabling;
        Intent i = credentialIntent(enabling);
        if (i == null) {
            launchingDeviceCredential = false;
            biometricPromptShowing = false;
            unlockSignal = null;
            suppressDevicePrompt = true;
            if (enabling) {
                toast("No se pudo abrir el bloqueo del teléfono");
                if (settings != null) settings.refresh();
            } else if (locked && lockOverlay != null) {
                lockOverlay.setInfo("Puedes intentar de nuevo o usar el PIN de la app.");
            }
            return;
        }
        launchingDeviceCredential = true;
        suppressDevicePrompt = true;
        try {
            startActivityForResult(i, REQ_CONFIRM_CREDENTIAL);
        } catch (Exception e) {
            launchingDeviceCredential = false;
            Log.e(TAG, "No se pudo abrir la confirmación del bloqueo del teléfono", e);
            if (enabling) toast("No se pudo abrir el bloqueo del teléfono");
            else if (locked && lockOverlay != null) {
                lockOverlay.setInfo("Puedes intentar de nuevo o usar el PIN de la app.");
            }
        }
    }

    // ------------------------------------------------------------------
    // Cámara y micrófono
    // ------------------------------------------------------------------

    public void openCamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_PERM_CAMERA);
            return;
        }
        launchCamera();
    }

    private void launchCamera() {
        launchingCamera = true;
        App.cameraBackgrounded = false;
        try {
            startActivityForResult(new Intent(this, CameraActivity.class), REQ_CAMERA_ACT);
        } catch (Exception e) {
            launchingCamera = false;
            toast("No se pudo abrir la cámara");
        }
    }

    /** Abre el selector del teléfono para importar fotos y videos a la carpeta privada de la app. */
    public void pickMedia() {
        if (locked) return;
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            launchingCamera = true;
            startActivityForResult(Intent.createChooser(i, "Elige fotos o videos"), REQ_PICK_MEDIA);
        } catch (Exception e) {
            launchingCamera = false;
            Log.e(TAG, "No se pudo abrir el selector de medios", e);
            toast("No se pudo abrir la galería de tu teléfono");
        }
    }

    /** Pide borrar de la galería del teléfono los originales ya importados. */
    public void deleteOriginals(List<Uri> rawUris) {
        if (rawUris == null || rawUris.isEmpty()) return;
        List<Uri> mediaOnly = new ArrayList<>();
        List<Uri> candidates = new ArrayList<>();
        for (Uri raw : rawUris) {
            if (raw == null) continue;
            Uri n = toMediaStoreUri(raw);
            if (n != null) {
                if (!mediaOnly.contains(n)) mediaOnly.add(n);
                if (!candidates.contains(n)) candidates.add(n);
            }
            if ("content".equals(raw.getScheme()) && !candidates.contains(raw)) candidates.add(raw);
        }
        if (candidates.isEmpty()) {
            toast("No pude ubicar los originales en la galería del teléfono");
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            PendingIntent pi = null;
            try {
                pi = MediaStore.createDeleteRequest(getContentResolver(), mediaOnly.isEmpty() ? candidates : mediaOnly);
            } catch (Throwable t) {
                Log.e(TAG, "createDeleteRequest falló; se intenta borrar directo", t);
            }
            if (pi != null) {
                try {
                    pendingDeleteUris = candidates;
                    launchingCamera = true;
                    startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE_MEDIA, null, 0, 0, 0);
                    return;
                } catch (Throwable t) {
                    launchingCamera = false;
                    Log.e(TAG, "No se pudo abrir la confirmación de borrado", t);
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            deleteQueueApi29(new ArrayList<>(candidates));
            return;
        }
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingDeleteUris = candidates;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM_STORAGE);
            return;
        }
        deleteLegacyDirect(candidates);
    }

    private void deleteLegacyDirect(List<Uri> uris) {
        int ok = 0;
        for (Uri u : uris) {
            try {
                if (getContentResolver().delete(u, null, null) > 0) ok++;
            } catch (Exception e) {
                Log.w(TAG, "No se pudo borrar el original " + u, e);
            }
        }
        toast(ok > 0 ? "Originales borrados de la galería" : "No se pudieron borrar los originales");
    }

    /**
     * Android 10: borra uno por uno; si el sistema pide confirmación, la muestra y luego
     * continúa con el resto de la cola.
     */
    private void deleteQueueApi29(List<Uri> queue) {
        for (int i = 0; i < queue.size(); i++) {
            Uri u = queue.get(i);
            try {
                getContentResolver().delete(u, null, null);
            } catch (RecoverableSecurityException rse) {
                List<Uri> rest = new ArrayList<>(queue.subList(i, queue.size()));
                pendingDeleteUris = rest;
                try {
                    launchingCamera = true;
                    startIntentSenderForResult(rse.getUserAction().getActionIntent().getIntentSender(),
                            REQ_DELETE_MEDIA, null, 0, 0, 0);
                } catch (Exception e) {
                    launchingCamera = false;
                    Log.e(TAG, "No se pudo pedir confirmación para borrar", e);
                    toast("No se pudo pedir permiso para borrar los originales");
                }
                return;
            } catch (Exception e) {
                Log.w(TAG, "No se pudo borrar el original " + u, e);
            }
        }
        pendingDeleteUris = null;
        toast("Originales borrados de la galería");
    }

    /** Convierte documentos de medios (image:123 / video:123) a URIs de MediaStore. */
    private Uri toMediaStoreUri(Uri u) {
        if (u == null) return null;
        try {
            if ("content".equals(u.getScheme())) {
                String auth = u.getAuthority() == null ? "" : u.getAuthority();
                if ("media".equals(auth)) return u;
                if (auth.startsWith("com.android.providers.media")) {
                    String seg = u.getLastPathSegment();
                    if (seg != null) {
                        int colon = seg.indexOf(':');
                        String type = colon > 0 ? seg.substring(0, colon) : "";
                        String id = colon >= 0 ? seg.substring(colon + 1) : seg;
                        if (id.matches("\\d+")) {
                            Uri base = "video".equals(type) ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                    : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                            return base.buildUpon().appendPath(id).build();
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "No se pudo normalizar " + u, e);
        }
        return null;
    }

    public void requestMicPermission(Runnable onGranted) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (onGranted != null) onGranted.run();
            return;
        }
        pendingMicCallback = onGranted;
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_PERM_MIC);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_PERM_CAMERA) {
            if (granted) launchCamera();
            else toast("Sin permiso de cámara no puedo abrir la cámara privada");
        } else if (requestCode == REQ_PERM_MIC) {
            Runnable cb = pendingMicCallback;
            pendingMicCallback = null;
            if (granted && cb != null) cb.run();
            else toast("Sin permiso de micrófono. Puedes escribir en el asistente.");
        } else if (requestCode == REQ_PERM_STORAGE) {
            List<Uri> uris = pendingDeleteUris;
            pendingDeleteUris = null;
            if (granted && uris != null) deleteLegacyDirect(uris);
            else toast("Sin permiso de almacenamiento no puedo borrar los originales");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAMERA_ACT) {
            launchingCamera = false;
            if (App.cameraBackgrounded) {
                App.cameraBackgrounded = false;
                if (prefs.lockEnabled() && prefs.lockOnLeave() && !locked) {
                    pendingLock = false;
                    showLockOverlay();
                }
            }
            if (photos != null) photos.refresh();
            if (resultCode == RESULT_OK) {
                String kind = data == null ? null : data.getStringExtra("media_kind");
                toast("video".equals(kind) ? "Video guardado en Fotos privadas"
                        : "Foto guardada en Fotos privadas");
            }
        } else if (requestCode == REQ_PICK_MEDIA) {
            launchingCamera = false;
            if (resultCode == RESULT_OK && data != null) {
                List<Uri> uris = new ArrayList<>();
                ClipData clip = data.getClipData();
                if (clip != null) {
                    for (int i = 0; i < clip.getItemCount(); i++) {
                        Uri u = clip.getItemAt(i).getUri();
                        if (u != null) uris.add(u);
                    }
                } else if (data.getData() != null) {
                    uris.add(data.getData());
                }
                if (uris.isEmpty()) {
                    toast("No se eligió ninguna foto o video");
                } else {
                    if (photos == null) navigate("photos");
                    if (photos != null) photos.importFromUris(uris);
                }
            }
        } else if (requestCode == REQ_DELETE_MEDIA) {
            launchingCamera = false;
            List<Uri> pending = pendingDeleteUris;
            pendingDeleteUris = null;
            if (resultCode == RESULT_OK) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < Build.VERSION_CODES.R
                        && pending != null && !pending.isEmpty()) {
                    deleteQueueApi29(new ArrayList<>(pending));
                } else {
                    toast("Originales borrados de la galería");
                }
            } else {
                toast("No se borraron los originales");
            }
        } else if (requestCode == REQ_CONFIRM_CREDENTIAL) {
            final boolean enabling = credentialEnabling;
            launchingDeviceCredential = false;
            biometricPromptShowing = false;
            unlockSignal = null;
            if (resultCode == RESULT_OK) {
                suppressDevicePrompt = false;
                if (enabling) {
                    prefs.setSystemUnlock(true);
                    vibrate(18);
                    toast("Bloqueo del teléfono activado");
                    if (settings != null) settings.refresh();
                } else {
                    vibrate(14);
                    onLockUnlocked();
                }
            } else {
                suppressDevicePrompt = true;
                if (enabling) {
                    if (settings != null) settings.refresh();
                } else if (locked && lockOverlay != null && lockOverlay.isSystemMode()) {
                    lockOverlay.setInfo("Puedes intentar de nuevo o usar el PIN de la app.");
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Hoja del pedido actual
    // ------------------------------------------------------------------

    public void showOrderSheet() {
        if (locked) return;
        if (assistant != null) assistant.cancelListening();
        new OrderSheet();
    }

    private class OrderSheet {
        Dialog dialog;
        final LinearLayout itemsBox;
        final TextView titleView;
        final TextView subtitleView;
        final TextView clientView;
        final TextView totalView;

        OrderSheet() {
            GlassView card = Ui.sheetCard(MainActivity.this);
            card.setRadius(28);
            card.setPadding(Ui.dp(MainActivity.this, 16), Ui.dp(MainActivity.this, 14),
                    Ui.dp(MainActivity.this, 16), Ui.dp(MainActivity.this, 14));
            LinearLayout col = Ui.column(MainActivity.this);

            LinearLayout head = Ui.row(MainActivity.this);
            LinearLayout hcol = Ui.column(MainActivity.this);
            titleView = Ui.text(MainActivity.this, "Tu pedido", 18f, Ui.INK);
            subtitleView = Ui.text(MainActivity.this, "", 9f, Ui.INK_SOFT);
            hcol.addView(titleView);
            hcol.addView(Ui.space(MainActivity.this, 2));
            hcol.addView(subtitleView);
            head.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(Ui.iconButton(MainActivity.this, "close", 34, Ui.INK, 0xFFE8F7E4, v -> dialog.dismiss()));
            col.addView(head, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 10));

            LinearLayout clientRow = Ui.row(MainActivity.this);
            clientRow.setPadding(Ui.dp(MainActivity.this, 10), Ui.dp(MainActivity.this, 9),
                    Ui.dp(MainActivity.this, 10), Ui.dp(MainActivity.this, 9));
            clientRow.setBackground(Ui.roundRect(0x99FFFFFF, 16, 1f, 0x66FFFFFF, MainActivity.this));
            clientRow.addView(new GlyphView(MainActivity.this, "user", 18, Ui.INK));
            clientView = Ui.text(MainActivity.this, "", 10.5f, Ui.INK);
            clientView.setSingleLine(true);
            clientView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.setMargins(Ui.dp(MainActivity.this, 8), 0, Ui.dp(MainActivity.this, 6), 0);
            clientRow.addView(clientView, clp);
            clientRow.addView(new GlyphView(MainActivity.this, "edit", 16, Ui.INK));
            clientRow.setOnClickListener(v -> {
                dialog.dismiss();
                editDraftClient(true);
            });
            col.addView(clientRow, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 8));

            MaxScrollView scroll = new MaxScrollView(MainActivity.this);
            scroll.setMaxHeight(Ui.dp(MainActivity.this, 330));
            scroll.setVerticalScrollBarEnabled(false);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            itemsBox = Ui.column(MainActivity.this);
            scroll.addView(itemsBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            col.addView(scroll, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 8));

            LinearLayout totalRow = Ui.row(MainActivity.this);
            totalRow.setPadding(Ui.dp(MainActivity.this, 4), Ui.dp(MainActivity.this, 2),
                    Ui.dp(MainActivity.this, 4), Ui.dp(MainActivity.this, 2));
            TextView tl = Ui.text(MainActivity.this, "TOTAL", 10f, Ui.INK_MUTE);
            tl.setLetterSpacing(0.1f);
            totalRow.addView(tl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            totalView = Ui.text(MainActivity.this, Ui.money(0), 23f, Ui.INK);
            totalRow.addView(totalView);
            col.addView(totalRow, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 8));

            LinearLayout actions = Ui.row(MainActivity.this);
            TextView keep = Ui.lightButton(MainActivity.this, "Seguir vendiendo", v -> dialog.dismiss());
            actions.addView(keep);
            actions.addView(new Space(MainActivity.this), new LinearLayout.LayoutParams(0, 1, 1f));
            TextView charge = Ui.darkButton(MainActivity.this, "Cobrar", v -> {
                dialog.dismiss();
                doCheckout();
            });
            actions.addView(charge);
            col.addView(actions, Ui.lpMatchWrap());

            card.addView(col, Ui.lpMatchWrap());
            dialog = Ui.sheet(MainActivity.this, card, false);
            Ui.onDismiss(dialog, MainActivity.this::onBrainDataChanged);
            render();
            dialog.show();
        }

        void render() {
            Order d = store.getOrCreateDraft();
            String client = d.client == null ? "" : d.client.trim();
            String note = d.note == null ? "" : d.note.trim();
            titleView.setText(client.isEmpty() ? "Pedido #" + d.number() : "Pedido de " + client);
            int count = d.itemCount();
            subtitleView.setText(count == 0 ? "Aún no hay productos"
                    : count + (count == 1 ? " artículo" : " artículos") + " · toca − o + para ajustar");
            if (client.isEmpty()) {
                clientView.setText("Agregar cliente (opcional)");
            } else {
                clientView.setText(client + (note.isEmpty() ? "" : " · " + note));
            }
            itemsBox.removeAllViews();
            if (d.items.isEmpty()) {
                TextView empty = Ui.textCenter(MainActivity.this,
                        "Tu pedido está vacío.\nToca los productos del catálogo para agregarlos.", 11f, Ui.INK_SOFT);
                empty.setPadding(Ui.dp(MainActivity.this, 10), Ui.dp(MainActivity.this, 22),
                        Ui.dp(MainActivity.this, 10), Ui.dp(MainActivity.this, 22));
                itemsBox.addView(empty, Ui.lpMatchWrap());
            } else {
                for (OrderItem it : d.items) {
                    itemsBox.addView(itemRow(d, it), Ui.lpMatchWrap());
                    itemsBox.addView(Ui.space(MainActivity.this, 6));
                }
            }
            totalView.setText(Ui.money(d.total));
        }

        View itemRow(Order d, OrderItem it) {
            LinearLayout row = Ui.row(MainActivity.this);
            row.setPadding(Ui.dp(MainActivity.this, 10), Ui.dp(MainActivity.this, 8),
                    Ui.dp(MainActivity.this, 8), Ui.dp(MainActivity.this, 8));
            row.setBackground(Ui.roundRect(0x99FFFFFF, 16, 1f, 0x66FFFFFF, MainActivity.this));
            LinearLayout col = Ui.column(MainActivity.this);
            TextView name = Ui.text(MainActivity.this, it.name, 11f, Ui.INK);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            TextView meta = Ui.text(MainActivity.this, Ui.money(it.price) + " c/u · " + it.unit + " · " + Ui.money(it.subtotal()), 9f, Ui.INK_SOFT);
            meta.setSingleLine(true);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(name, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 3));
            col.addView(meta, Ui.lpMatchWrap());
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.space(MainActivity.this, 6));

            row.addView(Ui.iconButton(MainActivity.this, "minus", 34, Ui.INK, 0xCCFFFFFF, v -> {
                vibrate(10);
                store.changeItemQty(d.id, it.id, -1);
                render();
            }));
            TextView qty = Ui.textCenter(MainActivity.this, String.valueOf(it.qty), 13f, Ui.INK);
            qty.setMinWidth(Ui.dp(MainActivity.this, 30));
            row.addView(qty, Ui.lpWrap());
            row.addView(Ui.iconButton(MainActivity.this, "plus", 34, Ui.NEON, 0xFF0B5A3C, v -> {
                vibrate(10);
                store.changeItemQty(d.id, it.id, 1);
                render();
            }));
            return row;
        }
    }

    // ------------------------------------------------------------------
    // Cobro
    // ------------------------------------------------------------------

    public void doCheckout() {
        if (locked) return;
        if (assistant != null) assistant.cancelListening();
        Order d = store.getOrCreateDraft();
        if (d.items.isEmpty()) {
            toast("Agrega productos al pedido antes de cobrar");
            return;
        }
        new CheckoutSheet(d);
    }

    private class CheckoutSheet {
        Dialog dialog;
        final EditText clientEdit;
        final EditText noteEdit;
        final EditText cashEdit;
        final LinearLayout cashWrap;
        final TextView changeView;
        final String[] payment = {"Efectivo"};
        final TextView[] payChips = new TextView[3];
        final long orderId;
        final String number;
        final double total;

        CheckoutSheet(Order d) {
            orderId = d.id;
            number = d.number();
            total = d.total;
            GlassView card = Ui.sheetCard(MainActivity.this);
            card.setRadius(28);
            card.setPadding(Ui.dp(MainActivity.this, 16), Ui.dp(MainActivity.this, 14),
                    Ui.dp(MainActivity.this, 16), Ui.dp(MainActivity.this, 14));
            MaxScrollView sv = new MaxScrollView(MainActivity.this);
            sv.setMaxHeight((int) (getResources().getDisplayMetrics().heightPixels * 0.72f));
            sv.setVerticalScrollBarEnabled(false);
            sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout col = Ui.column(MainActivity.this);
            sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            card.addView(sv, Ui.lpMatchWrap());

            LinearLayout head = Ui.row(MainActivity.this);
            LinearLayout hcol = Ui.column(MainActivity.this);
            hcol.addView(Ui.text(MainActivity.this, "Cobrar pedido #" + d.number(), 18f, Ui.INK));
            hcol.addView(Ui.space(MainActivity.this, 2));
            hcol.addView(Ui.text(MainActivity.this, d.itemCount() + (d.itemCount() == 1 ? " artículo" : " artículos")
                    + " · Total " + Ui.money(d.total), 9.5f, Ui.INK_SOFT));
            head.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(Ui.iconButton(MainActivity.this, "close", 34, Ui.INK, 0xFFE8F7E4, v -> dialog.dismiss()));
            col.addView(head, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 12));

            col.addView(dialogLabel("Cliente"));
            col.addView(Ui.space(MainActivity.this, 5));
            clientEdit = Ui.edit(MainActivity.this, "Nombre del cliente", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            clientEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
            clientEdit.setText(d.client == null ? "" : d.client);
            col.addView(clientEdit, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 10));

            col.addView(dialogLabel("Nota (opcional)"));
            col.addView(Ui.space(MainActivity.this, 5));
            noteEdit = Ui.editMultiline(MainActivity.this, "Ej. entregar a las 5, sin bolsa…");
            noteEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(140)});
            noteEdit.setText(d.note == null ? "" : d.note);
            col.addView(noteEdit, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 10));

            col.addView(dialogLabel("Forma de pago"));
            col.addView(Ui.space(MainActivity.this, 6));
            LinearLayout payRow = Ui.row(MainActivity.this);
            String[] pays = {"Efectivo", "Transferencia", "Tarjeta"};
            for (int i = 0; i < pays.length; i++) {
                final String p = pays[i];
                TextView chip = Ui.chip(MainActivity.this, p, i == 0, v -> {
                    payment[0] = p;
                    updatePayUi();
                });
                payChips[i] = chip;
                LinearLayout.LayoutParams lp = Ui.lpWrap();
                if (i > 0) lp.setMargins(Ui.dp(MainActivity.this, 5), 0, 0, 0);
                payRow.addView(chip, lp);
            }
            col.addView(payRow, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 10));

            cashWrap = Ui.column(MainActivity.this);
            cashWrap.addView(dialogLabel("Efectivo recibido"));
            cashWrap.addView(Ui.space(MainActivity.this, 5));
            cashEdit = Ui.edit(MainActivity.this, "0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            cashEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(10)});
            cashEdit.setText(Ui.moneyPlain(d.total));
            cashWrap.addView(cashEdit, Ui.lpMatchWrap());
            cashWrap.addView(Ui.space(MainActivity.this, 5));
            changeView = Ui.text(MainActivity.this, "", 10f, Ui.INK_SOFT);
            cashWrap.addView(changeView, Ui.lpMatchWrap());
            cashEdit.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) { updateChange(); }
            });
            col.addView(cashWrap, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 10));

            col.addView(Ui.divider(MainActivity.this));
            col.addView(Ui.space(MainActivity.this, 10));
            LinearLayout totalRow = Ui.row(MainActivity.this);
            totalRow.addView(Ui.text(MainActivity.this, "TOTAL A COBRAR", 10f, Ui.INK_MUTE),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            totalRow.addView(Ui.text(MainActivity.this, Ui.money(total), 23f, Ui.INK));
            col.addView(totalRow, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 12));

            TextView paidBtn = Ui.darkButton(MainActivity.this, "Cobrar y guardar como pagado", v -> save(true));
            col.addView(paidBtn, Ui.lpMatchWrap());
            col.addView(Ui.space(MainActivity.this, 7));
            TextView pendingBtn = Ui.lightButton(MainActivity.this, "Guardar como pendiente", v -> save(false));
            col.addView(pendingBtn, Ui.lpMatchWrap());

            dialog = Ui.sheet(MainActivity.this, card, false);
            Ui.onDismiss(dialog, MainActivity.this::onBrainDataChanged);
            updatePayUi();
            dialog.show();
        }

        void updatePayUi() {
            String[] pays = {"Efectivo", "Transferencia", "Tarjeta"};
            for (int i = 0; i < pays.length; i++) {
                boolean on = pays[i].equals(payment[0]);
                payChips[i].setTextColor(on ? Ui.NEON : Ui.INK);
                GradientDrawable g;
                if (on) {
                    g = Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 100, 1.2f, 0x99A8FF7A, MainActivity.this,
                            GradientDrawable.Orientation.TOP_BOTTOM);
                } else {
                    g = Ui.gradient(new int[]{0xE6FFFFFF, 0xC8D7F5DF}, 100, 1, 0x99FFFFFF, MainActivity.this,
                            GradientDrawable.Orientation.TOP_BOTTOM);
                }
                payChips[i].setBackground(Ui.ripple(g, 0x4406150F));
                payChips[i].setElevation(Ui.dp(MainActivity.this, on ? 2 : 0));
            }
            cashWrap.setVisibility("Efectivo".equals(payment[0]) ? View.VISIBLE : View.GONE);
            updateChange();
        }

        void updateChange() {
            if (changeView == null) return;
            if (!"Efectivo".equals(payment[0])) {
                changeView.setText("");
                return;
            }
            String raw = Ui.str(cashEdit);
            double received = raw.isEmpty() ? total : Ui.parseMoney(raw);
            double diff = received - total;
            if (diff >= -0.004) {
                changeView.setText("Vuelto: " + Ui.money(Math.max(0, diff)));
                changeView.setTextColor(Ui.INK_SOFT);
            } else {
                changeView.setText("Falta " + Ui.money(-diff));
                changeView.setTextColor(Ui.DANGER);
            }
        }

        void save(boolean paid) {
            String client = Ui.str(clientEdit);
            if (client.isEmpty()) {
                toast("Escribe el nombre del cliente");
                clientEdit.requestFocus();
                return;
            }
            String note = Ui.str(noteEdit);
            if (note.length() > 140) note = note.substring(0, 140);
            String pay = payment[0];
            double received = 0;
            double change = 0;
            if (paid && "Efectivo".equals(pay)) {
                String raw = Ui.str(cashEdit);
                received = raw.isEmpty() ? total : Ui.parseMoney(raw);
                if (received + 0.004 < total) {
                    toast("El efectivo recibido es menor al total");
                    cashEdit.requestFocus();
                    return;
                }
                change = Math.max(0, received - total);
            }
            hiddenKeyboard();
            store.saveOrder(orderId, client, note, pay, paid ? "pagado" : "pendiente");
            prefs.setDraftOrderId(0);
            dialog.dismiss();
            vibrate(22);
            double shownReceived = (paid && "Efectivo".equals(pay)) ? received : 0;
            showSuccessDialog(number, client, total, paid, pay, shownReceived, change);
        }
    }

    private void showSuccessDialog(String number, String client, double total, boolean paid,
                                   String payment, double received, double change) {
        GlassView card = Ui.sheetCard(this);
        card.setRadius(30);
        card.setPadding(Ui.dp(this, 20), Ui.dp(this, 22), Ui.dp(this, 20), Ui.dp(this, 18));
        LinearLayout col = Ui.column(this);
        col.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout icon = new FrameLayout(this);
        GradientDrawable ig = new GradientDrawable();
        ig.setShape(GradientDrawable.OVAL);
        ig.setColor(paid ? 0xFFD9FFAF : 0xFFFFE2A8);
        icon.setBackground(ig);
        icon.addView(new GlyphView(this, paid ? "check" : "clock", 30, Ui.INK),
                new FrameLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30), Gravity.CENTER));
        col.addView(icon, Ui.lp(Ui.dp(this, 62), Ui.dp(this, 62)));
        col.addView(Ui.space(this, 12));
        col.addView(Ui.textCenter(this, paid ? "¡Cobrado!" : "Pedido guardado", 21f, Ui.INK));
        col.addView(Ui.space(this, 4));
        col.addView(Ui.textCenter(this, "Pedido #" + number + " · " + client, 10.5f, Ui.INK_SOFT));
        col.addView(Ui.space(this, 12));

        col.addView(Ui.textCenter(this, Ui.money(total), 28f, Ui.INK));
        col.addView(Ui.space(this, 6));
        if (paid) {
            col.addView(Ui.textCenter(this, "Pagado con " + payment, 10f, Ui.INK_SOFT));
            if ("Efectivo".equals(payment) && received > 0) {
                col.addView(Ui.space(this, 3));
                col.addView(Ui.textCenter(this, "Recibido " + Ui.money(received) + " · Vuelto " + Ui.money(change), 10f, Ui.INK_SOFT));
            }
        } else {
            col.addView(Ui.statusPill(this, "pendiente"));
            col.addView(Ui.space(this, 6));
            col.addView(Ui.textCenter(this, "Puedes marcarlo como pagado desde Pedidos cuando te paguen.", 9.5f, Ui.INK_SOFT));
        }
        col.addView(Ui.space(this, 16));

        final Dialog[] dlgRef = new Dialog[1];
        LinearLayout btns = Ui.row(this);
        TextView keep = Ui.lightButton(this, "Seguir vendiendo", v -> {
            dlgRef[0].dismiss();
            navigate("home");
        });
        btns.addView(keep);
        btns.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView history = Ui.darkButton(this, "Ver historial", v -> {
            dlgRef[0].dismiss();
            navigate("orders");
        });
        btns.addView(history);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dialog = Ui.sheet(this, card, true);
        dlgRef[0] = dialog;
        dialog.setCanceledOnTouchOutside(false);
        Ui.onDismiss(dialog, this::onBrainDataChanged);
        dialog.show();
    }

    // ------------------------------------------------------------------
    // Nuevo pedido y cliente
    // ------------------------------------------------------------------

    public void newOrder() {
        if (locked) return;
        if (assistant != null) assistant.cancelListening();
        Order draft = store.getOrCreateDraft();
        if (draft.items.isEmpty()) {
            openNewOrderDialog();
        } else {
            showDraftResolver(draft);
        }
    }

    private void showDraftResolver(Order draft) {
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        final Dialog[] ref = new Dialog[1];
        LinearLayout col = Ui.column(this);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "Tienes un pedido en curso", 17f, Ui.INK),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.iconButton(this, "close", 32, Ui.INK, 0xFFE8F7E4, v -> {
            if (ref[0] != null) ref[0].dismiss();
        }));
        col.addView(head, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 6));
        String client = draft.client == null || draft.client.trim().isEmpty() ? "Sin cliente" : draft.client.trim();
        TextView info = Ui.text(this, "Pedido #" + draft.number() + " · " + client + " · " + draft.itemCount()
                + " artículos · " + Ui.money(draft.total) + ". ¿Qué hago con él antes de empezar otro?", 10.5f, Ui.INK_SOFT);
        info.setLineSpacing(0, 1.12f);
        col.addView(info, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 14));

        TextView follow = Ui.lightButton(this, "Seguir con el pedido actual", v -> ref[0].dismiss());
        col.addView(follow, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 7));

        TextView charge = Ui.darkButton(this, "Cobrar el pedido actual", v -> {
            ref[0].dismiss();
            doCheckout();
        });
        col.addView(charge, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 7));

        TextView saveAndNew = Ui.darkButton(this, "Guardar actual como pendiente y crear nuevo", v -> {
            String c = draft.client == null || draft.client.trim().isEmpty() ? "Mostrador" : draft.client.trim();
            String note = draft.note == null ? "" : draft.note.trim();
            store.saveOrder(draft.id, c, note, "", "pendiente");
            prefs.setDraftOrderId(0);
            ref[0].dismiss();
            vibrate(14);
            toast("Pedido #" + draft.number() + " guardado como pendiente");
            onBrainDataChanged();
            openNewOrderDialog();
        });
        col.addView(saveAndNew, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 7));

        TextView discard = Ui.lightButton(this, "Descartar actual y crear nuevo", v -> {
            ref[0].dismiss();
            confirm("¿Descartar el pedido actual?", "Se perderán los " + draft.itemCount()
                            + " artículos del pedido actual (" + Ui.money(draft.total) + "). Esta acción no se puede deshacer.",
                    "Descartar y crear nuevo", true, () -> {
                        store.deleteOrder(draft.id);
                        prefs.setDraftOrderId(0);
                        onBrainDataChanged();
                        openNewOrderDialog();
                    });
        });
        col.addView(discard, Ui.lpMatchWrap());

        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(this, card, true);
        ref[0] = dlg;
        Ui.onDismiss(dlg, this::onBrainDataChanged);
        dlg.show();
    }

    private void openNewOrderDialog() {
        Order draft = store.getOrCreateDraft();
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        MaxScrollView sv = new MaxScrollView(this);
        sv.setMaxHeight((int) (getResources().getDisplayMetrics().heightPixels * 0.68f));
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.column(this);
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(sv, Ui.lpMatchWrap());

        LinearLayout head = Ui.row(this);
        LinearLayout hcol = Ui.column(this);
        hcol.addView(Ui.text(this, "Nuevo pedido", 18f, Ui.INK));
        hcol.addView(Ui.space(this, 2));
        hcol.addView(Ui.text(this, "¿Para quién es? Escribe el nombre o elige un cliente reciente.", 9.5f, Ui.INK_SOFT));
        head.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.iconButton(this, "close", 32, Ui.INK, 0xFFE8F7E4, v -> {}));
        col.addView(head, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 12));

        EditText clientEdit = Ui.edit(this, "Nombre del cliente", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        clientEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        col.addView(clientEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 8));

        List<String> recent = store.recentClients(8);
        if (!recent.isEmpty()) {
            col.addView(dialogLabel("CLIENTES RECIENTES"));
            col.addView(Ui.space(this, 5));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = Ui.row(this);
            for (int i = 0; i < recent.size(); i++) {
                final String name = recent.get(i);
                TextView chip = Ui.chip(this, name, false, v -> {
                    clientEdit.setText(name);
                    clientEdit.setSelection(name.length());
                });
                LinearLayout.LayoutParams lp = Ui.lpWrap();
                if (i > 0) lp.setMargins(Ui.dp(this, 5), 0, 0, 0);
                chips.addView(chip, lp);
            }
            hs.addView(chips);
            col.addView(hs, Ui.lpMatchWrap());
            col.addView(Ui.space(this, 10));
        } else {
            col.addView(Ui.space(this, 2));
        }

        col.addView(dialogLabel("Nota (opcional)"));
        col.addView(Ui.space(this, 5));
        EditText noteEdit = Ui.editMultiline(this, "Ej. entregar a las 5, sin bolsa…");
        noteEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(140)});
        col.addView(noteEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 12));

        LinearLayout btns = Ui.row(this);
        TextView cancel = Ui.lightButton(this, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView start = Ui.darkButton(this, "Empezar pedido", v -> {});
        btns.addView(start);
        col.addView(btns, Ui.lpMatchWrap());

        final Dialog dlg = Ui.sheet(this, card, false);
        View close = head.getChildAt(1);
        if (close != null) close.setOnClickListener(v -> dlg.dismiss());
        cancel.setOnClickListener(v -> dlg.dismiss());
        start.setOnClickListener(v -> {
            String client = Ui.str(clientEdit);
            if (client.isEmpty()) client = "Mostrador";
            String note = Ui.str(noteEdit);
            hiddenKeyboard();
            Order d = store.getOrCreateDraft();
            store.updateDraftInfo(d.id, client, note);
            prefs.setDraftOrderId(d.id);
            dlg.dismiss();
            vibrate(16);
            navigate("home");
            toast("Nuevo pedido para " + client);
        });
        dlg.show();
        clientEdit.requestFocus();
    }

    public void editDraftClient() {
        editDraftClient(false);
    }

    private void editDraftClient(final boolean reopenOrderSheet) {
        final Order d = store.getOrCreateDraft();
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        LinearLayout col = Ui.column(this);
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "Cliente del pedido #" + d.number(), 17f, Ui.INK),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.iconButton(this, "close", 32, Ui.INK, 0xFFE8F7E4, v -> {}));
        col.addView(head, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 12));

        EditText clientEdit = Ui.edit(this, "Nombre del cliente", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        clientEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        clientEdit.setText(d.client == null ? "" : d.client);
        col.addView(clientEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 8));

        List<String> recent = store.recentClients(8);
        if (!recent.isEmpty()) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = Ui.row(this);
            for (int i = 0; i < recent.size(); i++) {
                final String name = recent.get(i);
                TextView chip = Ui.chip(this, name, false, v -> {
                    clientEdit.setText(name);
                    clientEdit.setSelection(name.length());
                });
                LinearLayout.LayoutParams lp = Ui.lpWrap();
                if (i > 0) lp.setMargins(Ui.dp(this, 5), 0, 0, 0);
                chips.addView(chip, lp);
            }
            hs.addView(chips);
            col.addView(hs, Ui.lpMatchWrap());
            col.addView(Ui.space(this, 10));
        }

        col.addView(dialogLabel("Nota (opcional)"));
        col.addView(Ui.space(this, 5));
        EditText noteEdit = Ui.editMultiline(this, "Ej. entregar a las 5, sin bolsa…");
        noteEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(140)});
        noteEdit.setText(d.note == null ? "" : d.note);
        col.addView(noteEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 12));

        LinearLayout btns = Ui.row(this);
        TextView cancel = Ui.lightButton(this, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView save = Ui.darkButton(this, "Guardar", v -> {});
        btns.addView(save);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());

        final Dialog dlg = Ui.sheet(this, card, false);
        View close = head.getChildAt(1);
        if (close != null) close.setOnClickListener(v -> dlg.dismiss());
        cancel.setOnClickListener(v -> dlg.dismiss());
        save.setOnClickListener(v -> {
            String client = Ui.str(clientEdit);
            String note = Ui.str(noteEdit);
            hiddenKeyboard();
            store.updateDraftInfo(d.id, client, note);
            prefs.setDraftOrderId(d.id);
            dlg.dismiss();
            vibrate(12);
            if (home != null) home.refresh();
            if (reopenOrderSheet) showOrderSheet();
        });
        dlg.show();
    }

    // ------------------------------------------------------------------
    // Detalle de pedido e historial
    // ------------------------------------------------------------------

    public void openOrderDetail(long orderId) {
        final Order o = store.getOrder(orderId);
        if (o == null || "borrador".equals(o.status)) return;
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));

        LinearLayout outer = Ui.column(this);
        MaxScrollView sv = new MaxScrollView(this);
        sv.setMaxHeight((int) (getResources().getDisplayMetrics().heightPixels * 0.68f));
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout col = Ui.column(this);
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        outer.addView(sv, Ui.lpMatchWrap());

        LinearLayout head = Ui.row(this);
        LinearLayout hcol = Ui.column(this);
        LinearLayout idRow = Ui.row(this);
        idRow.addView(Ui.text(this, "Pedido #" + o.number(), 19f, Ui.INK));
        idRow.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
        idRow.addView(Ui.statusPill(this, o.status));
        hcol.addView(idRow, Ui.lpMatchWrap());
        hcol.addView(Ui.space(this, 3));
        String meta = Ui.dateShort(o.createdAt);
        if ("pagado".equals(o.status) && o.paidAt > 0) meta += " · Pagado " + Ui.dateShort(o.paidAt);
        TextView metaView = Ui.text(this, meta, 9f, Ui.INK_MUTE);
        metaView.setSingleLine(true);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        hcol.addView(metaView, Ui.lpMatchWrap());
        head.addView(hcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.space(this, 6));
        FrameLayout closeBtn = Ui.iconButton(this, "close", 34, Ui.INK, 0xFFE8F7E4, null);
        head.addView(closeBtn);
        col.addView(head, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 12));

        col.addView(dialogLabel("CLIENTE"));
        col.addView(Ui.space(this, 2));
        String client = o.client == null || o.client.trim().isEmpty() ? "Sin nombre" : o.client.trim();
        col.addView(Ui.text(this, client, 16f, Ui.INK), Ui.lpMatchWrap());
        if (o.note != null && !o.note.trim().isEmpty()) {
            col.addView(Ui.space(this, 4));
            TextView noteView = Ui.text(this, "Nota: " + o.note.trim(), 10f, Ui.INK_SOFT);
            noteView.setLineSpacing(0, 1.1f);
            col.addView(noteView, Ui.lpMatchWrap());
        }
        if (o.payment != null && !o.payment.trim().isEmpty()) {
            col.addView(Ui.space(this, 4));
            col.addView(Ui.text(this, ("pagado".equals(o.status) ? "Pagado con: " : "Forma de pago: ")
                    + o.payment.trim(), 9.5f, Ui.INK_SOFT), Ui.lpMatchWrap());
        }
        col.addView(Ui.space(this, 10));
        col.addView(Ui.divider(this));
        col.addView(Ui.space(this, 10));

        col.addView(dialogLabel("PRODUCTOS"));
        col.addView(Ui.space(this, 4));
        if (o.items.isEmpty()) {
            TextView empty = Ui.text(this, "Este pedido no tiene artículos guardados.", 10f, Ui.INK_SOFT);
            empty.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            col.addView(empty, Ui.lpMatchWrap());
        }
        for (OrderItem it : o.items) {
            LinearLayout row = Ui.row(this);
            row.setGravity(Gravity.TOP);
            LinearLayout left = Ui.column(this);
            TextView nm = Ui.text(this, it.qty + "× " + it.name, 11f, Ui.INK);
            nm.setMaxLines(2);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            String unit = it.unit == null || it.unit.trim().isEmpty() ? "" : " · " + it.unit;
            TextView sub = Ui.text(this, Ui.money(it.price) + " c/u" + unit, 9f, Ui.INK_MUTE);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            left.addView(nm, Ui.lpMatchWrap());
            left.addView(Ui.space(this, 2));
            left.addView(sub, Ui.lpMatchWrap());
            row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.space(this, 8));
            row.addView(Ui.text(this, Ui.money(it.subtotal()), 11.5f, Ui.INK));
            LinearLayout.LayoutParams rlp = Ui.lpMatchWrap();
            rlp.setMargins(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
            col.addView(row, rlp);
        }
        col.addView(Ui.space(this, 6));
        col.addView(Ui.divider(this));
        col.addView(Ui.space(this, 10));

        LinearLayout totalRow = Ui.row(this);
        totalRow.addView(Ui.text(this, "TOTAL", 10.5f, Ui.INK_MUTE),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        totalRow.addView(Ui.text(this, Ui.money(o.total), 23f, Ui.INK));
        col.addView(totalRow, Ui.lpMatchWrap());

        // Botones de acción fijos debajo del detalle
        outer.addView(Ui.space(this, 12));
        final Dialog[] dlgRef = new Dialog[1];
        final boolean pending = "pendiente".equals(o.status);
        LinearLayout actions = Ui.column(this);

        LinearLayout r1 = Ui.row(this);
        if (pending) {
            TextView payBtn = Ui.darkButton(this, "Marcar pagado", v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                String pay = o.payment == null || o.payment.trim().isEmpty() ? "Efectivo" : o.payment.trim();
                store.markPaid(o.id, pay);
                vibrate(18);
                toast("Pedido #" + o.number() + " marcado como pagado");
                refreshAll();
            });
            r1.addView(payBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r1.addView(Ui.space(this, 7));
        }
        TextView shareBtn = Ui.lightButton(this, "Compartir recibo", v -> {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            shareReceipt(o);
        });
        r1.addView(shareBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!pending) {
            r1.addView(Ui.space(this, 7));
            TextView repeatBtn = Ui.lightButton(this, "Repetir pedido", v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                repeatOrder(o);
            });
            r1.addView(repeatBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        actions.addView(r1, Ui.lpMatchWrap());
        actions.addView(Ui.space(this, 7));

        LinearLayout r2 = Ui.row(this);
        TextView editBtn = Ui.lightButton(this, "Editar / reabrir", v -> {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            editOrder(o);
        });
        r2.addView(editBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (pending) {
            r2.addView(Ui.space(this, 7));
            TextView repeatBtn = Ui.lightButton(this, "Repetir pedido", v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                repeatOrder(o);
            });
            r2.addView(repeatBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        actions.addView(r2, Ui.lpMatchWrap());
        actions.addView(Ui.space(this, 7));

        TextView deleteBtn = Ui.textCenter(this, "Eliminar pedido", 11.5f, Ui.DANGER);
        deleteBtn.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        deleteBtn.setBackground(Ui.ripple(Ui.pill(0x1AB3261E, 1, 0x66B3261E, this), 0x33B3261E));
        deleteBtn.setOnClickListener(v -> {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            confirmDeleteOrder(o);
        });
        actions.addView(deleteBtn, Ui.lpMatchWrap());

        outer.addView(actions, Ui.lpMatchWrap());
        card.addView(outer, Ui.lpMatchWrap());

        final Dialog dlg = Ui.sheet(this, card, false);
        dlgRef[0] = dlg;
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        Ui.onDismiss(dlg, this::onBrainDataChanged);
        dlg.show();
    }

    private void repeatOrder(final Order o) {
        final Order draft = store.getOrCreateDraft();
        Runnable doCopy = () -> {
            store.copyOrderToDraft(o.id, draft.id);
            prefs.setDraftOrderId(draft.id);
            vibrate(16);
            navigate("home");
            toast("Pedido #" + o.number() + " copiado al pedido actual");
        };
        if (!draft.items.isEmpty()) {
            confirm("¿Reemplazar el pedido actual?", "El pedido actual tiene " + draft.itemCount()
                            + " artículos. Se reemplazará por una copia del pedido #" + o.number() + ".",
                    "Reemplazar y repetir", false, doCopy);
        } else {
            doCopy.run();
        }
    }

    private void editOrder(final Order o) {
        final Order draft = store.getOrCreateDraft();
        final Runnable doEdit = () -> {
            if (draft.id != o.id) {
                store.deleteOrder(draft.id);
            }
            store.reopenAsDraft(o.id);
            prefs.setDraftOrderId(o.id);
            vibrate(16);
            navigate("home");
            toast("Pedido #" + o.number() + " reabierto para editar");
        };
        if (draft.id == o.id) {
            doEdit.run();
            return;
        }
        if (draft.items.isEmpty()) {
            doEdit.run();
            return;
        }
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        LinearLayout col = Ui.column(this);
        col.addView(Ui.text(this, "Tienes un pedido en curso", 17f, Ui.INK));
        col.addView(Ui.space(this, 6));
        String client = draft.client == null || draft.client.trim().isEmpty() ? "Sin cliente" : draft.client.trim();
        TextView desc = Ui.text(this, "El pedido actual #" + draft.number() + " (" + client + ", " + draft.itemCount()
                + " artículos, " + Ui.money(draft.total) + ") se reemplazaría al reabrir el pedido #" + o.number() + ".", 10.5f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.12f);
        col.addView(desc, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 14));
        final Dialog[] ref = new Dialog[1];

        TextView saveEdit = Ui.darkButton(this, "Guardar actual como pendiente y editar #" + o.number(), v -> {
            String c = draft.client == null || draft.client.trim().isEmpty() ? "Mostrador" : draft.client.trim();
            store.saveOrder(draft.id, c, draft.note == null ? "" : draft.note, "", "pendiente");
            prefs.setDraftOrderId(0);
            ref[0].dismiss();
            vibrate(14);
            toast("Pedido #" + draft.number() + " guardado como pendiente");
            doEdit.run();
        });
        col.addView(saveEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 7));
        TextView discardEdit = Ui.lightButton(this, "Descartar actual y editar #" + o.number(), v -> {
            ref[0].dismiss();
            vibrate(12);
            doEdit.run();
        });
        col.addView(discardEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(this, 7));
        TextView cancel = Ui.lightButton(this, "Cancelar", v -> ref[0].dismiss());
        col.addView(cancel, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(this, card, true);
        ref[0] = dlg;
        Ui.onDismiss(dlg, this::onBrainDataChanged);
        dlg.show();
    }

    private void confirmDeleteOrder(final Order o) {
        String client = o.client == null || o.client.trim().isEmpty() ? "Sin nombre" : o.client.trim();
        confirm("¿Eliminar pedido?", "Se borrará el pedido #" + o.number() + " de " + client + " por "
                        + Ui.money(o.total) + ". No se puede deshacer.", "Eliminar pedido", true, () -> {
            store.deleteOrder(o.id);
            if (prefs.draftOrderId() == o.id) prefs.setDraftOrderId(0);
            vibrate(18);
            toast("Pedido eliminado");
            refreshAll();
        });
    }

    private void shareReceipt(Order o) {
        StringBuilder sb = new StringBuilder();
        sb.append(prefs.appName()).append("\n");
        sb.append("Recibo #").append(o.number()).append("\n");
        sb.append("Fecha: ").append(Ui.dateShort(o.createdAt)).append("\n");
        String client = o.client == null || o.client.trim().isEmpty() ? "Sin nombre" : o.client.trim();
        sb.append("Cliente: ").append(client).append("\n");
        if (o.note != null && !o.note.trim().isEmpty()) sb.append("Nota: ").append(o.note.trim()).append("\n");
        sb.append("------------------------------\n");
        for (OrderItem it : o.items) {
            sb.append(it.qty).append(" x ").append(it.name);
            if (it.unit != null && !it.unit.isEmpty()) sb.append(" (").append(it.unit).append(")");
            sb.append(" @ ").append(Ui.money(it.price)).append(" = ").append(Ui.money(it.subtotal())).append("\n");
        }
        sb.append("------------------------------\n");
        sb.append("TOTAL: ").append(Ui.money(o.total)).append("\n");
        sb.append("Estado: ").append("pagado".equals(o.status) ? "PAGADO" : "PENDIENTE");
        if (o.payment != null && !o.payment.trim().isEmpty()) sb.append(" · ").append(o.payment.trim());
        sb.append("\n");
        if ("pagado".equals(o.status) && o.paidAt > 0) {
            sb.append("Pagado: ").append(Ui.dateShort(o.paidAt)).append("\n");
        }
        sb.append("\nHecho con ").append(prefs.appName());
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "Recibo #" + o.number() + " · " + prefs.appName());
            send.putExtra(Intent.EXTRA_TEXT, sb.toString());
            startActivity(Intent.createChooser(send, "Compartir recibo"));
        } catch (Exception e) {
            toast("No hay una app disponible para compartir el recibo");
        }
    }

    // ------------------------------------------------------------------
    // Diálogos auxiliares
    // ------------------------------------------------------------------

    private void confirm(String title, String msg, String actionLabel, boolean danger, final Runnable onYes) {
        GlassView card = Ui.sheetCard(this);
        card.setRadius(28);
        LinearLayout col = Ui.column(this);
        col.addView(Ui.text(this, title, 18f, Ui.INK));
        col.addView(Ui.space(this, 8));
        TextView m = Ui.text(this, msg, 11f, Ui.INK_SOFT);
        m.setLineSpacing(0, 1.12f);
        col.addView(m);
        col.addView(Ui.space(this, 16));
        LinearLayout btns = Ui.row(this);
        TextView cancel = Ui.lightButton(this, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
        final TextView ok;
        if (danger) {
            ok = Ui.textCenter(this, actionLabel, 12.5f, 0xFFFFFFFF);
            ok.setPadding(Ui.dp(this, 16), Ui.dp(this, 11), Ui.dp(this, 16), Ui.dp(this, 11));
            ok.setBackground(Ui.ripple(Ui.pill(Ui.DANGER, 1, 0x44FFFFFF, this), 0x44FFFFFF));
            ok.setElevation(Ui.dp(this, 1));
        } else {
            ok = Ui.darkButton(this, actionLabel, null);
        }
        btns.addView(ok);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(this, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        ok.setOnClickListener(v -> {
            dlg.dismiss();
            onYes.run();
        });
        dlg.show();
    }

    private TextView dialogLabel(String text) {
        TextView tv = Ui.text(this, text, 9.3f, Ui.INK_MUTE);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    // ------------------------------------------------------------------
    // Utilidades
    // ------------------------------------------------------------------

    public void vibrate(int ms) {
        try {
            if (prefs != null && prefs.haptic()) {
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

    public void toast(String msg) {
        try {
            android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {}
    }

    private void hideKeyboardRoot() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            View f = getCurrentFocus();
            if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
            if (f != null) f.clearFocus();
        } catch (Exception ignored) {}
    }

    private void hiddenKeyboard() {
        hideKeyboardRoot();
    }
}
