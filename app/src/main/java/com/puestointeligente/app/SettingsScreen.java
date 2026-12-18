package com.puestointeligente.app;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

/** Ajustes: nombre del puesto, catálogo, candado, IA/voz, privacidad. */
public class SettingsScreen {
    private final MainActivity host;
    private final Context c;
    private final Prefs prefs = Prefs.get();
    private final Store store = Store.get();

    private final LinearLayout root;
    private final ScrollView scroll;
    private final EditText appNameEdit;
    private final EditText currencyEdit;
    private final EditText baseUrlEdit;
    private final EditText apiKeyEdit;
    private final EditText modelEdit;
    private final TextView provStatus;
    private boolean testingAi = false;
    private final LinearLayout lockBox;
    private final TextView aiOnlineToggle;
    private final TextView ttsToggle;
    private final TextView hapticToggle;

    public SettingsScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), 0);

        LinearLayout titleRow = Ui.row(c);
        LinearLayout tcol = Ui.column(c);
        TextView title = Ui.text(c, "Ajustes", 24f, Ui.NEON);
        TextView sub = Ui.text(c, "Tu puesto, tu catálogo y tu privacidad", 10.2f, Ui.NEON_DIM);
        tcol.addView(title);
        tcol.addView(Ui.space(c, 3));
        tcol.addView(sub);
        titleRow.addView(tcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(Ui.iconButton(c, "gear", 40, Ui.INK, 0xE6FFFFFF, v -> host.toast("Estás en Ajustes")));
        root.addView(titleRow, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 8));

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout content = Ui.column(c);
        content.setPadding(0, Ui.dp(c, 2), 0, Ui.dp(c, 22));
        scroll.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        int[] s = {0};
        content.addView(sectionHeader("MI PUESTO", "Así se presenta tu negocio dentro de la app"), Ui.lpMatchWrap());

        // ---------------- Mi puesto ----------------
        GlassView shopCard = card();
        LinearLayout shopCol = Ui.column(c);
        shopCol.addView(label("Nombre de la app"));
        shopCol.addView(Ui.space(c, 5));
        appNameEdit = Ui.edit(c, "Puesto Inteligente", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        appNameEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(28)});
        appNameEdit.setText(prefs.appName());
        shopCol.addView(appNameEdit, Ui.lpMatchWrap());
        shopCol.addView(Ui.space(c, 3));
        shopCol.addView(hint("Aparece en la cabecera y en los recibos. El nombre del icono del teléfono no cambia."));
        shopCol.addView(Ui.space(c, 12));

        LinearLayout curRow = Ui.row(c);
        LinearLayout curCol = Ui.column(c);
        curCol.addView(label("Símbolo de moneda"));
        curCol.addView(Ui.space(c, 5));
        currencyEdit = Ui.edit(c, "$", InputType.TYPE_CLASS_TEXT);
        currencyEdit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        currencyEdit.setText(prefs.currency());
        curCol.addView(currencyEdit, Ui.lpMatchWrap());
        LinearLayout.LayoutParams curLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        curLp.setMargins(0, 0, Ui.dp(c, 8), 0);
        curRow.addView(curCol, curLp);
        TextView saveShop = Ui.darkButton(c, "Guardar", v -> saveShop());
        curRow.addView(saveShop);
        shopCol.addView(curRow, Ui.lpMatchWrap());
        shopCol.addView(Ui.space(c, 3));
        shopCol.addView(hint("Ejemplos: $, ₡, S/, Q, L, C$, €."));
        shopCol.addView(Ui.space(c, 12));

        LinearLayout hapRow = Ui.row(c);
        hapticToggle = togglePill(prefs.haptic(), "Activada", "Desactivada", v -> {
            prefs.setHaptic(!prefs.haptic());
            host.vibrate(10);
            refreshToggles();
        });
        hapRow.addView(rowTexts("Vibración al tocar", "Respuesta suave al sumar y restar productos"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hapRow.addView(hapticToggle);
        shopCol.addView(hapRow, Ui.lpMatchWrap());
        shopCard.addView(shopCol, Ui.lpMatchWrap());
        content.addView(shopCard, Ui.lpMatchWrap());

        content.addView(Ui.space(c, 12));
        content.addView(sectionHeader("CATÁLOGO", "Precios, nombres, unidades, iconos, orden y categorías"), Ui.lpMatchWrap());

        // ---------------- Catálogo ----------------
        GlassView catCard = card();
        LinearLayout catCol = Ui.column(c);
        TextView catDesc = Ui.text(c, "Toca un producto para cambiar su precio (por ejemplo, la fresa de $1.00 a $1.50), su nombre, unidad o icono. "
                + "También puedes agregar, borrar, reordenar productos y administrar categorías.", 10.8f, Ui.INK_SOFT);
        catDesc.setLineSpacing(0, 1.14f);
        catCol.addView(catDesc);
        catCol.addView(Ui.space(c, 6));
        TextView catStat = Ui.text(c, store.allActiveProducts().size() + " productos activos · " + store.categories().size() + " categorías", 10.2f, Ui.INK_MUTE);
        catCol.addView(catStat);
        catCol.addView(Ui.space(c, 12));
        LinearLayout catBtns = Ui.row(c);
        TextView openCat = Ui.darkButton(c, "Abrir catálogo", v -> host.navigate("catalog"));
        catBtns.addView(openCat);
        catBtns.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView resetCat = Ui.lightButton(c, "Restablecer ejemplo", v -> confirmResetCatalog());
        catBtns.addView(resetCat);
        catCol.addView(catBtns, Ui.lpMatchWrap());
        catCard.addView(catCol, Ui.lpMatchWrap());
        content.addView(catCard, Ui.lpMatchWrap());

        content.addView(Ui.space(c, 12));
        content.addView(sectionHeader("CANDADO Y PRIVACIDAD", "PIN, huella o rostro, y bloqueo al salir"), Ui.lpMatchWrap());

        // ---------------- Candado ----------------
        lockBox = Ui.column(c);
        content.addView(lockBox, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 12));

        // ---------------- IA y voz ----------------
        content.addView(sectionHeader("IA Y VOZ", "Asistente local ilimitado + IA en línea gratuita opcional"), Ui.lpMatchWrap());
        GlassView aiCard = card();
        LinearLayout aiCol = Ui.column(c);

        LinearLayout localRow = Ui.row(c);
        localRow.addView(rowTexts("Asistente local", "Pedidos, ventas, clientes y ayuda sin internet"), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView freeTag = Ui.textCenter(c, "GRATIS", 9.5f, Ui.NEON);
        freeTag.setPadding(Ui.dp(c, 9), Ui.dp(c, 5), Ui.dp(c, 9), Ui.dp(c, 5));
        freeTag.setBackground(Ui.pill(0xFF073B29, 1, 0x66A8FF7A, c));
        localRow.addView(freeTag);
        aiCol.addView(localRow, Ui.lpMatchWrap());
        aiCol.addView(Ui.space(c, 11));

        LinearLayout onlineRow = Ui.row(c);
        aiOnlineToggle = togglePill(prefs.aiOnline(), "Activada", "Desactivada", v -> {
            prefs.setAiOnline(!prefs.aiOnline());
            host.vibrate(8);
            refreshToggles();
            host.toast(prefs.aiOnline() ? "IA en línea activada" : "IA en línea desactivada");
        });
        onlineRow.addView(rowTexts("IA en línea gratuita", "Para preguntas generales cuando el asistente local no entiende"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        onlineRow.addView(aiOnlineToggle);
        aiCol.addView(onlineRow, Ui.lpMatchWrap());
        aiCol.addView(Ui.space(c, 5));
        aiCol.addView(hint("No necesita cuenta: prueba varios servicios gratuitos (LLM7, Pollinations y AI Horde) y si uno está saturado pasa al siguiente. Si todos fallan, tus comandos de pedidos y la ayuda local siguen funcionando al 100%."));
        aiCol.addView(Ui.space(c, 11));

        LinearLayout ttsRow = Ui.row(c);
        ttsToggle = togglePill(prefs.ttsEnabled(), "Activada", "Desactivada", v -> {
            prefs.setTtsEnabled(!prefs.ttsEnabled());
            host.vibrate(8);
            refreshToggles();
        });
        ttsRow.addView(rowTexts("Leer respuestas por voz", "Habla en español las respuestas que pediste con el micrófono"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ttsRow.addView(ttsToggle);
        aiCol.addView(ttsRow, Ui.lpMatchWrap());
        aiCol.addView(Ui.space(c, 14));
        aiCol.addView(Ui.divider(c));
        aiCol.addView(Ui.space(c, 12));

        aiCol.addView(label("PROVEEDOR PROPIO (OPCIONAL)"));
        aiCol.addView(Ui.space(c, 4));
        aiCol.addView(hint("Compatible con OpenAI (OpenAI, Groq, OpenRouter, DeepSeek, Mistral, Ollama…). Si lo configuras, se usa antes que la IA gratuita. La clave se guarda solo en este teléfono. «Probar» comprueba la conexión; si dejas URL y modelo vacíos, prueba la IA gratuita."));
        aiCol.addView(Ui.space(c, 8));
        baseUrlEdit = Ui.edit(c, "URL base (ej. https://api.openai.com/v1)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        baseUrlEdit.setText(prefs.aiBaseUrl());
        aiCol.addView(baseUrlEdit, Ui.lpMatchWrap());
        aiCol.addView(Ui.space(c, 7));
        modelEdit = Ui.edit(c, "Modelo (ej. gpt-4o-mini)", InputType.TYPE_CLASS_TEXT);
        modelEdit.setText(prefs.aiModel());
        aiCol.addView(modelEdit, Ui.lpMatchWrap());
        aiCol.addView(Ui.space(c, 7));
        apiKeyEdit = Ui.edit(c, "Clave API (opcional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        apiKeyEdit.setText(prefs.aiApiKey());
        aiCol.addView(apiKeyEdit, Ui.lpMatchWrap());
        aiCol.addView(Ui.space(c, 10));
        LinearLayout provBtns = Ui.row(c);
        TextView saveProv = Ui.darkButton(c, "Guardar", v -> saveProvider());
        Ui.textSize(saveProv, 12.6f);
        saveProv.setPadding(Ui.dp(c, 6), Ui.dp(c, 14), Ui.dp(c, 6), Ui.dp(c, 14));
        provBtns.addView(saveProv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        provBtns.addView(new Space(c), new LinearLayout.LayoutParams(Ui.dp(c, 7), 1));
        TextView testProv = Ui.lightButton(c, "Probar", v -> testProvider());
        Ui.textSize(testProv, 12.6f);
        testProv.setPadding(Ui.dp(c, 6), Ui.dp(c, 13), Ui.dp(c, 6), Ui.dp(c, 13));
        provBtns.addView(testProv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        provBtns.addView(new Space(c), new LinearLayout.LayoutParams(Ui.dp(c, 7), 1));
        TextView clearProv = Ui.lightButton(c, "Quitar", v -> {
            prefs.setAiCustom("", "", "");
            baseUrlEdit.setText("");
            apiKeyEdit.setText("");
            modelEdit.setText("");
            testingAi = false;
            hideProvStatus();
            hideKeyboard();
            host.toast("Proveedor propio quitado");
        });
        Ui.textSize(clearProv, 12.6f);
        clearProv.setPadding(Ui.dp(c, 6), Ui.dp(c, 13), Ui.dp(c, 6), Ui.dp(c, 13));
        provBtns.addView(clearProv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        aiCol.addView(provBtns, Ui.lpMatchWrap());

        provStatus = Ui.text(c, "", 10.8f, Ui.INK_SOFT);
        provStatus.setLineSpacing(0, 1.12f);
        provStatus.setVisibility(View.GONE);
        provStatus.setTextIsSelectable(true);
        provStatus.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        LinearLayout.LayoutParams pslp = Ui.lpMatchWrap();
        pslp.setMargins(0, Ui.dp(c, 9), 0, 0);
        aiCol.addView(provStatus, pslp);
        aiCard.addView(aiCol, Ui.lpMatchWrap());
        content.addView(aiCard, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 12));

        // ---------------- Datos y privacidad ----------------
        content.addView(sectionHeader("DATOS Y PRIVACIDAD", "Nada sale de este teléfono"), Ui.lpMatchWrap());
        GlassView privacyCard = card();
        LinearLayout pcol = Ui.column(c);
        pcol.addView(rowTexts("Todo local", "Pedidos, fotos y chat viven solo en este teléfono, en almacenamiento privado de la app. Sin cuentas, sin nube y excluidos de respaldos."), Ui.lpMatchWrap());
        pcol.addView(Ui.space(c, 11));
        pcol.addView(rowTexts("Capturas bloqueadas", "La app oculta su vista previa en recientes y evita capturas de pantalla."), Ui.lpMatchWrap());
        pcol.addView(Ui.space(c, 12));
        LinearLayout dataBtns = Ui.row(c);
        TextView clearChat = Ui.lightButton(c, "Borrar chat", v -> confirmClearChat());
        dataBtns.addView(clearChat);
        dataBtns.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView aboutTag = Ui.textCenter(c, "", 9f, Ui.INK_SOFT);
        try {
            String v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            aboutTag.setText("Versión " + (v == null ? "" : v));
        } catch (Exception ignored) {
            aboutTag.setText("Versión 1.0.4");
        }
        Ui.textSize(aboutTag, 9f);
        aboutTag.setTextColor(Ui.INK_SOFT);
        dataBtns.addView(aboutTag);
        pcol.addView(dataBtns, Ui.lpMatchWrap());
        privacyCard.addView(pcol, Ui.lpMatchWrap());
        content.addView(privacyCard, Ui.lpMatchWrap());
        content.addView(Ui.space(c, 14));
        TextView footer = Ui.textCenter(c, "Hecho con cariño para vendedores de frutas 🍎", 10.2f, Ui.NEON_DIM);
        content.addView(footer, Ui.lpMatchWrap());
        if (s[0] == 0) s[0]++;

        refresh();
    }

    public View view() { return root; }

    public void refresh() {
        if (!appNameEdit.hasFocus()) appNameEdit.setText(prefs.appName());
        if (!currencyEdit.hasFocus()) currencyEdit.setText(prefs.currency());
        if (!baseUrlEdit.hasFocus()) baseUrlEdit.setText(prefs.aiBaseUrl());
        if (!modelEdit.hasFocus()) modelEdit.setText(prefs.aiModel());
        if (!apiKeyEdit.hasFocus()) apiKeyEdit.setText(prefs.aiApiKey());
        refreshToggles();
        rebuildLockSection();
        if (!testingAi) hideProvStatus();
    }

    private void refreshToggles() {
        styleToggle(hapticToggle, prefs.haptic(), "Activada", "Desactivada");
        styleToggle(aiOnlineToggle, prefs.aiOnline(), "Activada", "Desactivada");
        styleToggle(ttsToggle, prefs.ttsEnabled(), "Activada", "Desactivada");
    }

    private void rebuildLockSection() {
        lockBox.removeAllViews();
        GlassView lockCard = card();
        LinearLayout col = Ui.column(c);
        boolean on = prefs.lockEnabled();

        if (!on) {
            col.addView(rowTexts("Bloquear la app", "Desactivado · cualquiera puede abrir la app"), Ui.lpMatchWrap());
            col.addView(Ui.space(c, 10));
            TextView enable = Ui.darkButton(c, "Activar candado", v -> host.openPinSetup());
            col.addView(enable, Ui.lpMatchWrap());
            col.addView(Ui.space(c, 8));
            col.addView(hint("Al activarlo desbloqueas con la huella, el rostro o el PIN/patrón de tu teléfono. "
                    + "Creas además un PIN de respaldo de 4 a 8 números y un código de recuperación. "
                    + "La app se bloquea al salir, oculta su vista previa en recientes y pide desbloqueo para entrar a Fotos."));
        } else {
            col.addView(hint("Con el candado activo, entrar a Fotos también pide tu huella, rostro o PIN del teléfono."));
            col.addView(Ui.space(c, 11));
            boolean sysOn = prefs.systemUnlock();
            boolean deviceLock = host.hasDeviceLock();
            boolean modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
            String sysDesc;
            if (!modern) sysDesc = "Necesita Android 9 o superior; se usa el PIN de la app";
            else if (!deviceLock) sysDesc = "Configura huella, rostro o PIN/patrón en tu teléfono";
            else if (sysOn) sysDesc = "Huella, rostro o PIN/patrón de tu teléfono";
            else sysDesc = "Desactivado · se usa solo el PIN de la app";

            LinearLayout sysRow = Ui.row(c);
            sysRow.addView(rowTexts("Bloqueo del teléfono", sysDesc),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView sysToggle = togglePill(sysOn, "Activado", "Desactivado", v -> host.toggleSystemUnlock());
            if (!modern || !deviceLock) sysToggle.setAlpha(0.5f);
            sysRow.addView(sysToggle);
            col.addView(sysRow, Ui.lpMatchWrap());

            col.addView(Ui.space(c, 11));
            LinearLayout pinRow = Ui.row(c);
            pinRow.addView(rowTexts("PIN de la app", "Respaldo de " + prefs.pinLength()
                            + " números · cámbialo cuando quieras"),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            pinRow.addView(Ui.lightButton(c, "Cambiar", v -> host.openPinSetup()));
            col.addView(pinRow, Ui.lpMatchWrap());

            col.addView(Ui.space(c, 11));
            LinearLayout leaveRow = Ui.row(c);
            leaveRow.addView(rowTexts("Bloquear al salir", "Pide desbloqueo cada vez que vuelves a la app"),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            leaveRow.addView(togglePill(prefs.lockOnLeave(), "Activado", "Desactivado", v -> {
                prefs.setLockOnLeave(!prefs.lockOnLeave());
                host.vibrate(8);
                rebuildLockSection();
            }));
            col.addView(leaveRow, Ui.lpMatchWrap());

            col.addView(Ui.space(c, 11));
            LinearLayout recRow = Ui.row(c);
            recRow.addView(rowTexts("Código de recuperación", "Úsalo si olvidas tu PIN. Al regenerarlo, el anterior deja de servir."),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            recRow.addView(Ui.lightButton(c, "Regenerar", v -> host.resetRecoveryCode()));
            col.addView(recRow, Ui.lpMatchWrap());

            col.addView(Ui.space(c, 12));
            col.addView(Ui.divider(c));
            col.addView(Ui.space(c, 11));
            LinearLayout offRow = Ui.row(c);
            offRow.addView(rowTexts("Quitar candado", "Desactiva el PIN y el bloqueo del teléfono en la app"),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView offBtn = Ui.textCenter(c, "Quitar", 12.5f, Ui.DANGER);
            offBtn.setPadding(Ui.dp(c, 16), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 10));
            offBtn.setBackground(Ui.ripple(Ui.pill(0x33B3261E, 1, 0x66B3261E, c), 0x33B3261E));
            offBtn.setOnClickListener(v -> host.disableLockWithConfirm());
            offRow.addView(offBtn);
            col.addView(offRow, Ui.lpMatchWrap());
        }
        lockCard.addView(col, Ui.lpMatchWrap());
        lockBox.addView(lockCard, Ui.lpMatchWrap());
    }

    // ------------------------------------------------------------------
    // Acciones
    // ------------------------------------------------------------------

    private void saveShop() {
        String name = Ui.str(appNameEdit);
        if (name.isEmpty()) name = "Puesto Inteligente";
        String cur = Ui.str(currencyEdit);
        if (cur.isEmpty()) cur = "$";
        if (cur.length() > 3) cur = cur.substring(0, 3);
        prefs.setAppName(name);
        prefs.setCurrency(cur);
        appNameEdit.setText(prefs.appName());
        currencyEdit.setText(prefs.currency());
        hideKeyboard();
        host.vibrate(14);
        host.toast("Guardado: " + prefs.appName());
        host.refreshAll();
    }

    private static String normalizeBase(String raw) {
        String b = raw == null ? "" : raw.trim();
        if (b.isEmpty()) return "";
        if (!b.contains("://")) b = "https://" + b;
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        return b;
    }

    private static boolean looksLikeUrl(String b) {
        String l = b == null ? "" : b.toLowerCase(java.util.Locale.ROOT);
        if (!l.startsWith("http://") && !l.startsWith("https://")) return false;
        int idx = l.indexOf("://");
        String rest = l.substring(idx + 3);
        return !rest.isEmpty() && !rest.startsWith("/");
    }

    private static String snippet(String s, int max) {
        String t = s == null ? "" : s.replaceAll("\\s+", " ").trim();
        if (t.length() > max) t = t.substring(0, Math.max(0, max - 1)) + "…";
        return t;
    }

    private void showProvStatus(String msg, int mode) {
        provStatus.setVisibility(View.VISIBLE);
        provStatus.setText(msg);
        int color = mode == 2 ? Ui.DANGER : mode == 1 ? 0xFF0B5A3C : Ui.INK_SOFT;
        int bg = mode == 2 ? 0x1FB3261E : mode == 1 ? 0x1F0B5A3C : 0x1406150F;
        provStatus.setTextColor(color);
        provStatus.setBackground(Ui.roundRect(bg, 16, 1f, 0x33FFFFFF, c));
    }

    private void hideProvStatus() {
        if (provStatus == null) return;
        provStatus.setVisibility(View.GONE);
        provStatus.setText("");
    }

    private void saveProvider() {
        String base = normalizeBase(Ui.str(baseUrlEdit));
        String model = Ui.str(modelEdit);
        String key = Ui.str(apiKeyEdit);
        if (base.isEmpty() && model.isEmpty()) {
            prefs.setAiCustom("", "", "");
            baseUrlEdit.setText("");
            apiKeyEdit.setText("");
            modelEdit.setText("");
            hideProvStatus();
            hideKeyboard();
            host.toast("Proveedor propio vacío: se usará la IA gratuita");
            return;
        }
        if (base.isEmpty() || model.isEmpty()) {
            host.toast("Escribe la URL base y el modelo");
            return;
        }
        if (!looksLikeUrl(base)) {
            host.toast("URL no válida. Ejemplo: https://api.openai.com/v1");
            return;
        }
        prefs.setAiCustom(base, key, model);
        baseUrlEdit.setText(base);
        hideKeyboard();
        host.vibrate(12);
        host.toast("Proveedor guardado. Toca «Probar» para comprobarlo.");
        showProvStatus("Guardado. Toca «Probar» para comprobar la conexión con tu proveedor.", 0);
    }

    private void testProvider() {
        if (testingAi) return;
        String base = normalizeBase(Ui.str(baseUrlEdit));
        String model = Ui.str(modelEdit);
        String key = Ui.str(apiKeyEdit);
        hideKeyboard();
        if (base.isEmpty() && model.isEmpty()) {
            testingAi = true;
            host.vibrate(8);
            showProvStatus("Probando la IA gratuita (puede tardar unos segundos)…", 0);
            AiClient.testFree(result -> {
                testingAi = false;
                if (result != null && result.text != null) {
                    String svc = result.service == null ? "servicio gratuito" : result.service;
                    showProvStatus("✓ IA gratuita funcionando (" + svc + "). Respondió: «"
                            + snippet(result.text, 90) + "»", 1);
                    host.vibrate(12);
                } else {
                    String d = result == null ? "sin respuesta" : (result.details != null && !result.details.isEmpty() ? result.details : result.error);
                    showProvStatus("✗ La IA gratuita no respondió.\n" + (d == null ? "sin detalle" : d), 2);
                    host.vibrate(16);
                }
            });
            return;
        }
        if (base.isEmpty() || model.isEmpty()) {
            host.toast("Escribe la URL base y el modelo");
            return;
        }
        if (!looksLikeUrl(base)) {
            host.toast("URL no válida. Ejemplo: https://api.openai.com/v1");
            return;
        }
        testingAi = true;
        host.vibrate(8);
        showProvStatus("Probando tu proveedor…", 0);
        AiClient.testCustom(base, key, model, result -> {
            testingAi = false;
            if (result != null && result.text != null) {
                showProvStatus("✓ Conectado con " + model + ". Respondió: «"
                        + snippet(result.text, 90) + "»", 1);
                host.vibrate(12);
            } else {
                String d = result == null ? "sin respuesta" : (result.details != null && !result.details.isEmpty() ? result.details : result.error);
                showProvStatus("✗ No se pudo conectar con tu proveedor.\n" + (d == null ? "sin detalle" : d), 2);
                host.vibrate(16);
            }
        });
    }

    private void confirmResetCatalog() {
        confirm("¿Restablecer catálogo?", "Se reemplazarán los productos y categorías actuales por los 40 productos de ejemplo (precio $1.00). "
                + "Tus pedidos guardados no se tocan.", "Restablecer", () -> {
            store.resetCatalog();
            host.vibrate(16);
            host.toast("Catálogo de ejemplo restablecido");
            host.refreshAll();
        });
    }

    private void confirmClearChat() {
        confirm("¿Borrar el chat?", "Se eliminarán las conversaciones guardadas con el asistente. Tus pedidos y fotos no se tocan.", "Borrar chat", () -> {
            store.clearChat();
            host.onChatCleared();
            host.toast("Chat borrado");
        });
    }

    private void confirm(String title, String msg, String action, Runnable onYes) {
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, title, 18f, Ui.INK));
        col.addView(Ui.space(c, 8));
        TextView m = Ui.text(c, msg, 11f, Ui.INK_SOFT);
        m.setLineSpacing(0, 1.12f);
        col.addView(m);
        col.addView(Ui.space(c, 16));
        LinearLayout btnRow = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        btnRow.addView(cancel);
        btnRow.addView(new Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView ok = Ui.darkButton(c, action, v -> {});
        btnRow.addView(ok);
        col.addView(btnRow, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final Dialog dlg = Ui.sheet(host, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        ok.setOnClickListener(v -> {
            dlg.dismiss();
            onYes.run();
        });
        dlg.show();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
            appNameEdit.clearFocus();
            currencyEdit.clearFocus();
            baseUrlEdit.clearFocus();
            modelEdit.clearFocus();
            apiKeyEdit.clearFocus();
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------
    // Constructores visuales
    // ------------------------------------------------------------------

    private View sectionHeader(String title, String subtitle) {
        LinearLayout col = Ui.column(c);
        col.setPadding(Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 6));
        TextView t = Ui.text(c, title, 12.5f, Ui.NEON);
        t.setLetterSpacing(0.12f);
        TextView s = Ui.text(c, subtitle, 10.2f, Ui.NEON_DIM);
        col.addView(t);
        col.addView(Ui.space(c, 2));
        col.addView(s);
        return col;
    }

    private GlassView card() {
        GlassView g = new GlassView(c);
        g.setRadius(24);
        g.setGlassColors(0xF2F7FFF2, 0xE0D3F4DD);
        g.setPadding(Ui.dp(c, 14), Ui.dp(c, 13), Ui.dp(c, 14), Ui.dp(c, 13));
        return g;
    }

    private TextView label(String text) {
        TextView tv = Ui.text(c, text, 10.5f, Ui.INK_MUTE);
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    private TextView hint(String text) {
        TextView tv = Ui.text(c, text, 10.2f, Ui.INK_SOFT);
        tv.setLineSpacing(0, 1.12f);
        return tv;
    }

    private LinearLayout rowTexts(String title, String subtitle) {
        LinearLayout col = Ui.column(c);
        TextView t = Ui.text(c, title, 12.5f, Ui.INK);
        TextView s = Ui.text(c, subtitle, 10.2f, Ui.INK_SOFT);
        s.setLineSpacing(0, 1.1f);
        col.addView(t);
        col.addView(Ui.space(c, 3));
        col.addView(s);
        return col;
    }

    private TextView togglePill(boolean on, String onLabel, String offLabel, View.OnClickListener click) {
        TextView tv = Ui.textCenter(c, on ? onLabel : offLabel, 10.5f, on ? Ui.NEON : Ui.INK);
        tv.setPadding(Ui.dp(c, 13), Ui.dp(c, 9), Ui.dp(c, 13), Ui.dp(c, 9));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setElevation(Ui.dp(c, 1));
        tv.setOnClickListener(click);
        styleToggle(tv, on, onLabel, offLabel);
        return tv;
    }

    private void styleToggle(TextView tv, boolean on, String onLabel, String offLabel) {
        if (tv == null) return;
        tv.setText(on ? onLabel : offLabel);
        tv.setTextColor(on ? Ui.NEON : Ui.INK);
        GradientDrawable g;
        if (on) {
            g = Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 100, 1f, 0x99A8FF7A, c,
                    GradientDrawable.Orientation.TOP_BOTTOM);
        } else {
            g = Ui.gradient(new int[]{0xE6FFFFFF, 0xC8D7F5DF}, 100, 1f, 0x99FFFFFF, c,
                    GradientDrawable.Orientation.TOP_BOTTOM);
        }
        tv.setBackground(Ui.ripple(g, 0x4406150F));
    }
}
