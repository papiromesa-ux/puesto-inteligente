package com.puestointeligente.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Utilidades visuales: colores, tipografía Archivo Black, vidrio líquido y diálogos. */
public final class Ui {
    private Ui() {}

    // Paleta: verde oscuro + blanco fosforescente, letras negras sobre vidrio.
    public static final int BG_DEEP = 0xFF021711;
    public static final int BG_DARK = 0xFF04231A;
    public static final int INK = 0xFF06150F;
    public static final int INK_SOFT = 0xC206150F;
    public static final int INK_MUTE = 0x8A06150F;
    public static final int NEON = 0xFFEDFFE2;
    public static final int NEON_GREEN = 0xFFA8FF7A;
    public static final int NEON_DIM = 0xB3EDFFE2;
    public static final int DARK_PILL = 0xFF073B29;
    public static final int DARK_PILL_2 = 0xFF0B5037;
    public static final int GLASS_TOP = 0xF4F7FFF2;
    public static final int GLASS_BOTTOM = 0xD9D7F6E0;
    public static final int GLASS_SOFT_TOP = 0xE6F7FFF2;
    public static final int GLASS_SOFT_BOTTOM = 0xB8C8F2D0;
    public static final int GLASS_DARK_TOP = 0xCC0C4A34;
    public static final int GLASS_DARK_BOTTOM = 0xB8063223;
    public static final int DANGER = 0xFFB3261E;
    public static final int WARN = 0xFFFFD27A;

    private static Typeface FONT;

    /** Escala general de letras para que todo se lea bien en la calle y con el sol. */
    public static final float FONT_SCALE = 1.24f;

    public static float sp(float v) { return v * FONT_SCALE; }

    public static void textSize(TextView tv, float sp) {
        if (tv != null) tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(sp));
    }

    public static Typeface font(Context c) {
        if (FONT == null) {
            FONT = c.getApplicationContext().getResources().getFont(R.font.archivo_black);
        }
        return FONT;
    }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(sp));
        tv.setTextColor(color);
        tv.setTypeface(font(c));
        tv.setIncludeFontPadding(false);
        tv.setLineSpacing(0, 1.08f);
        return tv;
    }

    public static TextView textCenter(Context c, CharSequence s, float sp, int color) {
        TextView tv = text(c, s, sp, color);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static Space space(Context c, int heightDp) {
        Space s = new Space(c);
        s.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, heightDp)));
        return s;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpMatch() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    public static LinearLayout.LayoutParams lpMatchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams lpWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout.LayoutParams weightMatchH(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w);
    }

    /** Botón circular con icono vectorial (vidrio o color plano). */
    public static FrameLayout iconButton(Context c, String glyph, float sizeDp, int tintColor, int fill,
                                         View.OnClickListener click) {
        FrameLayout f = new FrameLayout(c);
        float finalSize = Math.max(sizeDp, 44f);
        int s = dp(c, finalSize);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(fill);
        bg.setStroke(Math.max(1, dp(c, 1.0f)), 0x66FFFFFF);
        f.setBackground(ripple(bg, 0x44FFFFFF));
        float innerDp = Math.max(24f, finalSize * 0.60f);
        int innerPx = dp(c, innerDp);
        GlyphView g = new GlyphView(c, glyph, innerDp, tintColor);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(innerPx, innerPx, Gravity.CENTER);
        f.addView(g, glp);
        f.setMinimumWidth(s);
        f.setMinimumHeight(s);
        f.setClickable(true);
        f.setFocusable(true);
        if (click != null) f.setOnClickListener(click);
        return f;
    }

    public static void margins(View v, float l, float t, float r, float b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof ViewGroup.MarginLayoutParams) {
            Context c = v.getContext();
            ((ViewGroup.MarginLayoutParams) p).setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
            v.setLayoutParams(p);
        }
    }

    public static void marginsPx(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) p).setMargins(l, t, r, b);
            v.setLayoutParams(p);
        }
    }

    public static void pad(View v, float l, float t, float r, float b) {
        Context c = v.getContext();
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static GradientDrawable roundRect(int fill, float radiusDp, float strokeDp, int strokeColor, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    public static GradientDrawable gradient(int[] colors, float radiusDp, float strokeDp, int strokeColor,
                                            Context c, GradientDrawable.Orientation o) {
        GradientDrawable d = new GradientDrawable(o, colors);
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0) d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    public static GradientDrawable pill(int fill, float strokeDp, int strokeColor, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(c, 100));
        if (strokeDp > 0) d.setStroke(dp(c, strokeDp), strokeColor);
        return d;
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static void bg(View v, Drawable d) {
        v.setBackground(d);
        v.setClickable(true);
        v.setFocusable(true);
    }

    /** Botón pastilla verde oscuro con letras fosforescentes. */
    public static TextView darkButton(Context c, String label, View.OnClickListener click) {
        TextView tv = textCenter(c, label, 13.5f, NEON);
        pad(tv, 17, 14, 17, 14);
        tv.setMinHeight(dp(c, 54));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(2);
        tv.setLineSpacing(0, 1.02f);
        bg(tv, ripple(pill(DARK_PILL, 1.1f, 0x66EDFFE2, c), 0x55EDFFE2));
        tv.setOnClickListener(click);
        tv.setElevation(dp(c, 2));
        return tv;
    }

    /** Botón pastilla claro (vidrio) con letras negras. */
    public static TextView lightButton(Context c, String label, View.OnClickListener click) {
        TextView tv = textCenter(c, label, 13f, INK);
        pad(tv, 15, 13, 15, 13);
        tv.setMinHeight(dp(c, 52));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(2);
        tv.setLineSpacing(0, 1.02f);
        bg(tv, ripple(gradient(new int[]{0xFFFFFFFF, 0xFFDDF7E2}, 100, 1.1f, 0xCCFFFFFF, c,
                GradientDrawable.Orientation.TOP_BOTTOM), 0x5506150F));
        tv.setOnClickListener(click);
        tv.setElevation(dp(c, 1));
        return tv;
    }

    public static TextView chip(Context c, String label, boolean selected, View.OnClickListener click) {
        TextView tv = textCenter(c, label, 12f, selected ? NEON : INK);
        pad(tv, 16, 10, 16, 10);
        tv.setMinHeight(dp(c, 44));
        tv.setGravity(Gravity.CENTER);
        GradientDrawable g;
        if (selected) {
            g = gradient(new int[]{DARK_PILL_2, DARK_PILL}, 100, 1.4f, 0x99A8FF7A, c,
                    GradientDrawable.Orientation.TOP_BOTTOM);
            tv.setElevation(dp(c, 3));
        } else {
            g = gradient(new int[]{0xE6FFFFFF, 0xC8D7F5DF}, 100, 1.1f, 0x99FFFFFF, c,
                    GradientDrawable.Orientation.TOP_BOTTOM);
            tv.setElevation(dp(c, 1));
        }
        bg(tv, ripple(g, selected ? 0x55A8FF7A : 0x4406150F));
        if (click != null) tv.setOnClickListener(click);
        return tv;
    }

    public static TextView statusPill(Context c, String status) {
        boolean paid = "pagado".equals(status);
        boolean draft = "borrador".equals(status);
        String label = paid ? "PAGADO" : draft ? "EN CURSO" : "PENDIENTE";
        int textColor = paid || draft ? INK : NEON;
        int fill = paid ? 0xFFB4FF86 : draft ? 0xCCFFFFFF : DARK_PILL;
        TextView tv = textCenter(c, label, 10.5f, textColor);
        pad(tv, 12, 7, 12, 7);
        tv.setBackground(pill(fill, 1, paid || draft ? 0x6606150F : 0x66A8FF7A, c));
        tv.setLetterSpacing(0.06f);
        return tv;
    }

    public static EditText edit(Context c, String hint, int inputType) {
        EditText e = new EditText(c);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp(15f));
        e.setTextColor(INK);
        e.setHintTextColor(INK_MUTE);
        e.setTypeface(font(c));
        e.setIncludeFontPadding(false);
        e.setHint(hint);
        e.setInputType(inputType);
        e.setSingleLine(true);
        e.setBackground(roundRect(0xCCFFFFFF, 18, 1.2f, 0xCCFFFFFF, c));
        e.setPadding(dp(c, 16), dp(c, 15), dp(c, 16), dp(c, 15));
        e.setMinHeight(dp(c, 56));
        e.setSelectAllOnFocus(false);
        return e;
    }

    public static EditText editPlain(Context c, String hint, int inputType) {
        EditText e = edit(c, hint, inputType);
        e.setBackground(null);
        e.setPadding(dp(c, 4), dp(c, 6), dp(c, 4), dp(c, 6));
        return e;
    }

    public static EditText editMultiline(Context c, String hint) {
        EditText e = edit(c, hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setSingleLine(false);
        e.setMaxLines(3);
        e.setGravity(Gravity.TOP | Gravity.START);
        return e;
    }

    public static String money(double v) {
        String cur = Prefs.get().currency();
        return cur + String.format(Locale.US, "%.2f", v);
    }

    public static String moneyPlain(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    public static String dateShort(long millis) {
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(millis);
        boolean sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR);
        Calendar yest = Calendar.getInstance();
        yest.add(Calendar.DAY_OF_YEAR, -1);
        boolean yestDay = yest.get(Calendar.YEAR) == then.get(Calendar.YEAR)
                && yest.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR);
        String time = new SimpleDateFormat("h:mm a", Locale.US).format(new Date(millis))
                .replace("AM", "a.m.").replace("PM", "p.m.");
        if (sameDay) return "Hoy · " + time;
        if (yestDay) return "Ayer · " + time;
        String[] months = {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"};
        return then.get(Calendar.DAY_OF_MONTH) + " " + months[then.get(Calendar.MONTH)] + " " +
                then.get(Calendar.YEAR) + " · " + time;
    }

    public static String dateOnly(long millis) {
        String[] months = {"ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"};
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(millis);
        return then.get(Calendar.DAY_OF_MONTH) + " " + months[then.get(Calendar.MONTH)] + " " + then.get(Calendar.YEAR);
    }

    public static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 12) return "Buenos días";
        if (h < 19) return "Buenas tardes";
        return "Buenas noches";
    }

    public static int parsePrice(String s) {
        // devuelve -1 si no es un precio válido
        if (s == null) return -1;
        String t = s.trim().replace(',', '.');
        if (t.isEmpty()) return -1;
        try {
            double d = Double.parseDouble(t);
            if (Double.isNaN(d) || Double.isInfinite(d) || d < 0 || d > 1000000) return -1;
            return (int) Math.round(d * 100);
        } catch (Exception e) {
            return -1;
        }
    }

    public static double parseMoney(String s) {
        if (s == null) return 0;
        String t = s.trim().replace(',', '.').replaceAll("[^0-9.]", "");
        if (t.isEmpty()) return 0;
        try { return Double.parseDouble(t); } catch (Exception e) { return 0; }
    }

    public static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, Math.max(0, max - 1)) + "…";
    }

    public static String itemsSummary(Models.Order o, int maxItems) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Models.OrderItem it : o.items) {
            if (n >= maxItems) {
                sb.append(" · +").append(o.items.size() - n).append(" más");
                break;
            }
            if (n > 0) sb.append(" · ");
            sb.append(it.qty).append("× ").append(it.name);
            n++;
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Diálogos con vidrio líquido
    // ------------------------------------------------------------------

    public static GlassView sheetCard(Context c) {
        GlassView g = new GlassView(c);
        g.setRadius(28);
        g.setGlassColors(0xF7FBFFF6, 0xE0D5F5DE);
        g.setPadding(dp(c, 18), dp(c, 18), dp(c, 18), dp(c, 16));
        return g;
    }

    private static final List<Dialog> OPEN_DIALOGS = new ArrayList<>();
    private static final Map<Dialog, Runnable> DISMISS_CALLBACKS = new HashMap<>();

    public static void onDismiss(Dialog d, Runnable r) {
        if (d != null && r != null) DISMISS_CALLBACKS.put(d, r);
    }

    /** Cierra todos los diálogos abiertos (por ejemplo al bloquear la app). */
    public static void dismissAllDialogs() {
        List<Dialog> copy = new ArrayList<>(OPEN_DIALOGS);
        OPEN_DIALOGS.clear();
        for (Dialog d : copy) {
            try { if (d.isShowing()) d.dismiss(); } catch (Exception ignored) {}
        }
    }

    public static Dialog sheet(Activity act, View content, boolean center) {
        Dialog d = new Dialog(act, center ? R.style.CenterTheme : R.style.SheetTheme);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout wrap = new FrameLayout(act);
        int padH = dp(act, 10);
        if (center) {
            wrap.setPadding(padH, dp(act, 24), padH, dp(act, 24));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.CENTER;
            wrap.addView(content, lp);
        } else {
            wrap.setPadding(padH, dp(act, 8), padH, dp(act, 12));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.BOTTOM;
            wrap.addView(content, lp);
        }
        d.setContentView(wrap);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams attrs = w.getAttributes();
            attrs.dimAmount = 0.62f;
            w.setAttributes(attrs);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try { w.setBackgroundBlurRadius(dp(act, 24)); } catch (Exception ignored) {}
            }
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        d.setCanceledOnTouchOutside(true);
        d.setOnDismissListener(dialog -> {
            OPEN_DIALOGS.remove(dialog);
            Runnable r = DISMISS_CALLBACKS.remove(dialog);
            if (r != null) {
                try { r.run(); } catch (Exception ignored) {}
            }
        });
        OPEN_DIALOGS.add(d);
        return d;
    }

    /** Envuelve contenido en un sheet con scroll interno y altura máxima. */
    public static Dialog sheetScroll(Activity act, View content, boolean center) {
        return sheet(act, content, center);
    }

    public static ScrollView scroll(Context c, View child) {
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(child, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    public static TextView sheetTitle(Context c, String title, String subtitle) {
        LinearLayout col = null;
        TextView tv = text(c, title, 19f, INK);
        tv.setLetterSpacing(-0.01f);
        return tv;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0x2206150F);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1)));
        return v;
    }

    public static String safe(String s) { return s == null ? "" : s; }

    public static boolean hasText(EditText e) {
        return e.getText() != null && !TextUtils.isEmpty(e.getText().toString().trim());
    }

    public static String str(EditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }
}
