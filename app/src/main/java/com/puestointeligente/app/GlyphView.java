package com.puestointeligente.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Iconos vectoriales dibujados con Canvas (equivalentes ligeros a SVG, sin imágenes pesadas).
 * Los de producto son a color; los de interfaz toman el color del texto.
 */
public class GlyphView extends View {
    public static final String[] PRODUCT_ICONS = {
        "apple", "pear", "grapes", "california", "orange", "plum", "strawberry",
        "mango", "kiwi", "guava", "jicama", "candy", "juice"
    };
    public static final String[] PRODUCT_ICON_LABELS = {
        "Manzana", "Pera", "Uvas", "California", "Cítrico", "Jocote/Ciruela", "Fresa",
        "Mango", "Kiwi", "Guayaba", "Jícama", "Dulce", "Jugo"
    };

    private String glyph;
    private int tint;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();

    public GlyphView(Context c, String glyph, float sizeDp, int tintColor) {
        super(c);
        this.glyph = glyph == null ? "apple" : glyph;
        this.tint = tintColor;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        setLayoutParams(new android.view.ViewGroup.LayoutParams(Ui.dp(c, sizeDp), Ui.dp(c, sizeDp)));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setGlyph(String g) { this.glyph = g == null ? "apple" : g; invalidate(); }
    public String getGlyph() { return glyph; }
    public void setTint(int color) { this.tint = color; invalidate(); }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = resolveSize(Ui.dp(getContext(), 24), widthMeasureSpec);
        int h = resolveSize(Ui.dp(getContext(), 24), heightMeasureSpec);
        int s = Math.min(w, h);
        setMeasuredDimension(s, s);
    }

    public static String iconForCategory(String categoryName) {
        if (categoryName == null) return "apple";
        String n = categoryName.toLowerCase();
        if (n.contains("manzana")) return "apple";
        if (n.contains("pera")) return "pear";
        if (n.contains("uva")) return "grapes";
        if (n.contains("california")) return "california";
        if (n.contains("cítrico") || n.contains("citrico") || n.contains("naranja") || n.contains("mandarina")) return "orange";
        if (n.contains("jocote")) return "plum";
        if (n.contains("fresa")) return "strawberry";
        if (n.contains("mango")) return "mango";
        if (n.contains("dulce") || n.contains("otro")) return "candy";
        return "apple";
    }

    public static String labelForIcon(String icon) {
        for (int i = 0; i < PRODUCT_ICONS.length; i++) {
            if (PRODUCT_ICONS[i].equals(icon)) return PRODUCT_ICON_LABELS[i];
        }
        return "Fruta";
    }

    private boolean isProductGlyph() {
        for (String s : PRODUCT_ICONS) if (s.equals(glyph)) return true;
        return false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float s = Math.min(w, h) / 24f;
        canvas.save();
        canvas.translate((w - 24f * s) / 2f, (h - 24f * s) / 2f);
        canvas.scale(s, s);
        if (isProductGlyph()) drawProduct(canvas, glyph);
        else drawUi(canvas, glyph, tint);
        canvas.restore();
    }

    // ------------------------------------------------------------------
    // Primitivas
    // ------------------------------------------------------------------

    private void fillPath(Canvas c, int color, Path p) {
        fill.setColor(color);
        fill.setAlpha((color >>> 24) & 0xFF);
        c.drawPath(p, fill);
    }

    private void fillCircle(Canvas c, float x, float y, float r, int color) {
        fill.setColor(color);
        c.drawCircle(x, y, r, fill);
    }

    private void fillOval(Canvas c, float l, float t, float r, float b, int color) {
        fill.setColor(color);
        c.drawOval(l, t, r, b, fill);
    }

    private void fillRound(Canvas c, float l, float t, float r, float b, float rad, int color) {
        fill.setColor(color);
        c.drawRoundRect(l, t, r, b, rad, rad, fill);
    }

    private void drawPathFill(Canvas c, int color, String data, float ox, float oy) {
        // no se usa parser SVG: los trazos se construyen con Path
    }

    private void strokePath(Canvas c, int color, float width, Path p) {
        stroke.setColor(color);
        stroke.setStrokeWidth(width);
        c.drawPath(p, stroke);
    }

    private void line(Canvas c, int color, float width, float x1, float y1, float x2, float y2) {
        stroke.setColor(color);
        stroke.setStrokeWidth(width);
        c.drawLine(x1, y1, x2, y2, stroke);
    }

    private void poly(Canvas c, int color, float width, boolean close, float... pts) {
        path.reset();
        path.moveTo(pts[0], pts[1]);
        for (int i = 2; i < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
        if (close) path.close();
        strokePath(c, color, width, path);
    }

    private void arc(Canvas c, int color, float width, float l, float t, float r, float b,
                     float startAngle, float sweep, boolean useCenter, boolean fillStyle) {
        path.reset();
        rf.set(l, t, r, b);
        path.addArc(rf, startAngle, sweep);
        if (useCenter) path.lineTo((l + r) / 2f, (t + b) / 2f);
        if (fillStyle) fillPath(c, color, path);
        else {
            if (useCenter) path.close();
            strokePath(c, color, width, path);
        }
    }

    // ------------------------------------------------------------------
    // Iconos de interfaz (monocromo)
    // ------------------------------------------------------------------

    private void drawUi(Canvas c, String g, int color) {
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        switch (g) {
            case "bag": {
                poly(c, color, 2.1f, true, 4.2f, 8.2f, 19.8f, 8.2f, 18.2f, 20.5f, 5.8f, 20.5f);
                path.reset();
                path.moveTo(8.4f, 9.4f);
                path.cubicTo(8.4f, 3.4f, 15.6f, 3.4f, 15.6f, 9.4f);
                strokePath(c, color, 2.1f, path);
                line(c, color, 2.1f, 9.6f, 15.8f, 14.4f, 15.8f);
                break;
            }
            case "receipt": {
                poly(c, color, 2.0f, false, 6f, 21f, 6f, 3.4f, 18f, 3.4f, 18f, 21f, 15f, 19f, 12f, 21.2f, 9f, 19f, 6f, 21f);
                line(c, color, 1.9f, 9f, 8.4f, 15f, 8.4f);
                line(c, color, 1.9f, 9f, 12.2f, 15f, 12.2f);
                line(c, color, 1.9f, 9f, 15.2f, 12.2f, 15.2f);
                break;
            }
            case "camera": {
                poly(c, color, 2.1f, true, 3.4f, 7.6f, 8f, 7.6f, 9.2f, 5f, 14.8f, 5f, 16f, 7.6f, 20.6f, 7.6f, 20.6f, 19.6f, 3.4f, 19.6f);
                stroke.setColor(color);
                stroke.setStrokeWidth(2.1f);
                c.drawCircle(12f, 13.4f, 3.4f, stroke);
                fillCircle(c, 18f, 10.4f, 0.95f, color);
                break;
            }
            case "sparkles": {
                path.reset();
                path.moveTo(10.5f, 2.6f);
                path.cubicTo(11.2f, 6.6f, 13.2f, 8.5f, 17.4f, 9.3f);
                path.cubicTo(13.2f, 10.1f, 11.2f, 12f, 10.5f, 16f);
                path.cubicTo(9.8f, 12f, 7.8f, 10.1f, 3.6f, 9.3f);
                path.cubicTo(7.8f, 8.5f, 9.8f, 6.6f, 10.5f, 2.6f);
                path.close();
                fillPath(c, color, path);
                path.reset();
                path.moveTo(18.2f, 13.4f);
                path.cubicTo(18.5f, 15.4f, 19.4f, 16.4f, 21.4f, 16.8f);
                path.cubicTo(19.4f, 17.2f, 18.5f, 18.2f, 18.2f, 20.2f);
                path.cubicTo(17.9f, 18.2f, 17f, 17.2f, 15f, 16.8f);
                path.cubicTo(17f, 16.4f, 17.9f, 15.4f, 18.2f, 13.4f);
                path.close();
                fillPath(c, color, path);
                break;
            }
            case "gear": {
                stroke.setColor(color);
                stroke.setStrokeWidth(2f);
                c.drawCircle(12f, 12f, 3.2f, stroke);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    float cx = (float) Math.cos(a), sy = (float) Math.sin(a);
                    line(c, color, 2.8f, 12 + cx * 6f, 12 + sy * 6f, 12 + cx * 9f, 12 + sy * 9f);
                }
                break;
            }
            case "mic": {
                fillRound(c, 9f, 2.6f, 15f, 13.4f, 3f, color);
                arc(c, color, 2f, 5.2f, 8.2f, 18.8f, 19.2f, 0f, 180f, false, false);
                line(c, color, 2f, 12f, 19f, 12f, 22f);
                line(c, color, 2f, 8f, 22f, 16f, 22f);
                break;
            }
            case "mic_off": {
                fillRound(c, 9f, 2.6f, 15f, 13.4f, 3f, color);
                arc(c, color, 2f, 5.2f, 8.2f, 18.8f, 19.2f, 0f, 180f, false, false);
                line(c, color, 2f, 12f, 19f, 12f, 22f);
                line(c, color, 2f, 8f, 22f, 16f, 22f);
                line(c, color, 2.3f, 3.5f, 3f, 20.5f, 21f);
                break;
            }
            case "send": {
                poly(c, color, 2f, true, 3f, 20.4f, 21.4f, 12f, 3f, 3.6f, 6f, 11f, 14f, 12f, 6f, 13f);
                break;
            }
            case "lock": {
                arc(c, color, 2.3f, 7.4f, 3.2f, 16.6f, 16f, 180f, 180f, false, false);
                stroke.setColor(color);
                stroke.setStrokeWidth(2.2f);
                rf.set(4.6f, 10.4f, 19.4f, 21.4f);
                c.drawRoundRect(rf, 3.4f, 3.4f, stroke);
                fillCircle(c, 12f, 14.8f, 1.8f, color);
                fillRound(c, 11f, 14.8f, 13f, 18.6f, 1f, color);
                break;
            }
            case "unlock": {
                path.reset();
                path.moveTo(7.4f, 10.4f);
                path.lineTo(7.4f, 7.2f);
                path.cubicTo(7.4f, 3.2f, 16.6f, 3.2f, 16.6f, 7.2f);
                strokePath(c, color, 2.3f, path);
                stroke.setColor(color);
                stroke.setStrokeWidth(2.2f);
                rf.set(4.6f, 10.4f, 19.4f, 21.4f);
                c.drawRoundRect(rf, 3.4f, 3.4f, stroke);
                fillCircle(c, 12f, 14.8f, 1.8f, color);
                fillRound(c, 11f, 14.8f, 13f, 18.6f, 1f, color);
                break;
            }
            case "plus":
                line(c, color, 2.5f, 12f, 4.5f, 12f, 19.5f);
                line(c, color, 2.5f, 4.5f, 12f, 19.5f, 12f);
                break;
            case "minus":
                line(c, color, 2.5f, 4.5f, 12f, 19.5f, 12f);
                break;
            case "trash": {
                line(c, color, 2f, 4f, 6.6f, 20f, 6.6f);
                poly(c, color, 2f, false, 9f, 6.6f, 9f, 3.6f, 15f, 3.6f, 15f, 6.6f);
                poly(c, color, 2f, false, 6.2f, 6.8f, 7.2f, 21f, 16.8f, 21f, 17.8f, 6.8f);
                line(c, color, 1.8f, 10.2f, 10.4f, 10.7f, 18f);
                line(c, color, 1.8f, 13.8f, 10.4f, 13.3f, 18f);
                break;
            }
            case "edit": {
                poly(c, color, 2f, true, 4f, 20f, 4.8f, 15.4f, 15.6f, 4.6f, 19.4f, 8.4f, 8.8f, 19.2f);
                line(c, color, 2f, 13.8f, 6.4f, 17.6f, 10.2f);
                break;
            }
            case "image": {
                poly(c, color, 2f, true, 3.6f, 5.2f, 20.4f, 5.2f, 20.4f, 19.2f, 3.6f, 19.2f);
                fillCircle(c, 8.4f, 9.4f, 1.6f, color);
                poly(c, color, 1.9f, false, 4.6f, 17.2f, 9.8f, 12.2f, 13f, 15.2f, 15.8f, 12.6f, 19.6f, 16.6f);
                break;
            }
            case "search":
                stroke.setColor(color);
                stroke.setStrokeWidth(2.3f);
                c.drawCircle(10.4f, 10.4f, 6.2f, stroke);
                line(c, color, 2.4f, 15f, 15f, 20.6f, 20.6f);
                break;
            case "close":
                line(c, color, 2.5f, 5.4f, 5.4f, 18.6f, 18.6f);
                line(c, color, 2.5f, 18.6f, 5.4f, 5.4f, 18.6f);
                break;
            case "check":
                poly(c, color, 2.6f, false, 4.4f, 12.4f, 9.8f, 17.8f, 19.6f, 6.4f);
                break;
            case "chevron_left":
                poly(c, color, 2.5f, false, 15f, 4.6f, 8f, 12f, 15f, 19.4f);
                break;
            case "chevron_right":
                poly(c, color, 2.5f, false, 9f, 4.6f, 16f, 12f, 9f, 19.4f);
                break;
            case "arrow_up":
                line(c, color, 2.4f, 12f, 3.4f, 12f, 20f);
                poly(c, color, 2.4f, false, 6.2f, 9.2f, 12f, 3.4f, 17.8f, 9.2f);
                break;
            case "arrow_down":
                line(c, color, 2.4f, 12f, 20.6f, 12f, 4f);
                poly(c, color, 2.4f, false, 6.2f, 14.8f, 12f, 20.6f, 17.8f, 14.8f);
                break;
            case "user": {
                fillCircle(c, 12f, 7.6f, 3.8f, color);
                path.reset();
                path.moveTo(4.2f, 20.6f);
                path.cubicTo(4.2f, 14.8f, 19.8f, 14.8f, 19.8f, 20.6f);
                path.close();
                fillPath(c, color, path);
                break;
            }
            case "share": {
                fillCircle(c, 6f, 12f, 2.3f, color);
                fillCircle(c, 17.6f, 5.6f, 2.3f, color);
                fillCircle(c, 17.6f, 18.4f, 2.3f, color);
                line(c, color, 1.9f, 8f, 11f, 15.7f, 6.8f);
                line(c, color, 1.9f, 8f, 13f, 15.7f, 17.2f);
                break;
            }
            case "volume":
            case "volume_off": {
                path.reset();
                path.moveTo(3.6f, 9.4f);
                path.lineTo(7.2f, 9.4f);
                path.lineTo(11.6f, 5.2f);
                path.lineTo(11.6f, 18.8f);
                path.lineTo(7.2f, 14.6f);
                path.lineTo(3.6f, 14.6f);
                path.close();
                fillPath(c, color, path);
                if ("volume".equals(g)) {
                    arc(c, color, 1.9f, 12.4f, 7.8f, 19.4f, 16.2f, -55f, 110f, false, false);
                    arc(c, color, 1.9f, 13.4f, 5.2f, 22.2f, 18.8f, -52f, 104f, false, false);
                } else {
                    line(c, color, 2.2f, 15f, 9.4f, 20.6f, 15f);
                    line(c, color, 2.2f, 20.6f, 9.4f, 15f, 15f);
                }
                break;
            }
            case "key": {
                stroke.setColor(color);
                stroke.setStrokeWidth(2.2f);
                c.drawCircle(8f, 15.4f, 4.2f, stroke);
                line(c, color, 2.3f, 11.2f, 12.4f, 20.6f, 3f);
                line(c, color, 2.2f, 17.4f, 6.2f, 20f, 8.8f);
                line(c, color, 2.2f, 20.4f, 5.2f, 22.6f, 7.8f);
                break;
            }
            case "shield": {
                poly(c, color, 2.1f, true, 12f, 2.8f, 19.6f, 5.6f, 19.6f, 11.2f, 18f, 16.6f, 12f, 21.4f, 6f, 16.6f, 4.4f, 11.2f, 4.4f, 5.6f);
                poly(c, color, 2.1f, false, 8.2f, 11.8f, 11f, 14.6f, 15.8f, 9.4f);
                break;
            }
            case "fingerprint": {
                arc(c, color, 1.9f, 6.2f, 3.6f, 17.8f, 14.8f, 200f, 140f, false, false);
                arc(c, color, 1.9f, 4f, 5.2f, 20f, 16.2f, 208f, 124f, false, false);
                arc(c, color, 1.9f, 7.8f, 7.6f, 16.2f, 16.8f, 186f, 168f, false, false);
                arc(c, color, 1.9f, 9.6f, 10.2f, 14.4f, 18.4f, 182f, 176f, false, false);
                arc(c, color, 1.9f, 10.8f, 12.6f, 13.2f, 20.4f, 190f, 160f, false, false);
                arc(c, color, 1.9f, 6f, 17.6f, 9.6f, 22.4f, 270f, 70f, false, false);
                break;
            }
            case "backspace": {
                poly(c, color, 2.1f, true, 8.2f, 4.6f, 20.6f, 4.6f, 20.6f, 19.4f, 8.2f, 19.4f, 3f, 12f);
                line(c, color, 2.1f, 11.2f, 9f, 16.8f, 15f);
                line(c, color, 2.1f, 16.8f, 9f, 11.2f, 15f);
                break;
            }
            case "flash": {
                poly(c, color, 2f, true, 13.4f, 2.4f, 5.4f, 13.4f, 11.2f, 13.4f, 9.8f, 21.6f, 18.6f, 10.2f, 12.6f, 10.2f);
                fillPath(c, color, path);
                break;
            }
            case "flip": {
                arc(c, color, 2.1f, 4f, 4f, 20f, 20f, 200f, 140f, false, false);
                poly(c, color, 2.1f, false, 2.8f, 9.8f, 5.4f, 5f, 9.4f, 7.2f);
                arc(c, color, 2.1f, 4f, 4f, 20f, 20f, 20f, 140f, false, false);
                poly(c, color, 2.1f, false, 21.2f, 14.2f, 18.6f, 19f, 14.6f, 16.8f);
                fillCircle(c, 12f, 12f, 2.2f, color);
                break;
            }
            case "shutter": {
                stroke.setColor(color);
                stroke.setStrokeWidth(2f);
                c.drawCircle(12f, 12f, 9f, stroke);
                fillCircle(c, 12f, 12f, 6f, color);
                break;
            }
            case "money": {
                poly(c, color, 2f, true, 2.8f, 6.2f, 21.2f, 6.2f, 21.2f, 17.8f, 2.8f, 17.8f);
                stroke.setColor(color);
                stroke.setStrokeWidth(2f);
                c.drawCircle(12f, 12f, 3.4f, stroke);
                line(c, color, 1.8f, 6.2f, 12f, 6.2f, 12f);
                line(c, color, 1.8f, 17.8f, 12f, 17.8f, 12f);
                break;
            }
            case "info": {
                stroke.setColor(color);
                stroke.setStrokeWidth(2.1f);
                c.drawCircle(12f, 12f, 9f, stroke);
                fillCircle(c, 12f, 7.6f, 1.3f, color);
                line(c, color, 2.2f, 12f, 11f, 12f, 17f);
                break;
            }
            case "clock": {
                stroke.setColor(color);
                stroke.setStrokeWidth(2.1f);
                c.drawCircle(12f, 12f, 9f, stroke);
                poly(c, color, 2.1f, false, 12f, 7f, 12f, 12.2f, 16f, 14.6f);
                break;
            }
            case "undo": {
                arc(c, color, 2.2f, 5f, 6f, 19.6f, 19.4f, 0f, 180f, false, false);
                poly(c, color, 2.2f, false, 2.8f, 12.4f, 7.4f, 8f, 11.6f, 12.6f);
                break;
            }
            case "dots":
                fillCircle(c, 5f, 12f, 1.8f, color);
                fillCircle(c, 12f, 12f, 1.8f, color);
                fillCircle(c, 19f, 12f, 1.8f, color);
                break;
            case "stop":
                fillRound(c, 6f, 6f, 18f, 18f, 2.6f, color);
                break;
            case "calc": {
                stroke.setColor(color);
                stroke.setStrokeWidth(2f);
                rf.set(4.6f, 2.6f, 19.4f, 21.4f);
                c.drawRoundRect(rf, 3.2f, 3.2f, stroke);
                fillRound(c, 7.6f, 5.6f, 16.4f, 9.4f, 1.1f, color);
                fillCircle(c, 8.7f, 12.9f, 1.15f, color);
                fillCircle(c, 12f, 12.9f, 1.15f, color);
                fillCircle(c, 15.3f, 12.9f, 1.15f, color);
                fillCircle(c, 8.7f, 16.6f, 1.15f, color);
                fillCircle(c, 12f, 16.6f, 1.15f, color);
                fillCircle(c, 15.3f, 16.6f, 1.15f, color);
                break;
            }
            case "gallery":
            case "copy": {
                fillRound(c, 8f, 8f, 20.4f, 20.4f, 2.6f, color);
                poly(c, color, 2f, false, 4.2f, 15.8f, 4.2f, 4.2f, 15.8f, 4.2f);
                break;
            }
            case "video":
            case "play": {
                if ("video".equals(g)) {
                    stroke.setColor(color);
                    stroke.setStrokeWidth(2.1f);
                    rf.set(2.8f, 5.8f, 21.2f, 18.2f);
                    c.drawRoundRect(rf, 3.2f, 3.2f, stroke);
                }
                path.reset();
                path.moveTo(9.8f, 8.6f);
                path.lineTo(15.8f, 12f);
                path.lineTo(9.8f, 15.4f);
                path.close();
                fillPath(c, color, path);
                break;
            }
            case "eye": {
                path.reset();
                path.moveTo(2.6f, 12f);
                path.cubicTo(6f, 6f, 18f, 6f, 21.4f, 12f);
                path.cubicTo(18f, 18f, 6f, 18f, 2.6f, 12f);
                strokePath(c, color, 2.1f, path);
                fillCircle(c, 12f, 12f, 2.8f, color);
                break;
            }
            case "eye_off": {
                path.reset();
                path.moveTo(2.6f, 12f);
                path.cubicTo(6f, 6f, 18f, 6f, 21.4f, 12f);
                path.cubicTo(18f, 18f, 6f, 18f, 2.6f, 12f);
                strokePath(c, color, 2.1f, path);
                fillCircle(c, 12f, 12f, 2.8f, color);
                line(c, color, 2.3f, 4f, 4f, 20f, 20f);
                break;
            }
            default:
                fillCircle(c, 12f, 12f, 6f, color);
                break;
        }
        // restaurar estilos por si el Canvas se reutiliza
        fill.setAlpha(255);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    // ------------------------------------------------------------------
    // Iconos de producto (a color)
    // ------------------------------------------------------------------

    private void leaf(Canvas c, float x, float y) {
        path.reset();
        path.moveTo(x, y);
        path.cubicTo(x + 0.4f, y - 2.8f, x + 3.2f, y - 4.2f, x + 6f, y - 3.6f);
        path.cubicTo(x + 5.4f, y - 0.8f, x + 3.2f, y + 0.6f, x, y);
        path.close();
        fillPath(c, 0xFF63D857, path);
    }

    private void stem(Canvas c, float x1, float y1, float x2, float y2) {
        line(c, 0xFF8A5A2B, 1.6f, x1, y1, x2, y2);
    }

    private void drawProduct(Canvas c, String g) {
        switch (g) {
            case "apple": {
                path.reset();
                path.moveTo(12f, 7.6f);
                path.cubicTo(10.6f, 6.2f, 7.2f, 6.2f, 5.7f, 8.7f);
                path.cubicTo(4.2f, 11.4f, 5.4f, 15.8f, 8f, 18.2f);
                path.cubicTo(9.2f, 19.4f, 10.6f, 18.9f, 12f, 18.9f);
                path.cubicTo(13.4f, 18.9f, 14.8f, 19.4f, 16f, 18.2f);
                path.cubicTo(18.6f, 15.8f, 19.8f, 11.4f, 18.3f, 8.7f);
                path.cubicTo(16.8f, 6.2f, 13.4f, 6.2f, 12f, 7.6f);
                path.close();
                fillPath(c, 0xFFFF5A5F, path);
                fillOval(c, 13.2f, 9.2f, 18.2f, 17.6f, 0x33B71C1C);
                fillOval(c, 7.1f, 9.2f, 8.8f, 13.6f, 0x99FFFFFF);
                leaf(c, 12.3f, 7.3f);
                stem(c, 12f, 7.5f, 12f, 4.6f);
                break;
            }
            case "pear": {
                path.reset();
                path.moveTo(12f, 5.4f);
                path.cubicTo(9.9f, 5.4f, 8.9f, 7.4f, 9f, 9.3f);
                path.cubicTo(7.1f, 11.2f, 6.2f, 14f, 7.4f, 16.6f);
                path.cubicTo(8.6f, 19.2f, 15.4f, 19.2f, 16.6f, 16.6f);
                path.cubicTo(17.8f, 14f, 16.9f, 11.2f, 15f, 9.3f);
                path.cubicTo(15.1f, 7.4f, 14.1f, 5.4f, 12f, 5.4f);
                path.close();
                fillPath(c, 0xFFD3ED63, path);
                fillOval(c, 12.8f, 10.2f, 17.3f, 17.2f, 0x55FF9E4F);
                fillOval(c, 8.4f, 11.4f, 10f, 15.2f, 0x99FFFFFF);
                leaf(c, 12.4f, 6.1f);
                stem(c, 12f, 5.8f, 12f, 2.9f);
                break;
            }
            case "grapes": {
                int[] cols = {0xFF9B6BFF, 0xFF7B44F2, 0xFFB18CFF};
                float[][] pts = {{8.6f, 10.2f}, {12f, 9.3f}, {15.4f, 10.2f}, {10.2f, 13.2f}, {13.8f, 13.2f}, {12f, 16.2f}, {10.6f, 18.6f}, {13.4f, 18.6f}};
                for (int i = 0; i < pts.length; i++) {
                    fillCircle(c, pts[i][0], pts[i][1], 2.25f, cols[i % cols.length]);
                    fillCircle(c, pts[i][0] - 0.65f, pts[i][1] - 0.7f, 0.55f, 0x77FFFFFF);
                }
                leaf(c, 12.2f, 6.8f);
                stem(c, 12f, 7.2f, 12.6f, 3.8f);
                break;
            }
            case "california": {
                fillCircle(c, 12f, 12.8f, 6.7f, 0xFFFFB13D);
                fillOval(c, 11f, 10.4f, 19.2f, 19.4f, 0x66FF6B4A);
                fillCircle(c, 12f, 12.8f, 6.7f, 0x00000000);
                path.reset();
                path.moveTo(12f, 6.2f);
                path.cubicTo(13f, 3.4f, 16.4f, 2.6f, 18.8f, 3.2f);
                path.cubicTo(18.2f, 6.2f, 15.4f, 7.6f, 12f, 6.2f);
                path.close();
                fillPath(c, 0xFF59CC4E, path);
                stem(c, 12.1f, 6.8f, 12.2f, 4.4f);
                fillOval(c, 7.8f, 8.8f, 9.7f, 12.8f, 0x99FFFFFF);
                break;
            }
            case "orange": {
                fillCircle(c, 12f, 13f, 6.5f, 0xFFFF9F1C);
                fillCircle(c, 12f, 13f, 6.5f, 0x00000000);
                fillCircle(c, 12.2f, 13.2f, 1.1f, 0xFFD97706);
                fillOval(c, 7.5f, 9f, 9.3f, 12.8f, 0x99FFFFFF);
                leaf(c, 12.3f, 6.5f);
                stem(c, 12f, 6.6f, 12f, 4.2f);
                break;
            }
            case "plum": {
                c.save();
                c.rotate(-18f, 12f, 12f);
                fillOval(c, 7.2f, 4.6f, 16.8f, 19.6f, 0xFF8E44AD);
                fillOval(c, 11.4f, 7f, 16.2f, 18.8f, 0x556A1B8A);
                fillOval(c, 8.8f, 7.2f, 10.8f, 11.2f, 0x99FFFFFF);
                path.reset();
                path.moveTo(12f, 5.2f);
                path.cubicTo(10.6f, 9f, 13.2f, 14f, 12f, 19f);
                strokePath(c, 0xAA5B2C6F, 1.2f, path);
                c.restore();
                leaf(c, 12.4f, 5.8f);
                stem(c, 12f, 5.6f, 12.4f, 2.8f);
                break;
            }
            case "strawberry": {
                path.reset();
                path.moveTo(12f, 20.4f);
                path.cubicTo(8.6f, 18.4f, 5.6f, 14.2f, 5.9f, 10.6f);
                path.cubicTo(6.1f, 8.2f, 8.2f, 7f, 10f, 7.5f);
                path.cubicTo(11f, 7.7f, 11.6f, 8.2f, 12f, 8.8f);
                path.cubicTo(12.4f, 8.2f, 13f, 7.7f, 14f, 7.5f);
                path.cubicTo(15.8f, 7f, 17.9f, 8.2f, 18.1f, 10.6f);
                path.cubicTo(18.4f, 14.2f, 15.4f, 18.4f, 12f, 20.4f);
                path.close();
                fillPath(c, 0xFFFF4D5E, path);
                fillOval(c, 14.2f, 10.4f, 17.4f, 16.8f, 0x33A31325);
                // coronita verde
                path.reset();
                path.moveTo(8f, 7.8f);
                path.lineTo(8.6f, 4.4f);
                path.lineTo(10.4f, 6.6f);
                path.lineTo(12f, 3.4f);
                path.lineTo(13.6f, 6.6f);
                path.lineTo(15.4f, 4.4f);
                path.lineTo(16f, 7.8f);
                path.close();
                fillPath(c, 0xFF58CC52, path);
                int seed = 0xFFFFE082;
                fillOval(c, 8.6f, 10.6f, 9.5f, 11.8f, seed);
                fillOval(c, 12f, 10.2f, 12.9f, 11.4f, seed);
                fillOval(c, 15f, 10.8f, 15.9f, 12f, seed);
                fillOval(c, 10.2f, 13.6f, 11.1f, 14.8f, seed);
                fillOval(c, 13.4f, 13.8f, 14.3f, 15f, seed);
                fillOval(c, 11.6f, 16.6f, 12.5f, 17.8f, seed);
                break;
            }
            case "mango": {
                c.save();
                c.rotate(-24f, 12f, 12f);
                fillOval(c, 5.6f, 7.8f, 18.4f, 16.6f, 0xFFFFC43D);
                fillOval(c, 12f, 7.8f, 18.4f, 13.8f, 0x88FF6B4A);
                fillOval(c, 8f, 9.6f, 10f, 13.4f, 0x99FFFFFF);
                c.restore();
                leaf(c, 11.6f, 7.4f);
                stem(c, 11.4f, 7.4f, 11.8f, 4.6f);
                break;
            }
            case "kiwi": {
                fillCircle(c, 12f, 13f, 7.4f, 0xFF8B5A2B);
                fillCircle(c, 12f, 13f, 6.3f, 0xFF8BC34A);
                fillCircle(c, 12f, 13f, 3.4f, 0xFFE4F59A);
                fillCircle(c, 12f, 13f, 1.5f, 0xFFFBFFE8);
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI * 2 * i / 10.0;
                    fillCircle(c, 12 + (float) Math.cos(a) * 4.4f, 13 + (float) Math.sin(a) * 4.4f, 0.55f, 0xDD1B1B1B);
                }
                break;
            }
            case "guava": {
                fillCircle(c, 12f, 13.2f, 6.5f, 0xFFAFD655);
                fillOval(c, 12.4f, 10.6f, 18.4f, 18.4f, 0x55FFD54F);
                fillOval(c, 7.7f, 9.6f, 9.6f, 13.4f, 0x99FFFFFF);
                leaf(c, 12.3f, 6.8f);
                stem(c, 12f, 7f, 12f, 4.3f);
                fillCircle(c, 16.8f, 16.4f, 0.9f, 0x88FF7A8A);
                fillCircle(c, 15.2f, 14.2f, 0.7f, 0x88FF7A8A);
                break;
            }
            case "jicama": {
                fillCircle(c, 12f, 13.4f, 6.5f, 0xFFD8B98D);
                fillOval(c, 12.4f, 10.6f, 18.2f, 19f, 0x44A67C52);
                fillOval(c, 7.6f, 9.6f, 9.6f, 13.6f, 0x99FFFFFF);
                path.reset();
                path.moveTo(12f, 7.2f);
                path.cubicTo(11.4f, 5f, 12.4f, 3.2f, 14.4f, 2.6f);
                strokePath(c, 0xFF9C6B3C, 1.7f, path);
                leaf(c, 12.2f, 6.4f);
                break;
            }
            case "candy": {
                poly(c, 0xFFFF8FB1, 1.2f, true, 2.2f, 8.4f, 6.8f, 12f, 2.2f, 15.6f);
                poly(c, 0xFFFF8FB1, 1.2f, true, 21.8f, 8.4f, 17.2f, 12f, 21.8f, 15.6f);
                fillPath(c, 0xFFFF8FB1, path);
                fillRound(c, 6.2f, 7.8f, 17.8f, 16.2f, 4f, 0xFFFF6B9A);
                line(c, 0xCCFFFFFF, 1.6f, 9.4f, 8.8f, 12.2f, 14.6f);
                line(c, 0xCCFFFFFF, 1.6f, 13f, 9.2f, 15.2f, 14.2f);
                fillOval(c, 7.4f, 9.2f, 10.4f, 10.8f, 0x88FFFFFF);
                break;
            }
            case "juice": {
                poly(c, 0xFFFFFFFF, 1.6f, true, 6.6f, 5f, 17.4f, 5f, 15.6f, 21f, 8.4f, 21f);
                fillPath(c, 0xCCFFFFFF, path);
                // jugo
                path.reset();
                path.moveTo(7.6f, 9.2f);
                path.lineTo(16.4f, 9.2f);
                path.lineTo(15.1f, 19.8f);
                path.lineTo(8.9f, 19.8f);
                path.close();
                fillPath(c, 0xFFFF9F1C, path);
                line(c, 0xFFFF5A5F, 1.7f, 14.4f, 2.6f, 11.8f, 10.6f);
                fillCircle(c, 17f, 7f, 2.9f, 0xFFFFB13D);
                fillCircle(c, 17f, 7f, 2.0f, 0xFFFFE08A);
                fillRound(c, 6.4f, 4.4f, 17.6f, 6.2f, 1f, 0xFFE8FFF0);
                fillOval(c, 8.4f, 11f, 9.8f, 16.4f, 0x88FFFFFF);
                break;
            }
            default:
                drawProduct(c, "apple");
                break;
        }
    }
}
