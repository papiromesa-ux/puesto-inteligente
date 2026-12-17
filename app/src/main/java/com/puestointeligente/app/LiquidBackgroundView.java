package com.puestointeligente.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Fondo animado verde oscuro con luz de agua, ondas caústicas y partículas. */
public class LiquidBackgroundView extends View {
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint blobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint speckPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float[][] blobs = {
        // cx, cy, radius factor, dx, dy, speed, phase
        {0.12f, 0.10f, 0.78f, 0.10f, 0.06f, 0.8f, 0.00f},
        {0.94f, 0.32f, 0.62f, 0.08f, 0.10f, 1.1f, 0.30f},
        {0.36f, 0.82f, 0.72f, 0.12f, 0.05f, 0.7f, 0.55f},
        {0.88f, 0.94f, 0.58f, 0.07f, 0.08f, 0.9f, 0.80f},
        {0.02f, 0.62f, 0.50f, 0.08f, 0.07f, 1.3f, 0.15f},
    };
    private final int[] blobColors = {0x4D54FF9A, 0x5900D989, 0x4029E89B, 0x3638FFD0, 0x227DFFC0};
    private final Paint[] blobPaints = new Paint[blobs.length];
    private final int[] blobRadii = new int[blobs.length];
    private float phase = 0f;
    private ValueAnimator animator;
    private boolean attached = false;
    private boolean enabled = true;

    public LiquidBackgroundView(Context context) {
        super(context);
        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeCap(Paint.Cap.ROUND);
        wavePaint.setColor(0x1FFFFFFF);
        speckPaint.setColor(0x33F0FFE0);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        basePaint.setShader(new LinearGradient(0, 0, w * 0.3f, h,
                new int[]{0xFF021711, 0xFF052E20, 0xFF031C14, 0xFF02140F},
                new float[]{0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        wavePaint.setStrokeWidth(Ui.dp(getContext(), 1.4f));
        int max = Math.max(w, h);
        int min = Math.min(w, h);
        for (int i = 0; i < blobs.length; i++) {
            blobRadii[i] = Math.round(blobs[i][2] * max);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            int col = blobColors[i];
            int rgb = col & 0x00FFFFFF;
            int a = (col >>> 24) & 0xFF;
            p.setShader(new RadialGradient(0, 0, blobRadii[i],
                    new int[]{(a << 24) | rgb, ((int) (a * 0.42f) << 24) | rgb, (rgb & 0xFFFFFF)},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            blobPaints[i] = p;
        }
    }

    public void setAnimating(boolean enabled) {
        this.enabled = enabled;
        if (enabled) start(); else stop();
    }

    private void start() {
        if (!attached || !enabled) return;
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(30000L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
        }
        if (!animator.isStarted()) animator.start();
    }

    private void stop() {
        if (animator != null) animator.cancel();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        start();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        canvas.drawRect(0, 0, w, h, basePaint);
        double tau = Math.PI * 2.0;
        // manchas de luz que respiran
        for (int i = 0; i < blobs.length; i++) {
            float cx = blobs[i][0] * w + (float) Math.sin(tau * (phase * blobs[i][5] + blobs[i][6])) * blobs[i][3] * w;
            float cy = blobs[i][1] * h + (float) Math.cos(tau * (phase * blobs[i][5] + blobs[i][6])) * blobs[i][4] * h;
            canvas.save();
            canvas.translate(cx, cy);
            canvas.drawCircle(0, 0, blobRadii[i], blobPaints[i]);
            canvas.restore();
        }
        // ondas caústicas
        int waveCount = 4;
        for (int k = 0; k < waveCount; k++) {
            Path path = new Path();
            float baseY = h * (0.22f + 0.19f * k);
            float amp = h * (0.028f + 0.006f * k);
            float freq = (float) (tau * (1.1 + 0.25 * k) / w);
            path.moveTo(0, baseY);
            for (int x = 0; x <= w; x += Math.max(8, w / 46)) {
                float y = baseY + (float) Math.sin(x * freq + tau * (phase * (1.0 + k * 0.25) + k * 0.31)) * amp
                        + (float) Math.sin(x * freq * 0.5f - tau * (phase * 0.6 + k * 0.17)) * amp * 0.55f;
                path.lineTo(x, y);
            }
            wavePaint.setAlpha(14 + k * 5);
            canvas.drawPath(path, wavePaint);
        }
        // partículas suspendidas
        for (int i = 0; i < 16; i++) {
            double seed = i * 1.6180339;
            float px = (float) ((0.08 + 0.84 * frac(seed * 3.7 + 0.11)) * w
                    + Math.sin(tau * (phase * (0.6 + (i % 3) * 0.2) + seed)) * Ui.dp(getContext(), 12));
            float py = (float) ((0.05 + 0.90 * frac(seed * 7.3 + 0.37 - phase * (0.12 + (i % 4) * 0.05))) * h);
            float size = Ui.dp(getContext(), 1.3f + (i % 4) * 0.6f);
            int alpha = (int) (22 + 26 * (0.5 + 0.5 * Math.sin(tau * (phase * 2.0 + seed))));
            speckPaint.setAlpha(alpha);
            canvas.drawCircle(px, py, size, speckPaint);
        }
    }

    private static double frac(double v) { return v - Math.floor(v); }
}
