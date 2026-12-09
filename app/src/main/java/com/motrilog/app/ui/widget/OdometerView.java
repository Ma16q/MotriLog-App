package com.motrilog.app.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.motrilog.app.R;

/**
 * A mechanical odometer: six number drums that roll smoothly. Like a real odometer, a drum
 * only turns while every drum to its right is passing from 9 to 0 (the carry), so the
 * numbers roll over the way they do in a car. The last drum is amber.
 */
public class OdometerView extends View {

    private static final int DIGITS = 6;

    private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frameLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cell = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint digit = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int white;
    private final int amber;
    private double value;

    public OdometerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        white = Color.WHITE;
        amber = ContextCompat.getColor(context, R.color.amber_500);
        frame.setColor(Color.argb(40, 0, 0, 0));
        frameLine.setStyle(Paint.Style.STROKE);
        frameLine.setColor(ContextCompat.getColor(context, R.color.on_dark_line));
        frameLine.setStrokeWidth(dp(1));
        cell.setColor(ContextCompat.getColor(context, R.color.navy_900));
        digit.setTextAlign(Paint.Align.CENTER);
        digit.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    }

    /** Value in km; may be fractional while animating. */
    public void setValue(double km) {
        value = km;
        invalidate();
    }

    /**
     * Position of one drum, e.g. 4.3 = showing 4 and 30% of the way to 5.
     * place 0 = units. A drum turns only during the last unit before its carry.
     */
    static double drumPosition(double v, int place) {
        double unit = Math.pow(10, place);
        double whole = Math.floor(v / unit);
        double lower = v - whole * unit;            // what the drums to the right show
        double carry = Math.max(0, lower - (unit - 1)); // 0..1 while they roll 9 -> 0
        return whole + carry;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float pad = dp(6);
        float gap = dp(4);
        float h = getHeight() - 2 * pad;
        float cellW = Math.min(h * 0.68f, (getWidth() - 2 * pad - (DIGITS - 1) * gap) / DIGITS);
        float totalW = DIGITS * cellW + (DIGITS - 1) * gap + 2 * pad;
        float left = (getWidth() - totalW) / 2f;

        // The window around the drums.
        rect.set(left, 0, left + totalW, getHeight());
        canvas.drawRoundRect(rect, dp(10), dp(10), frame);
        canvas.drawRoundRect(rect, dp(10), dp(10), frameLine);

        digit.setTextSize(h * 0.66f);
        float textOffset = -(digit.descent() + digit.ascent()) / 2f;

        for (int i = 0; i < DIGITS; i++) {
            int place = DIGITS - 1 - i;
            float x0 = left + pad + i * (cellW + gap);
            rect.set(x0, pad, x0 + cellW, pad + h);
            canvas.drawRoundRect(rect, dp(5), dp(5), cell);

            double pos = drumPosition(value, place);
            int d = (int) (Math.floor(pos) % 10);
            float frac = (float) (pos - Math.floor(pos));
            float centerY = pad + h / 2f;

            canvas.save();
            canvas.clipRect(rect);
            digit.setColor(place == 0 ? amber : white);
            float cx = x0 + cellW / 2f;
            // The drum moves up: current digit leaves at the top, the next comes from below.
            canvas.drawText(String.valueOf(d), cx, centerY - frac * h + textOffset, digit);
            canvas.drawText(String.valueOf((d + 1) % 10), cx, centerY + (1 - frac) * h + textOffset, digit);
            // Curved-drum shading: darker at the top and bottom.
            shade.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    new int[]{Color.argb(170, 0, 0, 0), Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(170, 0, 0, 0)},
                    new float[]{0f, 0.28f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(rect, shade);
            canvas.restore();
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
