package com.puestointeligente.app;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Puente a la IA en línea gratuita. Solo se envía la pregunta cuando el cerebro local no pudo
 * resolverla. Cadena: proveedor propio (opcional) → LLM7 gratis sin cuenta → Pollinations gratis.
 * Si todo falla, devuelve null y la app responde con la ayuda local.
 */
public final class AiClient {
    private AiClient() {}

    public interface Callback {
        void onResult(String text, String provider);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final String SYSTEM_PROMPT =
            "Eres el asistente de Puesto Inteligente, una app Android privada para vender frutas y contar pedidos rápido. " +
            "Responde en español claro, amable y breve (máximo 5 líneas), sin markdown, sin asteriscos y sin tablas. " +
            "Datos de la app: se tocan los productos para sumar y la cantidad verde para restar; «Nuevo pedido» pide el nombre del cliente; " +
            "«Cobrar» permite guardar pagado o pendiente y calcular el vuelto. El catálogo se edita en Ajustes → Catálogo (precios, nombres, agregar, borrar, ordenar y categorías). " +
            "Los pedidos guardados están en la pestaña Pedidos: buscar por cliente, ver detalle, editar, repetir, marcar pagado, compartir recibo o eliminar. " +
            "Las fotos y videos se toman con la cámara propia en la pestaña Fotos, quedan guardados en privado solo en el teléfono (nunca en la galería ni en internet) y con el candado activo piden tu huella, rostro o PIN del teléfono para entrar. " +
            "La calculadora (botón «Calculadora» arriba del catálogo) sirve para contar bandejas o bolsas por precio, ver el total y pasar la cuenta al pedido actual. " +
            "El candado se activa en Ajustes → Candado y privacidad con contraseña de 4 a 8 números, código de recuperación y huella o rostro. " +
            "El asistente local entiende comandos como «3 manzanas verdes y 2 fresas», «quita 1 fresa», «nuevo pedido para Ana», «cuánto va el pedido», «cuánto vendí hoy» o «cómo cambio un precio». " +
            "Si el usuario pide una acción de la app, oriéntalo con pasos concretos. Si es una pregunta general, respóndela directo.";

    public static void ask(final String prompt, final List<String> history, final boolean onlineEnabled, final Callback cb) {
        if (!onlineEnabled) {
            cb.onResult(null, null);
            return;
        }
        new Thread(() -> {
            String text = null;
            String provider = null;
            try {
                Prefs prefs = Prefs.get();
                String baseUrl = prefs.aiBaseUrl();
                String key = prefs.aiApiKey();
                String model = prefs.aiModel();
                if (!baseUrl.isEmpty() && !model.isEmpty()) {
                    text = askOpenAiCompatible(trimSlash(baseUrl), key, model, prompt, history);
                    if (text != null) provider = "IA conectada";
                }
                if (text == null) {
                    // LLM7 gratuito sin cuenta (modelo turbo). Suele responder rápido aunque a veces limita por red.
                    text = askOpenAiCompatible("https://api.llm7.io/v1", "", "gemma4:31b", prompt, history);
                    if (text != null) provider = "IA gratuita";
                }
                if (text == null) {
                    text = askPollinations(prompt);
                    if (text != null) provider = "IA gratuita";
                }
            } catch (Throwable ignored) {
                text = null;
            }
            final String outText = clean(text);
            final String outProvider = provider;
            MAIN.post(() -> cb.onResult(outText, outProvider));
        }, "puesto-ai").start();
    }

    private static String trimSlash(String s) {
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static String clean(String t) {
        if (t == null) return null;
        String s = t.trim();
        if (s.isEmpty()) return null;
        if (s.length() > 1400) s = s.substring(0, 1400) + "…";
        s = s.replace("**", "").replace("__", "");
        return s;
    }

    private static String askOpenAiCompatible(String baseUrl, String apiKey, String model,
                                              String prompt, List<String> history) {
        HttpURLConnection conn = null;
        try {
            String endpoint = baseUrl.endsWith("/chat/completions") ? baseUrl : baseUrl + "/chat/completions";
            JSONArray msgs = new JSONArray();
            msgs.put(new JSONObject().put("role", "system").put("content", SYSTEM_PROMPT));
            if (history != null) {
                int start = Math.max(0, history.size() - 6);
                for (int i = start; i < history.size(); i++) {
                    String line = history.get(i);
                    if (line == null) continue;
                    String role = line.startsWith("U:") ? "user" : "assistant";
                    String content = line.length() > 2 ? line.substring(2).trim() : "";
                    if (!content.isEmpty() && content.length() < 700) {
                        msgs.put(new JSONObject().put("role", role).put("content", content));
                    }
                }
            }
            msgs.put(new JSONObject().put("role", "user").put("content", prompt));
            JSONObject body = new JSONObject();
            body.put("model", model);
            body.put("messages", msgs);
            body.put("temperature", 0.5);
            body.put("max_tokens", 420);
            body.put("stream", false);

            URL url = new URL(endpoint);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(baseUrl.contains("llm7.io") ? 9000 : 22000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            if (apiKey != null && !apiKey.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + apiKey);
            }
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) { os.write(payload); }
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String resp = readAll(is);
            if (code < 200 || code >= 300) return null;
            JSONObject json = new JSONObject(resp);
            JSONArray choices = json.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return null;
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            if (msg == null) return null;
            String content = msg.optString("content", "");
            return content == null || content.trim().isEmpty() ? null : content.trim();
        } catch (Throwable e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String askPollinations(String prompt) {
        HttpURLConnection conn = null;
        try {
            String base = "https://text.pollinations.ai/";
            String urlStr = base + URLEncoder.encode(prompt, "UTF-8")
                    + "?system=" + URLEncoder.encode(SYSTEM_PROMPT, "UTF-8")
                    + "&referrer=puesto-inteligente";
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(24000);
            conn.setRequestProperty("Accept", "text/plain");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            String resp = readAll(conn.getInputStream()).trim();
            if (resp.isEmpty()) return null;
            String lower = resp.toLowerCase();
            if (resp.startsWith("{") || resp.startsWith("<") || lower.contains("free limit reached")
                    || lower.contains("get unlimited replies") || lower.contains("invalid model")) return null;
            return resp;
        } catch (Throwable e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }

    public static boolean onlineEnabled() {
        return Prefs.get().aiOnline();
    }
}
