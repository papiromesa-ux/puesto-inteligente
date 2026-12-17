package com.puestointeligente.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.Iterator;

/**
 * Tarjeta / botón de cristal líquido: gradiente translúcido, brillo especular, borde luminoso,
 * ondas de agua al tocar y rebote tipo resorte.
 */
public class GlassView extends FrameLayout {
    private float radiusDp = 24f;
    private int topColor = Ui.GLASS_TOP;
    private int bottomColor = Ui.GLASS_BOTTOM;
    private boolean active = false;
    private boolean interactive = false;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint washPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final ArrayList<Wave> waves = new ArrayList<>();

    private int lastW, lastH;

    private static class Wave {
        float x, y;
        long start;
        int color;
        float power;
        Wave(float x, float y, long start, int color, float power) {
            this.x = x; this.y = y; this.start = start; this.color = color; this.power = power;
        }
    }

    public GlassView(Context context) { super(context); init(); }
    public GlassView(Context context, AttributeSet attrs) { super(context, attrs); init(); }
    public GlassView(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); init(); }

    private void init() {
        setWillNotDraw(false);
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(getContext(), radiusDp));
            }
        });
        setElevation(Ui.dp(getContext(), 2));
        fillPaint.setStyle(Paint.Style.FILL);
        glossPaint.setStyle(Paint.Style.FILL);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(Ui.dp(getContext(), 1.2f));
        activePaint.setStyle(Paint.Style.STROKE);
        activePaint.setStrokeWidth(Ui.dp(getContext(), 2.2f));
        wavePaint.setStyle(Paint.Style.STROKE);
        washPaint.setStyle(Paint.Style.FILL);
    }

    public GlassView setRadius(float dp) {
        if (this.radiusDp != dp) {
            this.radiusDp = dp;
            invalidateOutline();
            rebuildShaders(getWidth(), getHeight());
            invalidate();
        }
        return this;
    }

    public float getRadius() { return radiusDp; }

    public GlassView setGlassColors(int top, int bottom) {
        this.topColor = top;
        this.bottomColor = bottom;
        rebuildShaders(getWidth(), getHeight());
        invalidate();
        return this;
    }

    public void setTopColor(int color) { this.topColor = color; invalidate(); }
    public void setBottomColor(int color) { this.bottomColor = color; invalidate(); }

    public GlassView setInteractive(boolean value) {
        this.interactive = value;
        setClickable(value);
        setFocusable(value);
        if (value) {
            setSoundEffectsEnabled(false);
        }
        return this;
    }

    public boolean isInteractive() { return interactive; }

    public void setActive(boolean value) {
        if (this.active != value) {
            this.active = value;
            setElevation(Ui.dp(getContext(), value ? 4 : 2));
            invalidate();
        }
    }

    public boolean isActive() { return active; }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildShaders(w, h);
        invalidateOutline();
    }

    private void rebuildShaders(int w, int h) {
        if (w <= 0 || h <= 0) return;
        lastW = w; lastH = h;
        Context c = getContext();
        float r = Ui.dp(c, radiusDp);
        rect.set(0, 0, w, h);
        fillPaint.setShader(new LinearGradient(0, 0, w * 0.35f, h, topColor, bottomColor, Shader.TileMode.CLAMP));
        glossPaint.setShader(new RadialGradient(w * 0.16f, -h * 0.05f, Math.max(w, h) * 0.72f,
                new int[]{0x77FFFFFF, 0x1FFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        rimPaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xE6FFFFFF, 0x40FFFFFF, 0x559CFF66, 0x3306150F},
                new float[]{0f, 0.38f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        activePaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFFD6FFAE, 0xFF7CF04E, 0xFF4BD62E}, null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (w != lastW || h != lastH) rebuildShaders(w, h);
        float r = Ui.dp(getContext(), radiusDp);
        canvas.drawRoundRect(rect, r, r, fillPaint);
        canvas.drawRoundRect(rect, r, r, glossPaint);
        // sombra interior inferior para dar volumen
        Paint inner = washPaint;
        inner.setShader(new LinearGradient(0, h * 0.62f, 0, h, 0x0006150F, 0x1F06301F, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, r, r, inner);
        inner.setShader(null);
        canvas.drawRoundRect(rect, r, r, rimPaint);
        if (active) canvas.drawRoundRect(rect, r, r, activePaint);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        drawWaves(canvas);
    }

    private void drawWaves(Canvas canvas) {
        if (waves.isEmpty()) return;
        int w = getWidth(), h = getHeight();
        long now = SystemClock.uptimeMillis();
        Iterator<Wave> it = waves.iterator();
        boolean alive = false;
        while (it.hasNext()) {
            Wave wv = it.next();
            long age = now - wv.start;
            if (age < 0) { alive = true; continue; }
            float t = age / 620f;
            if (t >= 1f) { it.remove(); continue; }
            alive = true;
            float ease = 1f - (1f - t) * (1f - t) * (1f - t);
            float maxR = (float) Math.hypot(Math.max(wv.x, w - wv.x), Math.max(wv.y, h - wv.y));
            float radius = maxR * ease * wv.power;
            int alpha = (int) (120 * (1f - t));
            int rgb = wv.color & 0x00FFFFFF;
            wavePaint.setColor((alpha << 24) | rgb);
            wavePaint.setStrokeWidth(Ui.dp(getContext(), 2.6f) * (1f - t * 0.55f));
            canvas.drawCircle(wv.x, wv.y, radius, wavePaint);
            // segunda onda más suave
            int alpha2 = (int) (55 * (1f - t));
            wavePaint.setColor((alpha2 << 24) | rgb);
            canvas.drawCircle(wv.x, wv.y, radius * 0.72f, wavePaint);
            // brillo que se desvanece
            int washA = (int) (46 * (1f - t) * (1f - t));
            washPaint.setColor((washA << 24) | rgb);
            canvas.drawCircle(wv.x, wv.y, radius * 0.55f, washPaint);
        }
        if (alive) postInvalidateOnAnimation();
    }

    private void pressAnimation(boolean down) {
        animate().cancel();
        if (down) {
            animate().scaleX(0.965f).scaleY(0.965f).setDuration(85)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            animate().scaleX(1f).scaleY(1f).setDuration(330)
                    .setInterpolator(new OvershootInterpolator(2.8f)).start();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (interactive) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pressAnimation(true);
                waves.add(new Wave(e.getX(), e.getY(), SystemClock.uptimeMillis(), 0xFFFFFF, 0.6f));
                invalidate();
            } else if (action == MotionEvent.ACTION_UP) {
                pressAnimation(false);
                waves.add(new Wave(e.getX(), e.getY(), SystemClock.uptimeMillis(), 0xE8FFE0, 0.5f));
                invalidate();
            } else if (action == MotionEvent.ACTION_CANCEL) {
                pressAnimation(false);
            }
        }
        return super.onTouchEvent(e);
    }

    /** Dispara una onda manual (por ejemplo al sumar con teclado o desde código). */
    public void rippleAt(float x, float y) {
        waves.add(new Wave(x, y, SystemClock.uptimeMillis(), 0xE8FFE0, 0.7f));
        postInvalidateOnAnimation();
    }

    public void rippleCenter() {
        rippleAt(getWidth() / 2f, getHeight() / 2f);
    }
}
