package com.puestointeligente.app;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

/**
 * Capa de bloqueo a pantalla completa.
 * Modo principal: desbloqueo del teléfono (huella, rostro o PIN/patrón/contraseña del sistema).
 * Modo respaldo: PIN propio de la app y código de recuperación.
 */
public class LockOverlay {
    public interface Listener {
        void onUnlocked();
        void onUseSystemUnlock();
        /** Solo en modo entrada a Fotos: el usuario decidió no desbloquear. */
        void onCancelled();
    }

    private final MainActivity host;
    private final Context c;
    private final Prefs prefs = Prefs.get();
    private final Listener listener;
    private final boolean defaultSystem;
    private final boolean gate;
    private final FrameLayout root;
    private final GlassView card;
    private final LinearLayout content;

    private boolean systemMode;
    private boolean pinMode;
    private EditText pinInput;
    private TextView error;
    private TextView status;

    public LockOverlay(MainActivity host, boolean systemFirst, boolean gate, Listener listener) {
        this.host = host;
        this.c = host;
        this.listener = listener;
        this.defaultSystem = systemFirst;
        this.gate = gate;

        root = new FrameLayout(c);
        root.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        GradientDrawable bg = Ui.gradient(new int[]{0xFF021711, 0xFF063B28, 0xFF02150F}, 0, 0, 0, c,
                GradientDrawable.Orientation.TL_BR);
        root.setBackground(bg);
        root.setClickable(true);
        root.setFocusable(true);

        LiquidBackgroundView liquid = new LiquidBackgroundView(c);
        root.addView(liquid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout center = Ui.column(c);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(Ui.dp(c, 22), Ui.dp(c, 26), Ui.dp(c, 22), Ui.dp(c, 26));
        sv.addView(center, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        card = new GlassView(c);
        card.setRadius(30);
        card.setGlassColors(0xF7FBFFF6, 0xE3D5F5DF);
        card.setPadding(Ui.dp(c, 22), Ui.dp(c, 24), Ui.dp(c, 22), Ui.dp(c, 20));
        LinearLayout col = Ui.column(c);
        col.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout logo = new FrameLayout(c);
        GradientDrawable lbg = new GradientDrawable();
        lbg.setShape(GradientDrawable.OVAL);
        lbg.setColor(0xFF0B5A3C);
        logo.setBackground(lbg);
        logo.addView(new GlyphView(c, "lock", 30, Ui.NEON),
                new FrameLayout.LayoutParams(Ui.dp(c, 30), Ui.dp(c, 30), Gravity.CENTER));
        col.addView(logo, Ui.lp(Ui.dp(c, 62), Ui.dp(c, 62)));
        col.addView(Ui.space(c, 12));

        TextView eyebrow = Ui.textCenter(c, gate ? "FOTOS PRIVADAS" : "TU PUESTO", 9.5f, Ui.INK_MUTE);
        eyebrow.setLetterSpacing(0.16f);
        col.addView(eyebrow);
        col.addView(Ui.space(c, 4));
        TextView brand = Ui.textCenter(c, prefs.appName(), 19f, Ui.INK);
        col.addView(brand, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 12));

        content = Ui.column(c);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(content, Ui.lpMatchWrap());

        card.addView(col, Ui.lpMatchWrap());
        center.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        if (systemFirst) {
            buildSystemBody(null);
        } else {
            buildPinBody(null, false);
        }
    }

    public View view() { return root; }

    public boolean isSystemMode() { return systemMode; }

    /** Reinicia la capa a su modo inicial (sin escribir nada). */
    public void reset() {
        if (defaultSystem) buildSystemBody(null);
        else buildPinBody(null, false);
    }

    /** Muestra el formulario de PIN y abre el teclado. */
    public void resetAndFocus() {
        buildPinBody(null, true);
    }

    public void showPinMode(boolean focus, String message) {
        buildPinBody(message, focus);
    }

    public void showSystemMode(String message) {
        buildSystemBody(message);
    }

    /** Mensaje de estado general (en modo sistema) o error (en modo PIN). */
    public void showError(String message) {
        if (pinMode && error != null) {
            error.setText(message == null ? "PIN incorrecto. Inténtalo de nuevo." : message);
            error.setVisibility(View.VISIBLE);
            shakeCard();
        } else {
            setInfo(message);
        }
    }

    public void setInfo(String message) {
        if (status == null) return;
        if (message == null || message.trim().isEmpty()) {
            status.setVisibility(View.GONE);
        } else {
            status.setText(message);
            status.setVisibility(View.VISIBLE);
        }
    }

    // ------------------------------------------------------------------
    // Modo: bloqueo del teléfono (BiometricPrompt con credencial del dispositivo)
    // ------------------------------------------------------------------

    private void buildSystemBody(String message) {
        systemMode = true;
        pinMode = false;
        pinInput = null;
        error = null;
        status = null;
        content.removeAllViews();

        FrameLayout icon = new FrameLayout(c);
        GradientDrawable ig = new GradientDrawable();
        ig.setShape(GradientDrawable.OVAL);
        ig.setColor(0xFFD9FFAF);
        icon.setBackground(ig);
        icon.addView(new GlyphView(c, "fingerprint", 32, Ui.INK),
                new FrameLayout.LayoutParams(Ui.dp(c, 32), Ui.dp(c, 32), Gravity.CENTER));
        content.addView(icon, Ui.lp(Ui.dp(c, 66), Ui.dp(c, 66)));
        content.addView(Ui.space(c, 12));

        content.addView(Ui.textCenter(c, gate ? "Desbloquea para entrar" : "App bloqueada", 16.5f, Ui.INK), Ui.lpMatchWrap());
        content.addView(Ui.space(c, 6));
        TextView desc = Ui.textCenter(c, gate
                        ? "Usa tu huella, rostro o el PIN, patrón o contraseña de tu teléfono para ver tus fotos privadas."
                        : "Usa tu huella, rostro o el PIN, patrón o contraseña de tu teléfono.",
                11f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.12f);
        content.addView(desc, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 16));

        TextView unlock = Ui.darkButton(c, "Desbloquear", v -> {
            host.vibrate(8);
            listener.onUseSystemUnlock();
        });
        content.addView(unlock, Ui.lpMatchWrap());

        content.addView(Ui.space(c, 6));
        status = Ui.textCenter(c, "", 10.5f, Ui.INK_SOFT);
        status.setVisibility(View.GONE);
        content.addView(status, Ui.lpMatchWrap());
        if (message != null && !message.isEmpty()) setInfo(message);

        content.addView(Ui.space(c, 8));
        TextView usePin = Ui.textCenter(c, "Usar el PIN de la app", 10.5f, Ui.INK_SOFT);
        usePin.setPaintFlags(usePin.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        usePin.setPadding(Ui.dp(c, 10), Ui.dp(c, 9), Ui.dp(c, 10), Ui.dp(c, 9));
        usePin.setOnClickListener(v -> {
            host.vibrate(8);
            showPinMode(true, null);
        });
        content.addView(usePin, Ui.lpMatchWrap());
        if (gate) addCancelButton();
    }

    private void addCancelButton() {
        content.addView(Ui.space(c, 10));
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {
            host.vibrate(8);
            hideKeyboard();
            listener.onCancelled();
        });
        content.addView(cancel, Ui.lpMatchWrap());
    }

    // ------------------------------------------------------------------
    // Modo: PIN de la app
    // ------------------------------------------------------------------

    private void buildPinBody(String message, boolean focus) {
        systemMode = false;
        pinMode = true;
        status = null;
        content.removeAllViews();

        if (defaultSystem) {
            content.addView(Ui.textCenter(c, "PIN de la app", 16.5f, Ui.INK), Ui.lpMatchWrap());
            content.addView(Ui.space(c, 6));
            content.addView(Ui.textCenter(c, gate
                    ? "Ingresa tu PIN de respaldo para ver tus fotos privadas"
                    : "Ingresa tu PIN de respaldo para continuar", 11f, Ui.INK_SOFT), Ui.lpMatchWrap());
        } else {
            content.addView(Ui.textCenter(c, gate ? "Desbloquea para entrar" : "App bloqueada", 16.5f, Ui.INK), Ui.lpMatchWrap());
            content.addView(Ui.space(c, 6));
            content.addView(Ui.textCenter(c, gate
                    ? "Ingresa tu PIN de la app para ver tus fotos privadas"
                    : "Ingresa tu PIN para continuar", 11f, Ui.INK_SOFT), Ui.lpMatchWrap());
        }
        content.addView(Ui.space(c, 14));

        pinInput = Ui.edit(c, "PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pinInput.setGravity(Gravity.CENTER);
        Ui.textSize(pinInput, 22f);
        pinInput.setLetterSpacing(0.3f);
        pinInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        pinInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        content.addView(pinInput, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 6));

        error = Ui.textCenter(c, " ", 11f, Ui.DANGER);
        error.setVisibility(View.INVISIBLE);
        content.addView(error, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 6));

        TextView unlock = Ui.darkButton(c, "Desbloquear", v -> attemptUnlock());
        content.addView(unlock, Ui.lpMatchWrap());
        if (message != null && !message.isEmpty()) {
            content.addView(Ui.space(c, 8));
            error.setText(message);
            error.setVisibility(View.VISIBLE);
        }

        pinInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_UNSPECIFIED) {
                attemptUnlock();
                return true;
            }
            return false;
        });
        pinInput.setOnClickListener(v -> {
            if (error != null) error.setVisibility(View.INVISIBLE);
        });

        if (defaultSystem) {
            content.addView(Ui.space(c, 10));
            LinearLayout backRow = Ui.row(c);
            backRow.setGravity(Gravity.CENTER);
            backRow.addView(new GlyphView(c, "fingerprint", 16, Ui.INK));
            TextView back = Ui.textCenter(c, "Usar huella, rostro o bloqueo del teléfono", 10.5f, Ui.INK_SOFT);
            back.setPaintFlags(back.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            back.setPadding(Ui.dp(c, 6), Ui.dp(c, 8), Ui.dp(c, 6), Ui.dp(c, 8));
            back.setOnClickListener(v -> {
                host.vibrate(8);
                hideKeyboard();
                buildSystemBody(null);
                listener.onUseSystemUnlock();
            });
            LinearLayout.LayoutParams blp = Ui.lpWrap();
            blp.setMargins(Ui.dp(c, 6), 0, 0, 0);
            backRow.addView(back, blp);
            content.addView(backRow, Ui.lpWrap());
        }

        content.addView(Ui.space(c, defaultSystem ? 2 : 10));
        TextView recover = Ui.textCenter(c, "¿Olvidaste tu PIN? Usar código de recuperación", 10.5f, Ui.INK_SOFT);
        recover.setPaintFlags(recover.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        recover.setPadding(Ui.dp(c, 8), Ui.dp(c, 9), Ui.dp(c, 8), Ui.dp(c, 9));
        recover.setOnClickListener(v -> showRecoveryDialog());
        content.addView(recover, Ui.lpMatchWrap());
        if (gate) addCancelButton();

        if (focus) {
            root.postDelayed(() -> {
                if (pinInput == null) return;
                try {
                    pinInput.requestFocus();
                    InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(pinInput, InputMethodManager.SHOW_IMPLICIT);
                } catch (Exception ignored) {}
            }, 160);
        }
    }

    private void shakeCard() {
        card.animate().cancel();
        card.setTranslationX(0);
        card.animate().translationX(14).setDuration(55).withEndAction(() ->
                card.animate().translationX(0).setDuration(110).start()).start();
    }

    private void attemptUnlock() {
        if (pinInput == null) return;
        String pin = Ui.str(pinInput);
        if (LockUtil.verifyPin(pin, prefs.pinHash(), prefs.pinSalt())) {
            if (error != null) error.setVisibility(View.INVISIBLE);
            hideKeyboard();
            listener.onUnlocked();
        } else {
            host.vibrate(35);
            pinInput.setText("");
            showError("PIN incorrecto. Inténtalo de nuevo.");
        }
    }

    // ------------------------------------------------------------------
    // Recuperación con código
    // ------------------------------------------------------------------

    private void showRecoveryDialog() {
        GlassView dcard = Ui.sheetCard(c);
        dcard.setRadius(28);
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, "Recuperar acceso", 18f, Ui.INK));
        col.addView(Ui.space(c, 6));
        TextView desc = Ui.text(c, "Escribe tu código de recuperación y crea un PIN nuevo de 4 a 8 números. Al usarlo se generará un código de recuperación nuevo.", 10f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.12f);
        col.addView(desc);
        col.addView(Ui.space(c, 12));

        col.addView(fieldLabel("Código de recuperación"));
        col.addView(Ui.space(c, 5));
        EditText codeEdit = Ui.edit(c, "XXXXX-XXXXX", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        codeEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(15)});
        col.addView(codeEdit, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        col.addView(fieldLabel("PIN nuevo (4 a 8 números)"));
        col.addView(Ui.space(c, 5));
        EditText newPin = Ui.edit(c, "PIN nuevo", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        newPin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        col.addView(newPin, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        col.addView(fieldLabel("Confirmar PIN nuevo"));
        col.addView(Ui.space(c, 5));
        EditText confirmPin = Ui.edit(c, "Repite el PIN", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        confirmPin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        col.addView(confirmPin, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 10));

        TextView err = Ui.text(c, " ", 9.5f, Ui.DANGER);
        err.setVisibility(View.INVISIBLE);
        col.addView(err, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 8));

        LinearLayout btns = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView ok = Ui.darkButton(c, "Cambiar PIN y entrar", v -> {});
        btns.addView(ok);
        col.addView(btns, Ui.lpMatchWrap());
        sv.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dcard.addView(sv, Ui.lpMatchWrap());

        final Dialog dlg = Ui.sheet(host, dcard, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        ok.setOnClickListener(v -> {
            String code = Ui.str(codeEdit);
            String p1 = Ui.str(newPin);
            String p2 = Ui.str(confirmPin);
            err.setVisibility(View.INVISIBLE);
            if (!LockUtil.verifyRecovery(code, prefs.recoveryHash(), prefs.recoverySalt())) {
                err.setText("Código de recuperación incorrecto.");
                err.setVisibility(View.VISIBLE);
                showInlineError(dcard);
                return;
            }
            if (!LockUtil.validPin(p1)) {
                err.setText("El PIN debe tener de 4 a 8 números.");
                err.setVisibility(View.VISIBLE);
                showInlineError(dcard);
                return;
            }
            if (!p1.equals(p2)) {
                err.setText("Los dos PIN no coinciden.");
                err.setVisibility(View.VISIBLE);
                showInlineError(dcard);
                return;
            }
            hideKeyboard();
            String salt = LockUtil.newSaltHex();
            String hash = LockUtil.hashPin(p1, salt);
            prefs.setPin(hash, salt, p1.length());
            String newCode = LockUtil.newRecoveryCode();
            String recSalt = LockUtil.newSaltHex();
            prefs.setRecovery(LockUtil.hashRecovery(newCode, recSalt), recSalt);
            dlg.dismiss();
            host.vibrate(20);
            listener.onUnlocked();
            showNewRecoveryDialog(newCode);
        });
        dlg.show();
    }

    private void showInlineError(View v) {
        v.animate().cancel();
        v.setTranslationX(0);
        v.animate().translationX(12).setDuration(50).withEndAction(() ->
                v.animate().translationX(0).setDuration(100).start()).start();
    }

    private void showNewRecoveryDialog(String code) {
        GlassView dcard = Ui.sheetCard(c);
        dcard.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, "Tu nuevo código de recuperación", 18f, Ui.INK));
        col.addView(Ui.space(c, 8));
        TextView desc = Ui.text(c, "Guárdalo en un lugar seguro y que nadie más lo vea. Si olvidas tu PIN, este código es la única forma de entrar. El código anterior ya no funciona.", 10.5f, Ui.INK_SOFT);
        desc.setLineSpacing(0, 1.12f);
        col.addView(desc);
        col.addView(Ui.space(c, 12));
        TextView codeView = Ui.textCenter(c, code, 24f, Ui.INK);
        codeView.setLetterSpacing(0.12f);
        codeView.setPadding(Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(c, 18));
        g.setColor(0xFFD9FFAF);
        g.setStroke(Ui.dp(c, 1.2f), 0x880B5A3C);
        codeView.setBackground(g);
        codeView.setTextIsSelectable(true);
        col.addView(codeView, Ui.lpMatchWrap());
        col.addView(Ui.space(c, 14));
        TextView ok = Ui.darkButton(c, "Entendido, ya lo guardé", v -> {});
        col.addView(ok, Ui.lpMatchWrap());
        dcard.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, dcard, true);
        dlg.setCanceledOnTouchOutside(false);
        ok.setOnClickListener(v -> dlg.dismiss());
        dlg.show();
    }

    private TextView fieldLabel(String text) {
        TextView tv = Ui.text(c, text, 10.2f, Ui.INK_MUTE);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
            if (pinInput != null) pinInput.clearFocus();
        } catch (Exception ignored) {}
    }
}
