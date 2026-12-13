package com.kadaimind.next;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

final class VoiceOrb extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RadialGradient[] rings = new RadialGradient[3];
    private final float[] radii = new float[3];
    private float strength;
    private boolean listening;
    private final boolean animate = ValueAnimator.areAnimatorsEnabled();

    VoiceOrb(Context context) { super(context); }

    void listening(boolean active) {
        listening = active;
        if (!active) strength = 0;
        invalidate();
    }

    void level(float rms) {
        float signal = Math.min(1f, Math.max(0, (rms + 2) / 12));
        strength += (signal - strength) * .35f;
        if (listening) invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        float size = Math.min(width, height);
        if (size <= 0) return;
        for (int i = 0; i < rings.length; i++) {
            radii[i] = size * (0.43f - 0.091f * i);
            rings[i] = new RadialGradient(width / 2f, height * .46f, radii[i],
                    new int[]{0xff619e75, 0xff2b6950, 0xff184f3c},
                    new float[]{0f, .72f, 1f}, Shader.TileMode.CLAMP);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight());
        if (size <= 0 || rings[0] == null) return;
        float centerX = getWidth() / 2f;
        float centerY = getHeight() * 0.46f;
        float pulse = listening && animate ? (float) Math.sin(SystemClock.uptimeMillis() / 370.0) * 0.022f : 0;
        float unit = size / 220f;
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < rings.length; i++) {
            float scale = 1f + size * pulse * (rings.length - i) / (2f * radii[i]);
            canvas.save();
            canvas.scale(scale, scale, centerX, centerY);
            paint.setShader(rings[i]);
            canvas.drawCircle(centerX, centerY, radii[i], paint);
            canvas.restore();
        }
        paint.setShader(null);
        paint.setColor(Design.IVORY);
        canvas.drawCircle(centerX, centerY, size * 0.192f, paint);
        paint.setColor(Design.FOREST);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2.4f * unit);
        paint.setStyle(Paint.Style.STROKE);
        if (listening) {
            canvas.drawRoundRect(centerX - 9 * unit, centerY - 9 * unit, centerX + 9 * unit,
                    centerY + 9 * unit, 3 * unit, 3 * unit, paint);
        } else {
            canvas.drawRoundRect(centerX - 5 * unit, centerY - 12 * unit, centerX + 5 * unit,
                    centerY + 3 * unit, 5 * unit, 5 * unit, paint);
            canvas.drawArc(centerX - 10 * unit, centerY - 7 * unit, centerX + 10 * unit,
                    centerY + 9 * unit, 0, 180, false, paint);
            canvas.drawLine(centerX, centerY + 9 * unit, centerX, centerY + 15 * unit, paint);
        }
        paint.setColor(0xffd6eade);
        for (int i = -5; i <= 5; i++) {
            float half = unit * (1.5f + (5 - Math.abs(i)) * (1.4f + strength));
            if (listening && animate) half += unit * Math.abs(Math.sin(SystemClock.uptimeMillis() / 120.0 + i)) * 3;
            float offset = centerX + i * unit * 6;
            float waveY = getHeight() * 0.94f;
            canvas.drawLine(offset, waveY - half, offset, waveY + half, paint);
        }
        if (listening && animate && isShown()) postInvalidateOnAnimation();
    }
}
