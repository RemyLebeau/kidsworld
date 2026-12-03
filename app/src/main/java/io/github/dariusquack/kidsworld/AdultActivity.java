package io.github.dariusquack.kidsworld;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.gathin.tvhome.R;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.dariusquack.kidsworld.addon.kidsmode.KidsLanguage;
import io.github.dariusquack.kidsworld.addon.kidsmode.KidsLock;

/** Unrestricted home, reachable only after unlocking through the parent menu. */
public final class AdultActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<AppEntry> apps = new ArrayList<>();
    private KidsLock lock;
    private RecyclerView grid;
    private AppAdapter adapter;
    private boolean packagesRegistered;
    private int loadGeneration;

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            loadApps();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        KidsLanguage.apply(this);
        lock = new KidsLock(this);
        if (!lock.adultMode()) {
            returnToHome();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(32), dp(24), dp(32), dp(16));
        root.setBackgroundColor(0xFF14122B);
        root.addView(label(getString(R.string.sc_adult_mode), 30));
        TextView status = label(getString(R.string.sc_adult_status), 16);
        status.setTextColor(0xFFBEBBD2);
        status.setPadding(0, dp(4), 0, dp(16));
        root.addView(status);

        LinearLayout actions = new LinearLayout(this);
        actions.addView(button(R.string.sc_adult_children, () -> {
            if (lock.endAdultMode()) returnToHome();
            else Toast.makeText(this, R.string.sc_adult_lock_failed, Toast.LENGTH_LONG).show();
        }));
        actions.addView(button(R.string.sc_adult_inputs, this::openInputs));
        actions.addView(button(R.string.sc_adult_settings, () -> HomeApps.openSettings(this)));
        root.addView(actions);

        grid = new RecyclerView(this);
        grid.setLayoutManager(new GridLayoutManager(this, 4));
        grid.setClipToPadding(false);
        grid.setPadding(0, dp(16), 0, 0);
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        actions.getChildAt(0).requestFocus();

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        registerReceiver(packages, filter);
        packagesRegistered = true;
        loadApps();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!lock.adultMode()) returnToHome();
    }

    private void returnToHome() {
        startActivity(new Intent(this, HomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    private void openInputs() {
        try {
            startActivity(new Intent("com.android.tv.action.VIEW_INPUTS"));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this, R.string.sc_adult_input_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void loadApps() {
        int generation = ++loadGeneration;
        worker.execute(() -> {
            try {
                List<AppEntry> loaded = AppRepository.load(getApplicationContext(), true);
                main.post(() -> {
                    if (isDestroyed() || generation != loadGeneration) return;
                    apps.clear();
                    apps.addAll(loaded);
                    adapter.notifyDataSetChanged();
                });
            } catch (RuntimeException failure) {
                main.post(() -> {
                    if (!isDestroyed()) Toast.makeText(this, R.string.sc_adult_load_failed,
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(Color.WHITE);
        view.setTypeface(getResources().getFont(R.font.outfit_medium));
        return view;
    }

    private TextView button(int title, Runnable action) {
        TextView button = label(getString(title), 18);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(18), 0, dp(18), 0);
        button.setFocusable(true);
        button.setBackground(focusBackground());
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        layout.setMarginEnd(dp(12));
        button.setLayoutParams(layout);
        return button;
    }

    private StateListDrawable focusBackground() {
        StateListDrawable background = new StateListDrawable();
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0xFF6C4FC4);
        focused.setCornerRadius(dp(12));
        focused.setStroke(dp(2), Color.WHITE);
        background.addState(new int[]{android.R.attr.state_focused}, focused);
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(0xFF28253F);
        normal.setCornerRadius(dp(12));
        background.addState(new int[]{}, normal);
        return background;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onBackPressed() {
        // Home remains available until the explicit Return to children action.
        grid.scrollToPosition(0);
    }

    @Override
    protected void onDestroy() {
        if (packagesRegistered) unregisterReceiver(packages);
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }

    private final class AppAdapter extends RecyclerView.Adapter<AppHolder> {
        @Override
        public AppHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout tile = new LinearLayout(AdultActivity.this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(10), dp(10), dp(10), dp(8));
            tile.setFocusable(true);
            tile.setBackground(focusBackground());
            RecyclerView.LayoutParams layout = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(150));
            layout.setMargins(dp(4), dp(4), dp(4), dp(4));
            tile.setLayoutParams(layout);
            ImageView image = new ImageView(AdultActivity.this);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            tile.addView(image, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            TextView title = label("", 17);
            title.setGravity(Gravity.CENTER);
            title.setMaxLines(2);
            tile.addView(title);
            return new AppHolder(tile, image, title);
        }

        @Override
        public void onBindViewHolder(AppHolder holder, int position) {
            AppEntry app = apps.get(position);
            holder.title.setText(app.label);
            holder.image.setImageDrawable(app.banner != null ? app.banner : app.icon);
            holder.itemView.setContentDescription(app.label);
            holder.itemView.setOnClickListener(view -> {
                if (!AppRepository.launch(AdultActivity.this, app, true)) {
                    Toast.makeText(AdultActivity.this, getString(R.string.sc_launch_failed, app.label),
                            Toast.LENGTH_SHORT).show();
                }
            });
        }

        @Override
        public int getItemCount() {
            return apps.size();
        }
    }

    private static final class AppHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView title;

        AppHolder(View view, ImageView image, TextView title) {
            super(view);
            this.image = image;
            this.title = title;
        }
    }
}
