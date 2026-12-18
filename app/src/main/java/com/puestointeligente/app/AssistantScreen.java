package com.puestointeligente.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.puestointeligente.app.Models.ChatMsg;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Asistente: chat con cerebro local, voz en español, TTS y respaldo de IA gratuita en línea. */
public class AssistantScreen {
    private final MainActivity host;
    private final Context c;
    private final Store store = Store.get();
    private final Prefs prefs = Prefs.get();
    private final LocalBrain brain;

    private final LinearLayout root;
    private final LinearLayout chatBox;
    private final ScrollView chatScroll;
    private final EditText input;
    private final FrameLayout micSlot;
    private final FrameLayout ttsSlot;
    private final TextView listenPill;
    private final LinearLayout quickRow;

    private SpeechRecognizer recognizer;
    private boolean listening = false;
    private boolean thinking = false;
    private boolean destroyed = false;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingSpeech = null;

    public AssistantScreen(MainActivity host) {
        this.host = host;
        this.c = host;
        brain = new LocalBrain(new LocalBrain.Host() {
            @Override public void onBrainChanged() { /* el host refresca otras pantallas */ }
            @Override public void onBrainNavigate(String screen) { }
        });

        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), 0);

        // Encabezado
        LinearLayout header = Ui.row(c);
        LinearLayout titleCol = Ui.column(c);
        TextView title = Ui.text(c, "Asistente", 26f, Ui.NEON);
        TextView sub = Ui.text(c, "Voz y chat · pedidos locales", 10.4f, Ui.NEON_DIM);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(title);
        titleCol.addView(Ui.space(c, 3));
        titleCol.addView(sub);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ttsSlot = new FrameLayout(c);
        header.addView(ttsSlot, Ui.lp(Ui.dp(c, 46), Ui.dp(c, 46)));
        header.addView(Ui.space(c, 7));
        header.addView(Ui.iconButton(c, "trash", 46, Ui.INK, 0xCCFFFFFF, v -> confirmClearChat()));
        root.addView(header, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 8));

        // Aviso de escucha
        listenPill = Ui.textCenter(c, "● Escuchando… habla ahora", 11.5f, Ui.NEON);
        listenPill.setPadding(Ui.dp(c, 14), Ui.dp(c, 9), Ui.dp(c, 14), Ui.dp(c, 9));
        GradientDrawable pillBg = Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 100, 1, 0x99A8FF7A, c,
                GradientDrawable.Orientation.TOP_BOTTOM);
        listenPill.setBackground(pillBg);
        listenPill.setVisibility(View.GONE);
        LinearLayout.LayoutParams lplp = Ui.lpMatchWrap();
        lplp.setMargins(0, 2, 0, 4);
        root.addView(listenPill, lplp);

        // Chat
        chatScroll = new ScrollView(c);
        chatScroll.setFillViewport(true);
        chatScroll.setClipToPadding(false);
        chatScroll.setVerticalScrollBarEnabled(false);
        chatScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chatBox = Ui.column(c);
        chatBox.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 10));
        chatScroll.addView(chatBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(chatScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Sugerencias rápidas
        HorizontalScrollView quickScroll = new HorizontalScrollView(c);
        quickScroll.setHorizontalScrollBarEnabled(false);
        quickScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        quickScroll.setClipToPadding(false);
        quickRow = Ui.row(c);
        quickRow.setPadding(Ui.dp(c, 1), Ui.dp(c, 7), Ui.dp(c, 1), Ui.dp(c, 7));
        String[] chips = {
                "¿Cuánto va el pedido?", "¿Cuánto vendí hoy?", "¿Quién me debe?", "¿Qué productos hay?",
                "¿Cómo cambio un precio?", "¿Cómo activo el candado?", "Nuevo pedido para…"
        };
        for (int i = 0; i < chips.length; i++) {
            final String chipText = chips[i];
            TextView chip = Ui.chip(c, chipText, false, v -> onQuickChip(chipText));
            Ui.textSize(chip, 12.6f);
            chip.setPadding(Ui.dp(c, 18), Ui.dp(c, 11), Ui.dp(c, 18), Ui.dp(c, 11));
            chip.setMinHeight(Ui.dp(c, 48));
            LinearLayout.LayoutParams lp = Ui.lpWrap();
            if (i > 0) lp.setMargins(Ui.dp(c, 7), 0, 0, 0);
            quickRow.addView(chip, lp);
        }
        quickScroll.addView(quickRow);
        root.addView(quickScroll, Ui.lpMatchWrap());

        // Entrada
        GlassView inputBar = new GlassView(c);
        inputBar.setRadius(30);
        inputBar.setGlassColors(0xF7FBFFF6, 0xE6D7F6E0);
        inputBar.setPadding(Ui.dp(c, 7), Ui.dp(c, 6), Ui.dp(c, 7), Ui.dp(c, 6));
        LinearLayout inputRow = Ui.row(c);
        input = Ui.editPlain(c, "Escribe o pide algo…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        Ui.textSize(input, 15f);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(Ui.dp(c, 14), Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12));
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                submit(Ui.str(input), false);
                return true;
            }
            return false;
        });
        inputRow.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        micSlot = new FrameLayout(c);
        inputRow.addView(micSlot, Ui.lp(Ui.dp(c, 48), Ui.dp(c, 48)));
        inputRow.addView(Ui.space(c, 6));
        FrameLayout send = Ui.iconButton(c, "send", 48, Ui.NEON, 0xFF0B5A3C, v -> submit(Ui.str(input), false));
        inputRow.addView(send, Ui.lp(Ui.dp(c, 48), Ui.dp(c, 48)));
        inputBar.addView(inputRow, Ui.lpMatchWrap());
        LinearLayout.LayoutParams iblp = Ui.lpMatchWrap();
        iblp.setMargins(0, 0, 0, Ui.dp(c, 4));
        root.addView(inputBar, iblp);

        setMicUi(false);
        refreshTtsUi();
        renderChat();
    }

    public View view() { return root; }

    public void refresh() {
        renderChat();
        refreshTtsUi();
    }

    // ------------------------------------------------------------------
    // Chat
    // ------------------------------------------------------------------

    private void renderChat() {
        chatBox.removeAllViews();
        List<ChatMsg> msgs = store.chatHistory();
        if (msgs.isEmpty()) {
            addBubble("assistant", "¡Hola! Soy tu asistente de " + prefs.appName() + ". "
                    + "Puedes tocar el micrófono y decirme cosas como «3 manzanas verdes y 2 fresas», «quita 1 fresa», "
                    + "«nuevo pedido para Ana», «cuánto va el pedido» o «cuánto vendí hoy». "
                    + "También entiendo ventas, deudas, clientes y ayuda de la app sin internet. "
                    + "Para preguntas generales uso IA en línea gratuita; si quieres usar tu propia IA, configúrala en Ajustes → IA y voz.", false);
        }
        for (ChatMsg m : msgs) addBubble(m.role, m.content, false);
        if (thinking) addBubble("assistant", "Pensando…", true);
        scrollToBottom();
    }

    private void addBubble(String role, String text, boolean typing) {
        boolean user = "user".equals(role);
        final String body = text == null ? "" : text;
        LinearLayout row = Ui.row(c);
        row.setGravity(user ? Gravity.RIGHT : Gravity.LEFT);
        TextView tv = Ui.text(c, body, 12.8f, user ? Ui.NEON : Ui.INK);
        tv.setLineSpacing(0, 1.18f);
        tv.setPadding(Ui.dp(c, 15), Ui.dp(c, 12), Ui.dp(c, 15), Ui.dp(c, 12));
        tv.setMaxWidth((int) (c.getResources().getDisplayMetrics().widthPixels * 0.86f));
        tv.setMaxLines(90);
        if (user) {
            GradientDrawable bg = Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 24, 1, 0x66A8FF7A, c,
                    GradientDrawable.Orientation.TOP_BOTTOM);
            tv.setBackground(bg);
            tv.setElevation(Ui.dp(c, 1));
        } else {
            GradientDrawable bg = Ui.gradient(new int[]{0xF7FFFFFF, 0xE0D7F6E0}, 24, 1, 0x99FFFFFF, c,
                    GradientDrawable.Orientation.TOP_BOTTOM);
            tv.setBackground(bg);
            tv.setElevation(Ui.dp(c, 1));
        }
        if (!typing) {
            tv.setOnLongClickListener(v -> {
                try {
                    ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Asistente", body));
                    host.toast("Texto copiado");
                } catch (Exception ignored) {}
                return true;
            });
        }
        row.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams rlp = Ui.lpMatchWrap();
        rlp.setMargins(0, Ui.dp(c, 5), 0, Ui.dp(c, 5));
        chatBox.addView(row, rlp);
    }

    private void scrollToBottom() {
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void appendAndRender(String role, String text) {
        store.addChat(role, text);
        renderChat();
    }

    private void onQuickChip(String chip) {
        host.vibrate(8);
        if (chip.startsWith("Nuevo pedido para")) {
            input.setText("Nuevo pedido para ");
            input.setSelection(input.getText().length());
            input.requestFocus();
            try {
                InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            } catch (Exception ignored) {}
        } else {
            submit(chip, false);
        }
    }

    private void submit(String raw, boolean viaVoice) {
        final String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) {
            if (viaVoice) host.toast("No escuché nada. Intenta de nuevo.");
            return;
        }
        if (thinking) {
            host.toast("Espera a que termine la respuesta anterior");
            return;
        }
        listening = false;
        setMicUi(false);
        listenPill.setVisibility(View.GONE);
        input.setText("");
        hideKeyboard();

        appendAndRender("user", text);
        LocalBrain.Reply reply = brain.handle(text);
        if (reply.handled) {
            appendAndRender("assistant", reply.text);
            if (reply.changed) host.onBrainDataChanged();
            if (viaVoice) speakIfEnabled(reply.text);
            if (reply.navigate != null) {
                final String dest = reply.navigate;
                root.postDelayed(() -> host.navigate(dest), 320);
            }
            return;
        }

        if (!prefs.aiOnline()) {
            String msg = "La IA en línea está desactivada (Ajustes → IA y voz). Aun así funciono sin internet para pedidos, ventas, clientes y ayuda: "
                    + "prueba «3 manzanas verdes y 2 fresas», «cuánto va el pedido», «cuánto vendí hoy» o «cómo cambio un precio».";
            appendAndRender("assistant", msg);
            if (viaVoice) speakIfEnabled(msg);
            return;
        }

        thinking = true;
        renderChat();
        List<ChatMsg> all = store.chatHistory();
        List<String> history = new ArrayList<>();
        int end = Math.max(0, all.size() - 1); // excluir el mensaje actual, que se envía como prompt
        for (int i = 0; i < end; i++) {
            ChatMsg m = all.get(i);
            history.add(("user".equals(m.role) ? "U: " : "A: ") + m.content);
        }
        AiClient.ask(text, history, true, result -> {
            thinking = false;
            String out;
            if (result != null && result.text != null && !result.text.trim().isEmpty()) {
                out = result.text.trim();
            } else {
                String why = result == null || result.error == null ? "" : result.error.trim();
                if (why.endsWith(".")) why = why.substring(0, why.length() - 1);
                out = "No pude conectar con la IA en línea." + (why.isEmpty() ? "" : " Motivo: " + why + ".")
                        + " Revisa tu conexión o tu proveedor en Ajustes → IA y voz (botón «Probar»). "
                        + "Mientras tanto, lo local sigue funcionando sin conexión: «3 manzanas verdes y 2 fresas», "
                        + "«cuánto vendí hoy», «quién me debe» o «cómo activo el candado».";
            }
            appendAndRender("assistant", out);
            if (viaVoice) speakIfEnabled(out);
        });
    }

    private void confirmClearChat() {
        GlassView card = Ui.sheetCard(c);
        card.setRadius(28);
        LinearLayout col = Ui.column(c);
        col.addView(Ui.text(c, "¿Borrar el chat?", 18f, Ui.INK));
        col.addView(Ui.space(c, 8));
        TextView msg = Ui.text(c, "Se eliminarán las conversaciones guardadas con el asistente. Tus pedidos y fotos no se tocan.", 11f, Ui.INK_SOFT);
        msg.setLineSpacing(0, 1.12f);
        col.addView(msg);
        col.addView(Ui.space(c, 16));
        LinearLayout btns = Ui.row(c);
        TextView cancel = Ui.lightButton(c, "Cancelar", v -> {});
        btns.addView(cancel);
        btns.addView(new android.widget.Space(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView ok = Ui.darkButton(c, "Borrar chat", v -> {});
        btns.addView(ok);
        col.addView(btns, Ui.lpMatchWrap());
        card.addView(col, Ui.lpMatchWrap());
        final android.app.Dialog dlg = Ui.sheet(host, card, true);
        cancel.setOnClickListener(v -> dlg.dismiss());
        ok.setOnClickListener(v -> {
            dlg.dismiss();
            store.clearChat();
            thinking = false;
            host.vibrate(14);
            host.toast("Chat borrado");
            renderChat();
        });
        dlg.show();
    }

    // ------------------------------------------------------------------
    // Voz: reconocimiento
    // ------------------------------------------------------------------

    private void setMicUi(boolean isListening) {
        micSlot.removeAllViews();
        FrameLayout btn = Ui.iconButton(c, isListening ? "stop" : "mic", 48,
                isListening ? 0xFFB3261E : Ui.NEON,
                isListening ? 0xFFD9FFAF : 0xFF0B5A3C,
                v -> onMicTap());
        micSlot.addView(btn, new FrameLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
    }

    private void onMicTap() {
        host.vibrate(12);
        if (listening) {
            stopListening();
        } else {
            startListeningFlow();
        }
    }

    public void startVoiceShortcut() {
        root.postDelayed(this::startListeningFlow, 250);
    }

    private void startListeningFlow() {
        if (destroyed) return;
        if (!SpeechRecognizer.isRecognitionAvailable(c)) {
            host.toast("El reconocimiento de voz no está disponible en este teléfono. Puedes escribir tu pedido.");
            return;
        }
        if (c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            host.requestMicPermission(this::startListeningNow);
            return;
        }
        startListeningNow();
    }

    private void startListeningNow() {
        if (destroyed) return;
        if (c.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            host.toast("Permiso de micrófono denegado. Actívalo en Ajustes del teléfono.");
            return;
        }
        ensureRecognizer();
        if (recognizer == null) {
            host.toast("El reconocimiento de voz no está disponible en este teléfono.");
            return;
        }
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.getPackageName());
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla en español");
            input.setText("");
            hideKeyboard();
            recognizer.startListening(intent);
            listening = true;
            listenPill.setText("● Escuchando… habla ahora");
            listenPill.setVisibility(View.VISIBLE);
            setMicUi(true);
            scrollToBottom();
        } catch (Exception e) {
            listening = false;
            setMicUi(false);
            listenPill.setVisibility(View.GONE);
            host.toast("No se pudo iniciar el micrófono. Intenta de nuevo.");
        }
    }

    private void ensureRecognizer() {
        if (recognizer != null) return;
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(host);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {
                    if (listening) listenPill.setText("● Escuchando… habla ahora");
                }
                @Override public void onBeginningOfSpeech() {
                    if (listening) listenPill.setText("● Te escucho…");
                }
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {
                    if (listening) listenPill.setText("● Procesando lo que dijiste…");
                }
                @Override public void onError(int error) {
                    boolean was = listening;
                    listening = false;
                    setMicUi(false);
                    listenPill.setVisibility(View.GONE);
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        if (was) host.toast("No te escuché. Toca el micrófono e intenta otra vez.");
                    } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        host.requestMicPermission(AssistantScreen.this::startListeningNow);
                    } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                        host.toast("El servicio de voz no tiene conexión. Puedes escribir tu pedido.");
                    } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        host.toast("El micrófono está ocupado. Intenta de nuevo.");
                    } else if (error == SpeechRecognizer.ERROR_AUDIO) {
                        host.toast("No se pudo usar el micrófono.");
                    }
                }
                @Override public void onResults(Bundle results) {
                    boolean was = listening;
                    listening = false;
                    setMicUi(false);
                    listenPill.setVisibility(View.GONE);
                    if (!was) return;
                    ArrayList<String> list = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) {
                        String best = list.get(0);
                        if (best != null && !best.trim().isEmpty()) {
                            if (input.getText().length() > 0) input.setText("");
                            submit(best, true);
                        }
                    }
                }
                @Override public void onPartialResults(Bundle partialResults) {
                    if (!listening) return;
                    ArrayList<String> list = partialResults == null ? null : partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty() && list.get(0) != null) {
                        String part = list.get(0);
                        input.setText(part);
                        input.setSelection(input.getText().length());
                    }
                }
                @Override public void onEvent(int eventType, Bundle params) {}
            });
        } catch (Exception e) {
            recognizer = null;
        }
    }

    public void stopListening() {
        if (listening && recognizer != null) {
            try { recognizer.stopListening(); } catch (Exception ignored) {}
        }
        listening = false;
        if (micSlot != null) setMicUi(false);
        if (listenPill != null) listenPill.setVisibility(View.GONE);
    }

    /** Corta el micrófono sin entregar resultado (al cambiar de pantalla o abrir un diálogo). */
    public void cancelListening() {
        if (listening && recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) {}
        }
        listening = false;
        if (micSlot != null) setMicUi(false);
        if (listenPill != null) listenPill.setVisibility(View.GONE);
    }

    // ------------------------------------------------------------------
    // Voz: TTS
    // ------------------------------------------------------------------

    private void refreshTtsUi() {
        ttsSlot.removeAllViews();
        boolean on = prefs.ttsEnabled();
        FrameLayout btn = Ui.iconButton(c, on ? "volume" : "volume_off", 46, Ui.INK, 0xCCFFFFFF, v -> {
            prefs.setTtsEnabled(!prefs.ttsEnabled());
            host.vibrate(8);
            refreshTtsUi();
            host.toast(prefs.ttsEnabled() ? "Voz activada" : "Voz desactivada");
        });
        ttsSlot.addView(btn, new FrameLayout.LayoutParams(Ui.dp(c, 46), Ui.dp(c, 46)));
    }

    private void ensureTts() {
        if (tts != null) return;
        try {
            tts = new TextToSpeech(c.getApplicationContext(), status -> {
                if (status == TextToSpeech.SUCCESS) {
                    try {
                        int res = tts.setLanguage(new Locale("es", "ES"));
                        ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED;
                        if (ttsReady) {
                            tts.setSpeechRate(1.02f);
                            tts.setPitch(1.0f);
                            if (pendingSpeech != null) {
                                String s = pendingSpeech;
                                pendingSpeech = null;
                                speakNow(s);
                            }
                        }
                    } catch (Exception ignored) {}
                }
            });
        } catch (Exception e) {
            tts = null;
        }
    }

    private void speakIfEnabled(String text) {
        if (!prefs.ttsEnabled() || text == null || text.trim().isEmpty()) return;
        ensureTts();
        if (tts == null) return;
        if (!ttsReady) {
            pendingSpeech = text;
            return;
        }
        speakNow(text);
    }

    private void speakNow(String text) {
        if (tts == null) return;
        String clean = text.replace("•", " ").replace("*", "").replace("#", " ").replace("✔", " ")
                .replace("→", ", ").replaceAll("\\s+", " ").trim();
        if (clean.isEmpty()) return;
        if (clean.length() > 3800) clean = clean.substring(0, 3800);
        try {
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "puesto_" + System.currentTimeMillis());
        } catch (Exception ignored) {}
    }

    public void onHostStop() {
        cancelListening();
        try {
            if (tts != null) tts.stop();
        } catch (Exception ignored) {}
    }

    public void shutdown() {
        destroyed = true;
        cancelListening();
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Exception ignored) {}
            tts = null;
        }
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
            input.clearFocus();
        } catch (Exception ignored) {}
    }
}
