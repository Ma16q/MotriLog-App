package com.motrilog.app.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.motrilog.app.R;

/**
 * The MotriLog gauge, animated like a car's dashboard at ignition: the needle sweeps to
 * the end lighting the five service segments, falls back to its resting point (the last two
 * segments dim), then turns into the logo's check mark. Same geometry as the logo
 * (a 108 x 108 box), scaled to the view.
 */
public class GaugeView extends View {

    private static final float CX = 54f, CY = 57f, RADIUS = 24f, STROKE = 6f;
    private static final float START = 135f, SPAN = 54f, GAP = 21f;
    private static final int SEGMENTS = 5, FILLED = 3;
    private static final float END = START + 270f;              // 405: end of the dial
    private static final float REST = START + FILLED * SPAN;    // 297: where the needle stops
    // Check mark: vertex V, short arm to S, long arm along the resting angle.
    private static final float VX = CX - 3.5f, VY = CY + 6.5f, SX = VX - 7.5f, SY = VY - 7.5f;

    private final RectF dial = new RectF(CX - RADIUS, CY - RADIUS, CX + RADIUS, CY + RADIUS);
    private final Paint track = stroke(STROKE);
    private final Paint lit = stroke(STROKE);
    private final Paint needle = stroke(3.5f);
    private final Paint pivot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int amber;
    private float progress; // 0..1, driven by SplashActivity

    public GaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        amber = ContextCompat.getColor(context, R.color.amber_500);
        track.setColor(Color.argb(72, 255, 255, 255));
        lit.setColor(amber);
        needle.setColor(Color.WHITE);
        pivot.setColor(Color.WHITE);
    }

    private static Paint stroke(float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    public void setProgress(float progress) {
        this.progress = progress;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = Math.min(getWidth(), getHeight()) / 108f;
        canvas.save();
        canvas.translate((getWidth() - 108f * scale) / 2f, (getHeight() - 108f * scale) / 2f);
        canvas.scale(scale, scale);

        // Phases: 0-0.45 sweep up, 0.45-0.75 fall back with a small bounce, 0.75-1 morph into ✓.
        float p = progress;
        float angle;
        float maxAngle;
        if (p < 0.45f) {
            angle = START + 270f * easeInOut(p / 0.45f);
            maxAngle = angle;
        } else if (p < 0.75f) {
            angle = END + (REST - END) * easeOutBack((p - 0.45f) / 0.30f);
            maxAngle = END;
        } else {
            angle = REST;
            maxAngle = END;
        }
        float settle = clamp((p - 0.45f) / 0.30f);
        float morph = easeInOut(clamp((p - 0.75f) / 0.25f));

        // Segments: track, then the lit part growing along the arc as the needle passes.
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = START + i * SPAN + GAP / 2f;
            float sweep = SPAN - GAP;
            canvas.drawArc(dial, a0, sweep, false, track);
            float on = clamp((maxAngle - a0) / sweep);
            if (on <= 0f) continue;
            float alpha = i < FILLED ? 1f : 1f - settle; // the last two dim after the self-test
            if (alpha <= 0f) continue;
            lit.setAlpha((int) (255 * alpha));
            canvas.drawArc(dial, a0, sweep * on, false, lit);
        }

        // Needle: from the centre; while morphing its base slides to the check-mark vertex.
        double rad = Math.toRadians(angle);
        float baseX = lerp(CX, VX, morph);
        float baseY = lerp(CY, VY, morph);
        float length = lerp(18f, 22f, morph);
        needle.setStrokeWidth(lerp(3.5f, 6f, morph));
        canvas.drawLine(baseX, baseY, baseX + (float) Math.cos(rad) * length,
                baseY + (float) Math.sin(rad) * length, needle);
        if (morph > 0f) {
            canvas.drawLine(VX, VY, lerp(VX, SX, morph), lerp(VY, SY, morph), needle);
        }
        if (morph < 1f) {
            pivot.setAlpha((int) (255 * (1f - morph)));
            canvas.drawCircle(CX, CY, 4f * (1f - morph), pivot);
        }
        canvas.restore();
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float easeInOut(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }
}
