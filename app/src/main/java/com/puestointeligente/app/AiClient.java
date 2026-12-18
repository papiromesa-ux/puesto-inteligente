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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Puente a la IA en línea. Solo se envía la pregunta cuando el cerebro local no pudo resolverla.
 * Cadena: proveedor propio (opcional) → IA gratuita sin cuenta (LLM7 → Pollinations → AI Horde).
 * Si todo falla, devuelve el motivo para que la app pueda explicarlo.
 */
public final class AiClient {
    private AiClient() {}

    public static final class Result {
        public final String text;      // respuesta lista, o null si falló
        public final String provider;  // "Tu IA" o "IA gratuita"
        public final String service;   // "Tu proveedor", "LLM7", "Pollinations" o "AI Horde"
        public final String error;     // explicación breve y clara del fallo
        public final String details;   // diagnóstico completo por servicio (para Ajustes → Probar)
        public final boolean fromCustom;

        public Result(String text, String provider, String service, String error,
                      String details, boolean fromCustom) {
            this.text = text;
            this.provider = provider;
            this.service = service;
            this.error = error;
            this.details = details;
            this.fromCustom = fromCustom;
        }
    }

    public interface ResultCallback {
        void onResult(Result result);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String APP_AGENT = "PuestoInteligente/1.0.4 (Android)";
    private static final String HORDE_KEY = "0000000000";
    private static final String HORDE_AGENT = "PuestoInteligente:1.0.4:github";
    private static final String LLM7_URL = "https://api.llm7.io/v1/chat/completions";
    private static final String LLM7_MODEL = "gemma4:31b";

    public static final String SYSTEM_PROMPT =
            "Eres el asistente de Puesto Inteligente, una app Android privada para vender frutas y contar pedidos rápido. " +
            "Responde en español claro, amable y breve (máximo 5 líneas), sin markdown, sin asteriscos y sin tablas. " +
            "Datos de la app: se tocan los productos para sumar y la cantidad verde para restar; «Nuevo pedido» pide el nombre del cliente; " +
            "«Cobrar» permite guardar pagado o pendiente y calcular el vuelto. El catálogo se edita en Ajustes → Catálogo (precios, nombres, agregar, borrar, ordenar y categorías). " +
            "Los pedidos guardados están en la pestaña Pedidos: buscar por cliente, ver detalle, editar, repetir, marcar pagado, compartir recibo o eliminar. " +
            "Las fotos y videos se toman con la cámara propia en la pestaña Fotos, quedan guardados en privado solo en el teléfono (nunca en la galería ni en internet) y con el candado activo piden tu huella, rostro o PIN del teléfono para entrar. " +
            "La calculadora (botón «Calculadora» arriba del catálogo) es una calculadora normal de bolsillo: suma, resta, multiplica, divide, saca porcentajes con «%» y limpia con «AC». " +
            "El candado se activa en Ajustes → Candado y privacidad con contraseña de 4 a 8 números, código de recuperación y huella o rostro. " +
            "El asistente local entiende comandos como «3 manzanas verdes y 2 fresas», «quita 1 fresa», «nuevo pedido para Ana», «cuánto va el pedido», «cuánto vendí hoy» o «cómo cambio un precio». " +
            "Si el usuario pide conectar su propia IA, dile que vaya a Ajustes → IA y voz → Proveedor propio: escriba la URL base (por ejemplo https://api.openai.com/v1), el modelo y la clave si hace falta, pulse Guardar y luego Probar para ver si conecta. " +
            "Si el usuario pide una acción de la app, oriéntalo con pasos concretos. Si es una pregunta general, respóndela directo.";

    private static final class Resp {
        final String text;
        final String error;
        final int code;

        Resp(String text, String error, int code) {
            this.text = text;
            this.error = error;
            this.code = code;
        }

        boolean ok() {
            return text != null && !text.trim().isEmpty();
        }

        static Resp fail(String error, int code) {
            return new Resp(null, error, code);
        }
    }

    private static final class FreeOutcome {
        String text;
        String service;
        String summary;
        String details;
    }

    // ------------------------------------------------------------------
    // API pública
    // ------------------------------------------------------------------

    public static void ask(final String prompt, final List<String> history, final boolean onlineEnabled,
                           final ResultCallback cb) {
        if (!onlineEnabled) {
            MAIN.post(() -> cb.onResult(new Result(null, null, null,
                    "la IA en línea está desactivada en Ajustes → IA y voz", null, false)));
            return;
        }
        new Thread(() -> {
            Result result;
            try {
                Prefs prefs = Prefs.get();
                String base = prefs.aiBaseUrl().trim();
                String key = prefs.aiApiKey().trim();
                String model = prefs.aiModel().trim();

                String customErr = null;
                if (!base.isEmpty()) {
                    if (model.isEmpty()) {
                        customErr = "falta el modelo en Ajustes → IA y voz";
                    } else {
                        Resp cr = askCustom(base, key, model, prompt, history, 22000);
                        String t = cr.ok() ? clean(cr.text) : null;
                        if (t != null) {
                            Result ok = new Result(t, "Tu IA", "Tu proveedor", null, null, true);
                            MAIN.post(() -> cb.onResult(ok));
                            return;
                        }
                        customErr = cr.error == null || cr.error.trim().isEmpty() ? "sin respuesta" : cr.error;
                    }
                }

                FreeOutcome free = askFree(prompt, history);
                if (free.text != null) {
                    result = new Result(free.text, "IA gratuita", free.service, null, null, false);
                } else {
                    String err;
                    String details;
                    if (customErr != null) {
                        err = "Tu proveedor propio falló: " + shorten(customErr, 150) + ". Además, " + free.summary;
                        details = "Tu proveedor: " + customErr + "\n" + free.details;
                    } else {
                        err = free.summary;
                        details = free.details;
                    }
                    result = new Result(null, null, null, err, details, false);
                }
            } catch (Throwable e) {
                String err = netError(e);
                result = new Result(null, null, null, err, err, false);
            }
            final Result out = result;
            MAIN.post(() -> cb.onResult(out));
        }, "puesto-ai").start();
    }

    /** Prueba el proveedor propio con los datos escritos en Ajustes (sin usar la IA gratuita). */
    public static void testCustom(final String base, final String key, final String model,
                                  final ResultCallback cb) {
        new Thread(() -> {
            Result result;
            try {
                String b = base == null ? "" : base.trim();
                String k = key == null ? "" : key.trim();
                String m = model == null ? "" : model.trim();
                if (b.isEmpty() || m.isEmpty()) {
                    String err = "Escribe la URL base y el modelo";
                    result = new Result(null, "Tu IA", "Tu proveedor", err, err, true);
                } else {
                    Resp r = askCustom(b, k, m, "Responde solo: OK", null, 22000);
                    String t = r.ok() ? clean(r.text) : null;
                    if (t != null) {
                        result = new Result(t, "Tu IA", "Tu proveedor", null, null, true);
                    } else {
                        String err = r.error == null || r.error.trim().isEmpty() ? "sin respuesta" : r.error;
                        result = new Result(null, "Tu IA", "Tu proveedor", err, err, true);
                    }
                }
            } catch (Throwable e) {
                String err = netError(e);
                result = new Result(null, "Tu IA", "Tu proveedor", err, err, true);
            }
            final Result out = result;
            MAIN.post(() -> cb.onResult(out));
        }, "puesto-ai-test").start();
    }

    /** Prueba la IA gratuita sin cuenta (LLM7 → Pollinations → AI Horde). */
    public static void testFree(final ResultCallback cb) {
        new Thread(() -> {
            Result result;
            try {
                FreeOutcome free = askFree("Responde solo: OK", null);
                if (free.text != null) {
                    result = new Result(free.text, "IA gratuita", free.service, null, null, false);
                } else {
                    result = new Result(null, "IA gratuita", "IA gratuita", free.summary, free.details, false);
                }
            } catch (Throwable e) {
                String err = netError(e);
                result = new Result(null, "IA gratuita", "IA gratuita", err, err, false);
            }
            final Result out = result;
            MAIN.post(() -> cb.onResult(out));
        }, "puesto-ai-test").start();
    }

    public static boolean onlineEnabled() {
        return Prefs.get().aiOnline();
    }

    // ------------------------------------------------------------------
    // Proveedor propio (compatible con OpenAI)
    // ------------------------------------------------------------------

    private static Resp askCustom(String base, String apiKey, String model, String prompt,
                                  List<String> history, int readTimeoutMs) {
        List<String> endpoints = endpointCandidates(base);
        if (endpoints.isEmpty()) return Resp.fail("URL no válida", -1);
        Resp last = null;
        for (int i = 0; i < endpoints.size(); i++) {
            Resp r = postChat(endpoints.get(i), apiKey, model, prompt, history, readTimeoutMs);
            if (r.ok()) return r;
            last = r;
            boolean tryNext = (r.code == 404 || r.code == 405) && i < endpoints.size() - 1;
            if (!tryNext) return r;
        }
        return last == null ? Resp.fail("URL no válida", -1) : last;
    }

    /**
     * Acepta URL base con o sin versión, o la ruta completa:
     * https://api.openai.com → /v1/chat/completions, https://api.openai.com/v1 → /chat/completions,
     * https://api.openai.com/v1/chat/completions → tal cual. Si la primera ruta da 404 se prueba
     * la otra variante.
     */
    static List<String> endpointCandidates(String rawBase) {
        List<String> out = new ArrayList<>();
        if (rawBase == null) return out;
        String b = rawBase.trim();
        if (b.isEmpty()) return out;
        if (!b.contains("://")) b = "https://" + b;
        String query = "";
        int q = b.indexOf('?');
        if (q >= 0) {
            query = b.substring(q);
            b = b.substring(0, q);
        }
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        String lower = b.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return out;
        if (lower.endsWith("/chat/completions")) {
            out.add(b + query);
            return out;
        }
        if (lower.endsWith("/v1") || lower.endsWith("/v1beta") || lower.endsWith("/openai")) {
            out.add(b + "/chat/completions");
            return out;
        }
        out.add(b + "/v1/chat/completions");
        out.add(b + "/chat/completions");
        return out;
    }

    private static Resp postChat(String endpoint, String apiKey, String model, String prompt,
                                 List<String> history, int readTimeoutMs) {
        boolean withMax = true;
        boolean withTemp = true;
        Resp r = postChatOnce(endpoint, apiKey, model, prompt, history, readTimeoutMs, withMax, withTemp);
        // Algunos modelos nuevos rechazan max_tokens o temperature con HTTP 400: reintentar sin ellos.
        for (int attempt = 0; attempt < 2 && r.code == 400; attempt++) {
            String low = r.error == null ? "" : r.error.toLowerCase(Locale.ROOT);
            boolean changed = false;
            if (low.contains("max_tokens") && withMax) {
                withMax = false;
                changed = true;
            }
            if (low.contains("temperature") && withTemp) {
                withTemp = false;
                changed = true;
            }
            if (!changed) break;
            r = postChatOnce(endpoint, apiKey, model, prompt, history, readTimeoutMs, withMax, withTemp);
        }
        return r;
    }

    private static Resp postChatOnce(String endpoint, String apiKey, String model, String prompt,
                                     List<String> history, int readTimeoutMs,
                                     boolean withMaxTokens, boolean withTemperature) {
        HttpURLConnection conn = null;
        try {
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
            if (withTemperature) body.put("temperature", 0.5);
            if (withMaxTokens) body.put("max_tokens", 420);
            body.put("stream", false);

            URL url = new URL(endpoint);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6500);
            conn.setReadTimeout(readTimeoutMs);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", APP_AGENT);
            if (apiKey != null && !apiKey.trim().isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
                if (endpoint.toLowerCase(Locale.ROOT).contains(".openai.azure.com")) {
                    conn.setRequestProperty("api-key", apiKey.trim());
                }
            }
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String resp = readAll(is);
            if (code < 200 || code >= 300) {
                return Resp.fail(httpError(code, resp), code);
            }
            JSONObject json;
            try {
                json = new JSONObject(resp);
            } catch (Exception pe) {
                return Resp.fail("respuesta no válida del servidor (no es JSON)", code);
            }
            String content = extractContent(json);
            if (content == null || content.trim().isEmpty()) {
                String e = errorMessage(json);
                if (e == null || e.trim().isEmpty()) {
                    String fin = firstFinishReason(json);
                    e = "el modelo respondió vacío" + (fin == null ? "" : " (fin: " + fin + ")");
                }
                return Resp.fail(e, code);
            }
            return new Resp(content.trim(), null, code);
        } catch (Throwable e) {
            return Resp.fail(netError(e), -1);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String extractContent(JSONObject json) {
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length() == 0) return null;
        JSONObject ch = choices.optJSONObject(0);
        if (ch == null) return null;
        JSONObject msg = ch.optJSONObject("message");
        if (msg != null) {
            Object content = msg.opt("content");
            if (content instanceof String) {
                String s = (String) content;
                if (!s.trim().isEmpty()) return s;
            } else if (content instanceof JSONArray) {
                JSONArray arr = (JSONArray) content;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < arr.length(); i++) {
                    Object part = arr.opt(i);
                    String t = null;
                    if (part instanceof JSONObject) t = ((JSONObject) part).optString("text", "");
                    else if (part instanceof String) t = (String) part;
                    if (t != null && !t.isEmpty()) {
                        if (sb.length() > 0) sb.append("\n");
                        sb.append(t);
                    }
                }
                if (sb.length() > 0) return sb.toString();
            }
        }
        return ch.optString("text", null);
    }

    private static String firstFinishReason(JSONObject json) {
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length() == 0) return null;
        JSONObject ch = choices.optJSONObject(0);
        if (ch == null) return null;
        String f = ch.optString("finish_reason", "");
        return f.isEmpty() ? null : f;
    }

    // ------------------------------------------------------------------
    // IA gratuita sin cuenta: LLM7 → Pollinations → AI Horde
    // ------------------------------------------------------------------

    private static FreeOutcome askFree(String prompt, List<String> history) {
        List<String> errors = new ArrayList<>();
        FreeOutcome out = new FreeOutcome();

        // 1) LLM7 (rápido cuando tiene cupo)
        Resp r = postChat(LLM7_URL, "", LLM7_MODEL, prompt, history, 9000);
        if (r.ok()) {
            String t = clean(r.text);
            if (t != null) {
                out.text = t;
                out.service = "LLM7";
                return out;
            }
            errors.add("LLM7: respuesta vacía");
        } else {
            errors.add("LLM7: " + (r.error == null ? "sin respuesta" : r.error));
        }

        // 2) Pollinations (GET, sin clave)
        r = askPollinations(prompt);
        if (r.ok()) {
            String t = clean(r.text);
            if (t != null) {
                out.text = t;
                out.service = "Pollinations";
                return out;
            }
            errors.add("Pollinations: respuesta vacía");
        } else {
            errors.add("Pollinations: " + (r.error == null ? "sin respuesta" : r.error));
        }

        // 3) AI Horde (anónimo, asíncrono; respaldo más estable)
        r = askHorde(prompt, history);
        if (r.ok()) {
            String t = clean(r.text);
            if (t != null) {
                out.text = t;
                out.service = "AI Horde";
                return out;
            }
            errors.add("AI Horde: respuesta vacía");
        } else {
            errors.add("AI Horde: " + (r.error == null ? "sin respuesta" : r.error));
        }

        out.summary = summarizeFree(errors);
        out.details = joinErrors(errors);
        return out;
    }

    private static String joinErrors(List<String> errors) {
        StringBuilder sb = new StringBuilder();
        for (String e : errors) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e);
        }
        if (sb.length() > 1200) sb.setLength(1200);
        return sb.toString();
    }

    private static String summarizeFree(List<String> errors) {
        boolean net = false;
        boolean limit = false;
        for (String e : errors) {
            String l = e == null ? "" : e.toLowerCase(Locale.ROOT);
            if (l.contains("sin conexión") || l.contains("no se pudo conectar")
                    || l.contains("tiempo de espera") || l.contains("conexión interrumpida")
                    || l.contains("dominio no encontrado")) {
                net = true;
            }
            if (l.contains("límite") || l.contains("cupo") || l.contains("saturad")
                    || l.contains("http 429") || l.contains("http 402") || l.contains("ocupad")) {
                limit = true;
            }
        }
        if (net) return "parece que no hay conexión a internet";
        if (limit) return "los servicios gratuitos están saturados o limitando respuestas; intenta de nuevo en un minuto";
        return "los servicios gratuitos no respondieron";
    }

    private static Resp askPollinations(String prompt) {
        HttpURLConnection conn = null;
        try {
            String base = "https://text.pollinations.ai/";
            String urlStr = base + URLEncoder.encode(prompt, "UTF-8")
                    + "?system=" + URLEncoder.encode(SYSTEM_PROMPT, "UTF-8")
                    + "&referrer=puesto-inteligente";
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5500);
            conn.setReadTimeout(18000);
            conn.setRequestProperty("Accept", "text/plain");
            conn.setRequestProperty("User-Agent", APP_AGENT);
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String resp = readAll(is).trim();
            if (code < 200 || code >= 300) {
                return Resp.fail(httpError(code, resp), code);
            }
            if (resp.isEmpty()) return Resp.fail("respuesta vacía", code);
            String lower = resp.toLowerCase(Locale.ROOT);
            if (resp.startsWith("{") || resp.startsWith("<") || lower.contains("free limit reached")
                    || lower.contains("get unlimited replies") || lower.contains("invalid model")
                    || lower.contains("rate limit")) {
                String msg = resp.length() > 200 ? resp.substring(0, 200) + "…" : resp;
                return Resp.fail("límite alcanzado o respuesta no válida: " + msg.replaceAll("\\s+", " "), 429);
            }
            return new Resp(resp, null, code);
        } catch (Throwable e) {
            return Resp.fail(netError(e), -1);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Resp askHorde(String prompt, List<String> history) {
        HttpURLConnection conn = null;
        try {
            String fullPrompt = buildPlainPrompt(prompt, history);
            JSONArray stops = new JSONArray();
            stops.put("\nUsuario:");
            stops.put("\nUser:");
            stops.put("\nAsistente:");
            stops.put("\nPregunta:");
            stops.put("\n\nUsuario:");
            stops.put("\n\nAsistente:");
            stops.put("Eres el asistente de Puesto Inteligente");
            stops.put("\nDatos de la app:");
            stops.put("\nEl asistente local entiende");

            JSONObject params = new JSONObject();
            params.put("max_length", 300);
            params.put("max_context_length", 2048);
            params.put("temperature", 0.55);
            params.put("top_p", 0.9);
            params.put("rep_pen", 1.1);
            params.put("stop_sequence", stops);

            JSONObject body = new JSONObject();
            body.put("prompt", fullPrompt);
            body.put("params", params);
            body.put("nsfw", false);
            body.put("censor_nsfw", true);
            body.put("trusted_workers", false);
            body.put("slow_workers", true);

            conn = (HttpURLConnection) new URL("https://aihorde.net/api/v2/generate/text/async").openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6500);
            conn.setReadTimeout(12000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("apikey", HORDE_KEY);
            conn.setRequestProperty("Client-Agent", HORDE_AGENT);
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }
            int code = conn.getResponseCode();
            String resp = readAll(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            if (code < 200 || code >= 300) return Resp.fail(httpError(code, resp), code);
            JSONObject json;
            try {
                json = new JSONObject(resp);
            } catch (Exception pe) {
                return Resp.fail("respuesta no válida de AI Horde", code);
            }
            String id = json.optString("id", "");
            if (id.isEmpty()) {
                String m = errorMessage(json);
                return Resp.fail(m == null || m.isEmpty() ? "AI Horde no aceptó el trabajo" : m, code);
            }
            conn.disconnect();
            conn = null;

            long deadline = System.currentTimeMillis() + 38000;
            int badPolls = 0;
            while (System.currentTimeMillis() < deadline) {
                Thread.sleep(1400);
                HttpURLConnection st = null;
                try {
                    st = (HttpURLConnection) new URL("https://aihorde.net/api/v2/generate/text/status/"
                            + URLEncoder.encode(id, "UTF-8")).openConnection();
                    st.setRequestMethod("GET");
                    st.setConnectTimeout(6000);
                    st.setReadTimeout(12000);
                    st.setRequestProperty("Accept", "application/json");
                    st.setRequestProperty("apikey", HORDE_KEY);
                    st.setRequestProperty("Client-Agent", HORDE_AGENT);
                    int sc = st.getResponseCode();
                    String sresp = readAll(sc >= 200 && sc < 300 ? st.getInputStream() : st.getErrorStream());
                    if (sc < 200 || sc >= 300) {
                        if (sc == 400 || sc == 404) return Resp.fail(httpError(sc, sresp), sc);
                        badPolls++;
                        if (badPolls >= 3) return Resp.fail(httpError(sc, sresp), sc);
                        continue;
                    }
                    JSONObject sj;
                    try {
                        sj = new JSONObject(sresp);
                    } catch (Exception pe) {
                        badPolls++;
                        if (badPolls >= 3) return Resp.fail("respuesta no válida de AI Horde", sc);
                        continue;
                    }
                    badPolls = 0;
                    if (sj.optBoolean("faulted", false)) {
                        return Resp.fail("AI Horde no pudo generar la respuesta (trabajo fallido)", 500);
                    }
                    if (sj.optBoolean("done", false)) {
                        JSONArray gens = sj.optJSONArray("generations");
                        if (gens != null) {
                            for (int i = 0; i < gens.length(); i++) {
                                JSONObject g = gens.optJSONObject(i);
                                if (g == null) continue;
                                String t = g.optString("text", "");
                                if (t != null && !t.trim().isEmpty()) {
                                    String cleaned = cleanHorde(t);
                                    if (!cleaned.isEmpty()) return new Resp(cleaned, null, 200);
                                }
                            }
                        }
                        return Resp.fail("AI Horde respondió vacío", 200);
                    }
                    int wait = sj.optInt("wait_time", 0);
                    int queue = sj.optInt("queue_position", 0);
                    if (wait > 45 || queue > 700) {
                        return Resp.fail("los servidores gratuitos están ocupados (cola larga); intenta de nuevo en un momento", 503);
                    }
                } finally {
                    if (st != null) st.disconnect();
                }
            }
            return Resp.fail("AI Horde tardó demasiado (tiempo de espera agotado)", 408);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return Resp.fail("prueba cancelada", -2);
        } catch (Throwable e) {
            return Resp.fail(netError(e), -1);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String buildPlainPrompt(String prompt, List<String> history) {
        StringBuilder sb = new StringBuilder();
        sb.append(SYSTEM_PROMPT).append("\n\n");
        if (history != null) {
            int start = Math.max(0, history.size() - 4);
            for (int i = start; i < history.size(); i++) {
                String line = history.get(i);
                if (line == null) continue;
                boolean user = line.startsWith("U:");
                String content = line.length() > 2 ? line.substring(2).trim() : "";
                if (content.isEmpty() || content.length() > 500) continue;
                sb.append(user ? "Usuario: " : "Asistente: ").append(content).append('\n');
            }
        }
        sb.append("Usuario: ").append(prompt).append("\nAsistente:");
        return sb.toString();
    }

    private static String cleanHorde(String t) {
        String s = t == null ? "" : t.trim();
        String[] cuts = {"\nUsuario:", "\nUser:", "\nPregunta:", "\nAsistente:",
                "Eres el asistente de Puesto Inteligente", "\nDatos de la app:", "\nEl asistente local entiende",
                "\n\nSi el usuario pide", "\nSi el usuario pide"};
        for (String mark : cuts) {
            int idx = s.indexOf(mark);
            if (idx > 0) s = s.substring(0, idx).trim();
        }
        // Si el modelo empezó repitiendo instrucciones, quitarlas.
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.startsWith("asistente:")) s = s.substring(10).trim();
        else if (lower.startsWith("assistant:")) s = s.substring(10).trim();
        else if (lower.startsWith("respuesta:")) s = s.substring(10).trim();
        return s.trim();
    }

    // ------------------------------------------------------------------
    // Utilidades HTTP / texto
    // ------------------------------------------------------------------

    private static String httpError(int code, String body) {
        String msg = null;
        try {
            JSONObject j = new JSONObject(body);
            msg = errorMessage(j);
        } catch (Exception ignored) {
            String t = body == null ? "" : body.trim().replaceAll("\\s+", " ");
            if (!t.isEmpty() && !t.startsWith("<")) msg = t;
        }
        if (msg != null) {
            msg = msg.trim();
            if (msg.length() > 220) msg = msg.substring(0, 217) + "…";
        }
        String base;
        if (code == 400) base = "petición rechazada (HTTP 400)";
        else if (code == 401) base = "clave inválida o falta autorización (HTTP 401)";
        else if (code == 402) base = "servicio gratuito sin cupo ahora mismo (HTTP 402)";
        else if (code == 403) base = "acceso denegado (HTTP 403)";
        else if (code == 404) base = "URL no encontrada (HTTP 404)";
        else if (code == 408) base = "tiempo agotado (HTTP 408)";
        else if (code == 429) base = "límite de uso alcanzado (HTTP 429)";
        else if (code >= 500) base = "servicio caído (HTTP " + code + ")";
        else base = "error HTTP " + code;
        return (msg == null || msg.isEmpty()) ? base : base + ": " + msg;
    }

    private static String errorMessage(JSONObject j) {
        if (j == null) return null;
        Object err = j.opt("error");
        if (err instanceof JSONObject) {
            JSONObject eo = (JSONObject) err;
            String m = eo.optString("message", "");
            if (!m.isEmpty()) return m;
            String e = eo.optString("error", "");
            if (!e.isEmpty()) return e;
            String d = eo.optString("detail", "");
            if (!d.isEmpty()) return d;
        } else if (err instanceof String && !((String) err).trim().isEmpty()) {
            return (String) err;
        }
        String m = j.optString("message", "");
        if (!m.isEmpty()) return m;
        m = j.optString("detail", "");
        if (!m.isEmpty()) return m;
        return null;
    }

    private static String netError(Throwable e) {
        if (e == null) return "error desconocido";
        if (e instanceof java.net.MalformedURLException) return "URL no válida";
        if (e instanceof java.net.SocketTimeoutException) return "tiempo de espera agotado";
        if (e instanceof java.net.UnknownHostException) return "sin conexión o dominio no encontrado";
        if (e instanceof javax.net.ssl.SSLException) return "fallo de HTTPS/certificado";
        if (e instanceof java.net.ConnectException) return "no se pudo conectar al servidor";
        if (e instanceof java.net.SocketException) return "conexión interrumpida";
        String m = e.getMessage();
        if (m == null || m.trim().isEmpty()) return e.getClass().getSimpleName();
        return shorten(m.trim(), 160);
    }

    private static String shorten(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.length() <= max) return t;
        return t.substring(0, Math.max(0, max - 1)) + "…";
    }

    private static String clean(String t) {
        if (t == null) return null;
        String s = t.trim();
        if (s.isEmpty()) return null;
        s = s.replace("**", "").replace("__", "").replace("```", "").trim();
        if (s.isEmpty()) return null;
        if (s.length() > 1400) s = s.substring(0, 1400) + "…";
        return s;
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
}
