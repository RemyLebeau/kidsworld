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
import android.widget.ScrollView;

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
    private FavouritesBanner favourites;
    private ScrollView contentScroll;
    private String focusedPackage;
    private boolean loading = true;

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
        root.setPadding(dp(48), dp(27), dp(48), dp(27));
        root.setBackgroundColor(AdultUi.CANVAS);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("Home", 24);
        actions.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        actions.addView(button(R.string.sc_adult_inputs, this::openInputs));
        actions.addView(actionButton("Customise", this::customise));
        actions.addView(button(R.string.sc_adult_children, () -> {
            if (lock.endAdultMode()) returnToHome();
            else Toast.makeText(this, R.string.sc_adult_lock_failed, Toast.LENGTH_LONG).show();
        }));
        root.addView(actions);

        contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        contentScroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(4), dp(18), dp(4), dp(8));
        contentScroll.addView(content);
        root.addView(contentScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        favourites = new FavouritesBanner(this);
        content.addView(favourites, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView appsHeading = label("Apps", 20);
        appsHeading.setPadding(0, dp(22), 0, dp(10));
        content.addView(appsHeading);
        empty = label("Loading apps…", 18);
        empty.setPadding(0, dp(8), 0, dp(16));
        empty.setTextColor(0xFFADB3C0);
        empty.setVisibility(View.VISIBLE);
        content.addView(empty);

        grid = new RecyclerView(this);
        grid.setLayoutManager(new GridLayoutManager(this, 5));
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        grid.setPadding(0, dp(4), 0, dp(8));
        grid.setNestedScrollingEnabled(false);
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        content.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(148)));
        setContentView(root);
        favourites.focusContent();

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
                    loading = false;
                    allApps.clear();
                    allApps.addAll(loaded);
                    applyVisibility();

                });
            } catch (RuntimeException failure) {
                main.post(() -> {
                    if (!isDestroyed()) {
                        loading = false;
                        empty.setText(R.string.sc_adult_load_failed);
                        empty.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private void applyVisibility() {
        Set<String> hidden = homePreferences.getStringSet("hidden_apps", java.util.Collections.emptySet());
        String restore = grid.hasFocus() ? focusedPackage : null;
        apps.clear();
        for (AppEntry app : HomeApps.recentFirst(this, allApps)) {
            if (!hidden.contains(app.pkg)) apps.add(app);
        }
        adapter.notifyDataSetChanged();
        empty.setText(loading ? "Loading apps…" : getString(R.string.sc_adult_empty));
        empty.setVisibility(loading || apps.isEmpty() ? View.VISIBLE : View.GONE);
        grid.getLayoutParams().height = dp(((apps.size() + 4) / 5) * 140 + 12);
        grid.requestLayout();
        if (restore != null) {
            int position = 0;
            for (int i = 0; i < apps.size(); i++) if (restore.equals(apps.get(i).pkg)) { position = i; break; }
            final int target = position;
            grid.post(() -> {
                if (isDestroyed()) return;
                RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(target);
                if (holder != null) holder.itemView.requestFocus();
                else if (apps.isEmpty()) favourites.focusContent();
            });
        }
    }

    private void customise() {
        new AlertDialog.Builder(this).setTitle("Customise home")
                .setItems(new String[]{"Choose apps", "Edit favourite shows", "TV settings"}, (dialog, position) -> {
                    if (position == 0) chooseApps();
                    else if (position == 1) favourites.configure();
                    else HomeApps.openSettings(this);
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    @Override protected void onPause() {
        View focus = getCurrentFocus();
        focusedPackage = null;
        while (focus != null && focus != grid) {
            if (focus.getTag() instanceof String) { focusedPackage = (String) focus.getTag(); break; }
            focus = focus.getParent() instanceof View ? (View) focus.getParent() : null;
        }
        super.onPause();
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
        return actionButton(getString(title), action);
    }

    private TextView actionButton(String title, Runnable action) {
        TextView button = label(title, 18);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setFocusable(true);
        button.setBackground(AdultUi.surface(this, 8));
        AdultUi.buttonSemantics(button);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        layout.setMarginStart(dp(8));
        button.setLayoutParams(layout);
        return button;
    }

    private StateListDrawable focusBackground() { return AdultUi.surface(this, 12); }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onBackPressed() {
        // Home remains available until the explicit Return to children action.
        focusedPackage = null;
        favourites.focusContent();
        if (lock.calmMotion()) contentScroll.scrollTo(0, 0); else contentScroll.smoothScrollTo(0, 0);
    }

    @Override
    protected void onDestroy() {
        if (favourites != null) favourites.close();
        if (packagesRegistered) unregisterReceiver(packages);
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }

    private final class AppAdapter extends RecyclerView.Adapter<AppHolder> {
        AppAdapter() { setHasStableIds(true); }
        @Override public long getItemId(int position) {
            long id = 0xcbf29ce484222325L;
            for (char value : apps.get(position).pkg.toCharArray()) { id ^= value; id *= 0x100000001b3L; }
            return id;
        }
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
            TextView title = label("", 18);
            title.setTypeface(getResources().getFont(R.font.outfit_regular));
            title.setGravity(Gravity.CENTER);
            title.setPadding(dp(2), dp(6), dp(2), 0);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setTextColor(0xFFB4BDCD);
            tile.addView(title);
            tile.setOnFocusChangeListener((view, focused) -> {
                float scale = focused && !lock.calmMotion() ? 1.025f : 1f;
                view.animate().scaleX(scale).scaleY(scale).setDuration(lock.calmMotion() ? 0 : 120).start();
                view.setElevation(focused ? dp(4) : 0);
                title.setTextColor(focused ? Color.WHITE : 0xFFB4BDCD);
            });
            return new AppHolder(tile, image, title);
        }

        @Override
        public void onBindViewHolder(AppHolder holder, int position) {
            AppEntry app = apps.get(position);
            holder.itemView.setTag(app.pkg);
            AdultUi.buttonSemantics(holder.itemView);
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
