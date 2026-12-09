package com.motrilog.app.ui;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.motrilog.app.R;
import com.motrilog.app.databinding.ActivityOnboardingBinding;
import com.motrilog.app.databinding.ItemOnboardingPageBinding;

/**
 * First-launch tutorial: four pages that explain the app, ending with the reminders.
 * The notification permission is asked on the last page, when the user knows why.
 */
public class OnboardingActivity extends AppCompatActivity {

    public static final String KEY_DONE = "onboarding_done";

    /** One page: picture, title, text; tinted = draw the picture in amber. */
    private static final int[][] PAGES = {
            {R.drawable.ic_launcher_foreground, R.string.onboarding_1_title, R.string.onboarding_1_body, 0},
            {R.drawable.ic_wrench, R.string.onboarding_2_title, R.string.onboarding_2_body, 1},
            {R.drawable.ic_speed, R.string.onboarding_3_title, R.string.onboarding_3_body, 1},
            {R.drawable.ic_bell, R.string.onboarding_4_title, R.string.onboarding_4_body, 1},
    };

    private ActivityOnboardingBinding b;

    private final ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> finishOnboarding());

    /** True once the user has seen (or skipped) the tutorial. */
    public static boolean isDone(Context c) {
        return c.getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE).getBoolean(KEY_DONE, false);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT));
        super.onCreate(savedInstanceState);
        b = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(b.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(b.root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        b.pager.setAdapter(new PagesAdapter());
        buildDots();
        b.pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateControls(position);
            }
        });
        b.btnSkip.setOnClickListener(v -> askPermissionThenFinish());
        b.btnNext.setOnClickListener(v -> {
            int next = b.pager.getCurrentItem() + 1;
            if (next < PAGES.length) b.pager.setCurrentItem(next);
            else askPermissionThenFinish();
        });
        updateControls(0);
    }

    private void buildDots() {
        int size = (int) (8 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < PAGES.length; i++) {
            View dot = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(size / 2, 0, size / 2, 0);
            dot.setLayoutParams(lp);
            dot.setBackgroundResource(R.drawable.bg_circle);
            b.dots.addView(dot);
        }
    }

    private void updateControls(int position) {
        for (int i = 0; i < b.dots.getChildCount(); i++) {
            int color = i == position ? ContextCompat.getColor(this, R.color.amber_500)
                    : ContextCompat.getColor(this, R.color.on_dark_line);
            b.dots.getChildAt(i).setBackgroundTintList(ColorStateList.valueOf(color));
        }
        boolean last = position == PAGES.length - 1;
        b.btnNext.setText(last ? R.string.onboarding_start : R.string.onboarding_next);
        b.btnSkip.setVisibility(last ? View.INVISIBLE : View.VISIBLE);
    }

    /** The notification permission is needed for reminders (Android 13+). */
    private void askPermissionThenFinish() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            finishOnboarding();
        }
    }

    private void finishOnboarding() {
        SharedPreferences prefs = getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_DONE, true).apply();
        if (isTaskRoot()) startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private static class PagesAdapter extends RecyclerView.Adapter<PagesAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(ItemOnboardingPageBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            int[] page = PAGES[position];
            h.b.imgPage.setImageResource(page[0]);
            // The logo drawable has the launcher's safe-zone margin, so it is drawn larger.
            float scale = page[0] == R.drawable.ic_launcher_foreground ? 1.6f : 1f;
            h.b.imgPage.setScaleX(scale);
            h.b.imgPage.setScaleY(scale);
            h.b.imgPage.setImageTintList(page[3] == 1 ? ColorStateList.valueOf(
                    ContextCompat.getColor(h.itemView.getContext(), R.color.amber_500)) : null);
            h.b.tvPageTitle.setText(page[1]);
            h.b.tvPageBody.setText(page[2]);
        }

        @Override
        public int getItemCount() {
            return PAGES.length;
        }

        static class Holder extends RecyclerView.ViewHolder {
            final ItemOnboardingPageBinding b;

            Holder(ItemOnboardingPageBinding b) {
                super(b.getRoot());
                this.b = b;
            }
        }
    }
}
