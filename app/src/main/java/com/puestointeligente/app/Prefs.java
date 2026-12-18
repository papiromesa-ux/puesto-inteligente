package com.puestointeligente.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferencias locales de la app. Nada de esto sale del teléfono. */
public final class Prefs {
    private static Prefs instance;
    private final SharedPreferences sp;

    private Prefs(Context c) {
        sp = c.getSharedPreferences("puesto_prefs", Context.MODE_PRIVATE);
    }

    public static synchronized void init(Context c) {
        if (instance == null) instance = new Prefs(c.getApplicationContext());
    }

    public static Prefs get() {
        if (instance == null) throw new IllegalStateException("Prefs no inicializado");
        return instance;
    }

    // ---------- Puesto ----------
    public String appName() { return sp.getString("app_name", "Puesto Inteligente"); }
    public void setAppName(String v) {
        if (v == null || v.trim().isEmpty()) v = "Puesto Inteligente";
        sp.edit().putString("app_name", v.trim()).apply();
    }
    public String currency() { return sp.getString("currency", "$"); }
    public void setCurrency(String v) {
        if (v == null || v.trim().isEmpty()) v = "$";
        sp.edit().putString("currency", v.trim()).apply();
    }
    public boolean haptic() { return sp.getBoolean("haptic", true); }
    public void setHaptic(boolean v) { sp.edit().putBoolean("haptic", v).apply(); }
    public boolean onboarded() { return sp.getBoolean("onboarded", false); }
    public void setOnboarded(boolean v) { sp.edit().putBoolean("onboarded", v).apply(); }

    // ---------- Borrador actual ----------
    public long draftOrderId() { return sp.getLong("draft_order_id", 0L); }
    public void setDraftOrderId(long id) { sp.edit().putLong("draft_order_id", id).apply(); }

    // ---------- Candado ----------
    public boolean lockEnabled() { return sp.getBoolean("lock_enabled", false); }
    public void setLockEnabled(boolean v) { sp.edit().putBoolean("lock_enabled", v).apply(); }
    public String pinHash() { return sp.getString("pin_hash", ""); }
    public String pinSalt() { return sp.getString("pin_salt", ""); }
    public int pinLength() { return sp.getInt("pin_len", 4); }
    public void setPin(String hash, String salt, int len) {
        sp.edit().putString("pin_hash", hash).putString("pin_salt", salt).putInt("pin_len", len)
                .putBoolean("lock_enabled", true).apply();
    }
    public void clearPin() {
        sp.edit().remove("pin_hash").remove("pin_salt").remove("pin_len")
                .putBoolean("lock_enabled", false).putBoolean("biometric_enabled", false)
                .putBoolean("system_unlock", true).apply();
    }
    public String recoveryHash() { return sp.getString("recovery_hash", ""); }
    public String recoverySalt() { return sp.getString("recovery_salt", ""); }
    public void setRecovery(String hash, String salt) {
        sp.edit().putString("recovery_hash", hash).putString("recovery_salt", salt).apply();
    }
    public boolean biometricEnabled() { return sp.getBoolean("biometric_enabled", false); }
    public void setBiometricEnabled(boolean v) { sp.edit().putBoolean("biometric_enabled", v).apply(); }
    /** Desbloquear con el bloqueo del propio teléfono (huella, rostro o PIN/patrón/contraseña). */
    public boolean systemUnlock() { return sp.getBoolean("system_unlock", true); }
    public void setSystemUnlock(boolean v) { sp.edit().putBoolean("system_unlock", v).apply(); }
    public boolean lockOnLeave() { return sp.getBoolean("lock_on_leave", true); }
    public void setLockOnLeave(boolean v) { sp.edit().putBoolean("lock_on_leave", v).apply(); }

    // ---------- IA y voz ----------
    public boolean aiOnline() { return sp.getBoolean("ai_online", true); }
    public void setAiOnline(boolean v) { sp.edit().putBoolean("ai_online", v).apply(); }
    public String aiBaseUrl() { return sp.getString("ai_base_url", ""); }
    public String aiApiKey() { return sp.getString("ai_api_key", ""); }
    public String aiModel() { return sp.getString("ai_model", ""); }
    public void setAiCustom(String baseUrl, String apiKey, String model) {
        sp.edit().putString("ai_base_url", baseUrl == null ? "" : baseUrl.trim())
                .putString("ai_api_key", apiKey == null ? "" : apiKey.trim())
                .putString("ai_model", model == null ? "" : model.trim()).apply();
    }
    public boolean ttsEnabled() { return sp.getBoolean("ai_tts", true); }
    public void setTtsEnabled(boolean v) { sp.edit().putBoolean("ai_tts", v).apply(); }
}
