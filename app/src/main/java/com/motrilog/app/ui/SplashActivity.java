package com.motrilog.app.ui;

import android.animation.ValueAnimator;
import android.app.ActivityOptions;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.OneShotPreDrawListener;

import com.motrilog.app.R;
import com.motrilog.app.data.DatabaseHelper;
import com.motrilog.app.databinding.ActivitySplashBinding;
import com.motrilog.app.model.Vehicle;
import com.motrilog.app.util.AppExecutors;

/**
 * Animated launch screen, like a car dashboard at ignition: the gauge does its self-test
 * sweep and becomes the logo, while the odometer rolls up to the user's real odometer
 * (read from SQLite on the background thread). Tap anywhere to skip.
 */
public class SplashActivity extends AppCompatActivity {

    private static final long GAUGE_MS = 1700;
    private static final long ODOMETER_START_MS = 250;
    private static final long ODOMETER_MS = 1900;
    private static final long TOTAL_MS = 3000;
    /** With no vehicles every drum makes a full turn and lands on 000000. */
    private static final double FULL_TURN = 1_000_000;

    private ActivitySplashBinding b;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ValueAnimator gaugeAnim;
    private ValueAnimator odometerAnim;
    private boolean leaving;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this); // the system splash (plain navy) hands over to this screen
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT));
        super.onCreate(savedInstanceState);
        b = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());

        SpannableString word = new SpannableString(getString(R.string.app_wordmark));
        int split = getResources().getInteger(R.integer.wordmark_split);
        word.setSpan(new ForegroundColorSpan(ContextCompat.getColor(this, R.color.amber_500)),
                split, word.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        b.tvWordmark.setText(word);

        // Phone set to "remove animations": go straight in.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            goNext();
            return;
        }
        b.root.setOnClickListener(v -> goNext());
        // Start after the first frame is on screen, so no part of the sweep is lost to start-up.
        OneShotPreDrawListener.add(b.root, () -> handler.postDelayed(this::startAnimations, 120));
    }

    private void startAnimations() {
        if (leaving) return;
        gaugeAnim = ValueAnimator.ofFloat(0f, 1f);
        gaugeAnim.setDuration(GAUGE_MS);
        gaugeAnim.setInterpolator(new LinearInterpolator()); // GaugeView applies its own easing per phase
        gaugeAnim.addUpdateListener(a -> b.gauge.setProgress((float) a.getAnimatedValue()));
        gaugeAnim.start();

        b.odometerRow.animate().alpha(1f).setStartDelay(150).setDuration(350).start();
        b.tvWordmark.animate().alpha(1f).setStartDelay(1300).setDuration(450).start();
        b.tvTagline.animate().alpha(1f).setStartDelay(1500).setDuration(450).start();

        // The odometer target comes from the database, read on the background thread.
        DatabaseHelper db = DatabaseHelper.getInstance(this);
        AppExecutors.load(() -> {
            long max = 0;
            for (Vehicle v : db.getAllVehicles()) {
                max = Math.max(max, db.getDrivingStats(v.id).estimatedOdometer());
            }
            return max;
        }, km -> handler.postDelayed(() -> startOdometer(km), ODOMETER_START_MS));

        handler.postDelayed(this::goNext, TOTAL_MS);
    }

    private void startOdometer(long km) {
        if (leaving) return;
        double target = km > 0 ? Math.min(km, 999_999) : FULL_TURN;
        odometerAnim = ValueAnimator.ofFloat(0f, 1f);
        odometerAnim.setDuration(ODOMETER_MS);
        odometerAnim.setInterpolator(new DecelerateInterpolator(1.8f)); // fast spin, slow settle
        odometerAnim.addUpdateListener(a -> b.odometer.setValue(target * (float) a.getAnimatedValue()));
        odometerAnim.start();
    }

    private void goNext() {
        if (leaving) return;
        leaving = true;
        handler.removeCallbacksAndMessages(null);
        if (gaugeAnim != null) gaugeAnim.cancel();
        if (odometerAnim != null) odometerAnim.cancel();
        startActivity(new Intent(this, MainActivity.class), ActivityOptions.makeCustomAnimation(
                this, android.R.anim.fade_in, android.R.anim.fade_out).toBundle());
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
