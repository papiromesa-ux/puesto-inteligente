package com.puestointeligente.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Calculadora normal y corriente: sumas, restas, multiplicaciones, divisiones y porcentajes,
 * con pantalla grande y teclado amplio.
 */
public class CalculatorScreen {
    private final MainActivity host;
    private final Context c;

    private final LinearLayout root;
    private final TextView displayView;
    private final TextView expressionView;

    private static final MathContext MC = new MathContext(14, RoundingMode.HALF_UP);
    private static final int MAX_DIGITS = 12;

    private String current = "0";
    private BigDecimal acc = null;
    private char pendingOp = 0; // '+', '-', '*', '/'
    private boolean freshInput = true;
    private boolean justEvaluated = false;
    private boolean error = false;

    public CalculatorScreen(MainActivity host) {
        this.host = host;
        this.c = host;

        root = Ui.column(c);
        root.setLayoutParams(Ui.lpMatch());
        root.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 12));

        // ---------- Encabezado ----------
        LinearLayout head = Ui.row(c);
        LinearLayout tcol = Ui.column(c);
        TextView title = Ui.text(c, "Calculadora", 24f, Ui.NEON);
        TextView sub = Ui.text(c, "Sumas, restas, multiplicar y dividir", 10.5f, Ui.NEON_DIM);
        tcol.addView(title);
        tcol.addView(Ui.space(c, 3));
        tcol.addView(sub);
        head.addView(tcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        FrameLayout badge = new FrameLayout(c);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.OVAL);
        badgeBg.setColor(0xE60B5A3C);
        badgeBg.setStroke(Ui.dp(c, 1f), 0x66A8FF7A);
        badge.setBackground(badgeBg);
        badge.addView(new GlyphView(c, "calc", 28, Ui.NEON),
                new FrameLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28), Gravity.CENTER));
        head.addView(badge, Ui.lp(Ui.dp(c, 50), Ui.dp(c, 50)));
        root.addView(head, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 10));

        // ---------- Pantalla ----------
        GlassView displayCard = new GlassView(c);
        displayCard.setRadius(28);
        displayCard.setGlassColors(Ui.GLASS_DARK_TOP, Ui.GLASS_DARK_BOTTOM);
        displayCard.setInteractive(false);
        displayCard.setPadding(Ui.dp(c, 18), Ui.dp(c, 12), Ui.dp(c, 18), Ui.dp(c, 14));

        LinearLayout dispCol = Ui.column(c);
        expressionView = Ui.text(c, "", 12f, Ui.NEON_DIM);
        expressionView.setSingleLine(true);
        expressionView.setEllipsize(TextUtils.TruncateAt.START);
        expressionView.setGravity(Gravity.END);
        expressionView.setMinHeight(Ui.dp(c, 22));
        dispCol.addView(expressionView, Ui.lpMatchWrap());
        dispCol.addView(Ui.space(c, 4));

        displayView = Ui.text(c, "0", 40f, Ui.NEON);
        displayView.setSingleLine(true);
        displayView.setGravity(Gravity.END);
        displayView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        dispCol.addView(displayView, Ui.lpMatchWrap());

        displayCard.addView(dispCol, Ui.lpMatchWrap());
        root.addView(displayCard, Ui.lpMatchWrap());
        root.addView(Ui.space(c, 12));

        // ---------- Teclado ----------
        LinearLayout keypad = Ui.column(c);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(keypad, klp);

        addKeyRow(keypad,
                textKey("AC", keyFuncBackground(), Ui.INK, 22f, true, v -> onClearAll()),
                backspaceKey(),
                textKey("%", keyFuncBackground(), Ui.INK, 24f, false, v -> onPercent()),
                textKey("÷", keyOpBackground(), Ui.NEON, 28f, false, v -> onOperator('/')));

        addKeyRow(keypad,
                textKey("7", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('7')),
                textKey("8", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('8')),
                textKey("9", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('9')),
                textKey("×", keyOpBackground(), Ui.NEON, 28f, false, v -> onOperator('*')));

        addKeyRow(keypad,
                textKey("4", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('4')),
                textKey("5", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('5')),
                textKey("6", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('6')),
                textKey("-", keyOpBackground(), Ui.NEON, 28f, false, v -> onOperator('-')));

        addKeyRow(keypad,
                textKey("1", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('1')),
                textKey("2", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('2')),
                textKey("3", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('3')),
                textKey("+", keyOpBackground(), Ui.NEON, 28f, false, v -> onOperator('+')));

        LinearLayout lastRow = Ui.row(c);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        keypad.addView(lastRow, rlp);

        TextView zero = textKey("0", keyDigitBackground(), Ui.INK, 26f, false, v -> onDigit('0'));
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2f);
        zlp.setMargins(0, 0, Ui.dp(c, 7), 0);
        lastRow.addView(zero, zlp);

        TextView dot = textKey(".", keyDigitBackground(), Ui.INK, 28f, false, v -> onDot());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        dlp.setMargins(0, 0, Ui.dp(c, 7), 0);
        lastRow.addView(dot, dlp);

        TextView equals = textKey("=", keyEqualsBackground(), Ui.INK, 30f, false, v -> onEquals());
        equals.setContentDescription("Igual");
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lastRow.addView(equals, elp);

        render();
    }

    public View view() { return root; }

    /** Se llama cuando cambian los datos de la app; la calculadora no depende de ellos. */
    public void refresh() {
        render();
    }

    // ------------------------------------------------------------------
    // Teclado: construcción
    // ------------------------------------------------------------------

    private GradientDrawable keyDigitBackground() {
        return Ui.gradient(new int[]{0xFFFFFFFF, 0xFFDDF7E2}, 24, 1.1f, 0xCCFFFFFF, c,
                GradientDrawable.Orientation.TOP_BOTTOM);
    }

    private GradientDrawable keyFuncBackground() {
        return Ui.gradient(new int[]{0xF2FFFFFF, 0xFFC9EBD3}, 24, 1.1f, 0xCCFFFFFF, c,
                GradientDrawable.Orientation.TOP_BOTTOM);
    }

    private GradientDrawable keyOpBackground() {
        return Ui.gradient(new int[]{Ui.DARK_PILL_2, Ui.DARK_PILL}, 24, 1.1f, 0x66A8FF7A, c,
                GradientDrawable.Orientation.TOP_BOTTOM);
    }

    private GradientDrawable keyEqualsBackground() {
        return Ui.gradient(new int[]{0xFFC8FF9F, 0xFF84E65C}, 24, 1.2f, 0xCCFFFFFF, c,
                GradientDrawable.Orientation.TOP_BOTTOM);
    }

    private void addKeyRow(LinearLayout keypad, View... keys) {
        LinearLayout row = Ui.row(c);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        rlp.setMargins(0, 0, 0, Ui.dp(c, 7));
        keypad.addView(row, rlp);
        for (int i = 0; i < keys.length; i++) {
            View k = keys[i];
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i < keys.length - 1) lp.setMargins(0, 0, Ui.dp(c, 7), 0);
            row.addView(k, lp);
        }
    }

    private TextView textKey(String label, GradientDrawable bg, int textColor, float textSp,
                             boolean dangerText, View.OnClickListener click) {
        TextView tv = Ui.textCenter(c, label, textSp, textColor);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setMinHeight(Ui.dp(c, 44));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setBackground(Ui.ripple(bg, dangerText ? 0x55B3261E : 0x4406150F));
        tv.setElevation(Ui.dp(c, dangerText ? 2 : 1));
        tv.setOnClickListener(v -> {
            host.vibrate(8);
            click.onClick(v);
        });
        return tv;
    }

    private FrameLayout backspaceKey() {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(Ui.ripple(keyFuncBackground(), 0x4406150F));
        f.setClickable(true);
        f.setFocusable(true);
        f.setMinimumHeight(Ui.dp(c, 44));
        f.setContentDescription("Borrar el último número");
        f.setElevation(Ui.dp(c, 1));
        f.addView(new GlyphView(c, "backspace", 27, Ui.INK),
                new FrameLayout.LayoutParams(Ui.dp(c, 29), Ui.dp(c, 29), Gravity.CENTER));
        f.setOnClickListener(v -> {
            host.vibrate(8);
            onBackspace();
        });
        return f;
    }

    // ------------------------------------------------------------------
    // Lógica de calculadora
    // ------------------------------------------------------------------

    private void onDigit(char d) {
        if (error) clearState();
        if (justEvaluated) {
            clearState();
        }
        if (freshInput) {
            current = String.valueOf(d);
            freshInput = false;
        } else {
            if (digitCount(current) >= MAX_DIGITS) return;
            if (current.equals("0")) current = String.valueOf(d);
            else current += d;
        }
        render();
    }

    private void onDot() {
        if (error) clearState();
        if (justEvaluated) clearState();
        if (freshInput) {
            current = "0.";
            freshInput = false;
        } else if (!current.contains(".")) {
            current += ".";
        }
        render();
    }

    private void onOperator(char op) {
        if (error) return;
        if (pendingOp != 0 && !freshInput) {
            BigDecimal a = acc == null ? BigDecimal.ZERO : acc;
            BigDecimal b = parse(current);
            BigDecimal r = apply(a, pendingOp, b);
            if (r == null) {
                showDivideByZero();
                return;
            }
            acc = r;
            current = format(r);
        } else if (pendingOp == 0) {
            acc = parse(current);
        }
        pendingOp = op;
        freshInput = true;
        justEvaluated = false;
        expressionView.setText(pretty(format(acc == null ? BigDecimal.ZERO : acc)) + " " + opSymbol(op));
        render();
    }

    private void onEquals() {
        if (error || pendingOp == 0) return;
        BigDecimal a = acc == null ? BigDecimal.ZERO : acc;
        BigDecimal b = parse(current);
        BigDecimal r = apply(a, pendingOp, b);
        if (r == null) {
            showDivideByZero();
            return;
        }
        expressionView.setText(pretty(format(a)) + " " + opSymbol(pendingOp) + " "
                + pretty(format(b)) + " =");
        current = format(r);
        acc = null;
        pendingOp = 0;
        freshInput = true;
        justEvaluated = true;
        host.vibrate(12);
        render();
    }

    private void onPercent() {
        if (error) return;
        BigDecimal v = parse(current);
        if (acc != null && (pendingOp == '+' || pendingOp == '-')) {
            v = acc.multiply(v, MC).divide(BigDecimal.valueOf(100), MC);
        } else {
            v = v.divide(BigDecimal.valueOf(100), MC);
        }
        current = format(v);
        freshInput = true;
        justEvaluated = false;
        render();
    }

    private void onBackspace() {
        if (error) {
            clearState();
            render();
            return;
        }
        if (freshInput && pendingOp != 0) return; // esperando el segundo número
        if (justEvaluated) {
            justEvaluated = false;
            freshInput = false;
            expressionView.setText("");
        }
        if (freshInput) return;
        if (current.length() <= 1 || current.equals("-0")) {
            current = "0";
        } else {
            current = current.substring(0, current.length() - 1);
            if (current.isEmpty() || current.equals("-")) current = "0";
        }
        render();
    }

    private void onClearAll() {
        clearState();
        host.vibrate(10);
        render();
    }

    private void clearState() {
        current = "0";
        acc = null;
        pendingOp = 0;
        freshInput = true;
        justEvaluated = false;
        error = false;
        expressionView.setText("");
    }

    private void showDivideByZero() {
        current = "0";
        acc = null;
        pendingOp = 0;
        freshInput = true;
        justEvaluated = false;
        error = true;
        expressionView.setText("No se puede dividir entre 0");
        displayView.setText("Error");
        Ui.textSize(displayView, 32f);
        host.vibrate(16);
    }

    private void render() {
        if (error) return;
        displayView.setText(pretty(current));
        int len = pretty(current).length();
        float size;
        if (len <= 8) size = 40f;
        else if (len <= 10) size = 34f;
        else if (len <= 12) size = 28f;
        else if (len <= 14) size = 24f;
        else size = 20f;
        Ui.textSize(displayView, size);
    }

    private static BigDecimal parse(String s) {
        try {
            return new BigDecimal(s == null || s.isEmpty() || ".".equals(s) ? "0" : s);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private static BigDecimal apply(BigDecimal a, char op, BigDecimal b) {
        switch (op) {
            case '+': return a.add(b, MC);
            case '-': return a.subtract(b, MC);
            case '*': return a.multiply(b, MC);
            case '/':
                if (b.compareTo(BigDecimal.ZERO) == 0) return null;
                return a.divide(b, MC);
            default: return b;
        }
    }

    private static String opSymbol(char op) {
        if (op == '*') return "×";
        if (op == '/') return "÷";
        return String.valueOf(op);
    }

    private static int digitCount(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '0' && ch <= '9') n++;
        }
        return n;
    }

    private static String format(BigDecimal v) {
        if (v == null) return "0";
        if (v.compareTo(BigDecimal.ZERO) == 0) return "0";
        BigDecimal r = v.round(MC).stripTrailingZeros();
        if (r.scale() < 0) r = r.setScale(0, RoundingMode.HALF_UP);
        String s = r.toPlainString();
        if (s.length() > 15) {
            for (int p = 11; p >= 1; p--) {
                BigDecimal t = v.round(new MathContext(p, RoundingMode.HALF_UP)).stripTrailingZeros();
                if (t.scale() < 0) t = t.setScale(0, RoundingMode.HALF_UP);
                String ts = t.toPlainString();
                if (ts.length() <= 15) return ts;
            }
            String sci = v.round(new MathContext(10, RoundingMode.HALF_UP)).stripTrailingZeros().toString();
            if (sci.length() > 15) sci = v.round(new MathContext(7, RoundingMode.HALF_UP)).stripTrailingZeros().toString();
            return sci;
        }
        return s;
    }

    /** Agrega separadores de miles a la parte entera para leer mejor las cantidades. */
    private static String pretty(String raw) {
        if (raw == null || raw.isEmpty()) return "0";
        if (raw.indexOf('E') >= 0 || raw.indexOf('e') >= 0) return raw;
        boolean neg = raw.startsWith("-");
        String s = neg ? raw.substring(1) : raw;
        int dot = s.indexOf('.');
        String intPart = dot >= 0 ? s.substring(0, dot) : s;
        String frac = dot >= 0 ? s.substring(dot) : "";
        StringBuilder sb = new StringBuilder();
        int n = intPart.length();
        for (int i = 0; i < n; i++) {
            if (i > 0 && (n - i) % 3 == 0) sb.append(',');
            sb.append(intPart.charAt(i));
        }
        return (neg ? "-" : "") + sb + frac;
    }
}
