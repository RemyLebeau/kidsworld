package io.github.dariusquack.kidsworld;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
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
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.dariusquack.kidsworld.addon.kidsmode.KidsLanguage;
import io.github.dariusquack.kidsworld.addon.kidsmode.KidsLock;

/** Unrestricted home, reachable only after unlocking through the parent menu. */
public final class AdultActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<AppEntry> apps = new ArrayList<>();
    private final List<AppEntry> allApps = new ArrayList<>();
    private KidsLock lock;
    private SharedPreferences homePreferences;
    private TextView empty;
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
        homePreferences = getSharedPreferences("adult_home", MODE_PRIVATE);
        if (!lock.adultMode()) {
            returnToHome();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(40), dp(28), dp(40), dp(20));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF131720, 0xFF07090D}));

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(getString(R.string.sc_adult_mode), 24);
        actions.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        actions.addView(button(R.string.sc_adult_children, () -> {
            if (lock.endAdultMode()) returnToHome();
            else Toast.makeText(this, R.string.sc_adult_lock_failed, Toast.LENGTH_LONG).show();
        }));
        actions.addView(button(R.string.sc_adult_inputs, this::openInputs));
        actions.addView(button(R.string.sc_adult_settings, () -> HomeApps.openSettings(this)));
        actions.addView(button(R.string.sc_adult_configure, this::chooseApps));
        root.addView(actions);

        empty = label(getString(R.string.sc_adult_empty), 18);
        empty.setPadding(0, dp(40), 0, 0);
        empty.setTextColor(0xFFADB3C0);
        empty.setVisibility(View.GONE);
        root.addView(empty);

        grid = new RecyclerView(this);
        grid.setLayoutManager(new GridLayoutManager(this, 5));
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        grid.setPadding(0, dp(24), 0, dp(8));
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        actions.getChildAt(1).requestFocus();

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
        if (!lock.adultMode()) {
            returnToHome();
            return;
        }
        if (adapter != null) applyVisibility();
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
                    boolean firstLoad = allApps.isEmpty();
                    allApps.clear();
                    allApps.addAll(loaded);
                    applyVisibility();
                    if (firstLoad && !apps.isEmpty()) grid.post(() -> grid.requestFocus());
                });
            } catch (RuntimeException failure) {
                main.post(() -> {
                    if (!isDestroyed()) Toast.makeText(this, R.string.sc_adult_load_failed,
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void applyVisibility() {
        Set<String> hidden = homePreferences.getStringSet("hidden_apps", java.util.Collections.emptySet());
        apps.clear();
        for (AppEntry app : HomeApps.recentFirst(this, allApps)) {
            if (!hidden.contains(app.pkg)) apps.add(app);
        }
        adapter.notifyDataSetChanged();
        empty.setVisibility(apps.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void chooseApps() {
        List<AppEntry> choices = new ArrayList<>(allApps);
        Set<String> hidden = new HashSet<>(homePreferences.getStringSet("hidden_apps",
                java.util.Collections.emptySet()));
        CharSequence[] labels = new CharSequence[choices.size()];
        boolean[] selected = new boolean[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            labels[i] = choices.get(i).label;
            selected[i] = !hidden.contains(choices.get(i).pkg);
        }
        new AlertDialog.Builder(this).setTitle(R.string.sc_adult_configure)
                .setMultiChoiceItems(labels, selected, (dialog, position, checked) -> {
                    String pkg = choices.get(position).pkg;
                    if (checked) hidden.remove(pkg);
                    else hidden.add(pkg);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    homePreferences.edit().putStringSet("hidden_apps", new HashSet<>(hidden)).apply();
                    applyVisibility();
                }).show();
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
        TextView button = label(getString(title), 14);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setFocusable(true);
        button.setBackground(focusBackground());
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        layout.setMarginStart(dp(8));
        button.setLayoutParams(layout);
        return button;
    }

    private StateListDrawable focusBackground() {
        StateListDrawable background = new StateListDrawable();
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0xFF303744);
        focused.setCornerRadius(dp(10));
        focused.setStroke(dp(1), 0xFFE5EAF2);
        background.addState(new int[]{android.R.attr.state_focused}, focused);
        GradientDrawable normal = new GradientDrawable();
        normal.setColor(0xFF181D26);
        normal.setCornerRadius(dp(10));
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
            tile.setPadding(dp(5), dp(5), dp(5), dp(8));
            tile.setFocusable(true);
            tile.setBackground(focusBackground());
            RecyclerView.LayoutParams layout = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(128));
            layout.setMargins(dp(5), dp(6), dp(5), dp(6));
            tile.setLayoutParams(layout);
            ImageView image = new ImageView(AdultActivity.this);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            GradientDrawable imageBackground = new GradientDrawable();
            imageBackground.setColor(0xFF10131A);
            imageBackground.setCornerRadius(dp(7));
            image.setBackground(imageBackground);
            image.setClipToOutline(true);
            tile.addView(image, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
            TextView title = label("", 14);
            title.setGravity(Gravity.CENTER);
            title.setPadding(dp(2), dp(6), dp(2), 0);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setTextColor(0xFFB4BDCD);
            tile.addView(title);
            tile.setOnFocusChangeListener((view, focused) -> {
                float scale = focused ? 1.035f : 1f;
                view.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
                view.setElevation(focused ? dp(8) : 0);
                title.setTextColor(focused ? Color.WHITE : 0xFFB4BDCD);
            });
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
