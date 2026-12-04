package io.github.dariusquack.kidsworld;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One focus stop for the carousel: left/right browse, OK opens, down continues to apps. */
final class FavouritesBanner extends LinearLayout {
    private final AdultActivity activity;
    private final ExecutorService images = Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String, Bitmap> cache = new android.util.LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    private final ImageView artwork;
    private final TextView title, detail;
    private final FrameLayout hero;
    private List<FavouriteShows.Show> shows;
    private int selected;
    private volatile int generation;
    private java.util.concurrent.Future<?> pendingImage;
    private String displayedArt = "";
    private boolean closed;
    private float touchX;
    private final android.content.SharedPreferences preferences;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener changes;

    FavouritesBanner(AdultActivity activity) {
        super(activity);
        this.activity = activity;
        changes = (prefs, key) -> {
            if ("favourite_shows".equals(key)) post(() -> {
                if (!activity.isDestroyed()) reload();
            });
        };
        preferences = activity.getSharedPreferences("adult_home", 0);
        preferences.registerOnSharedPreferenceChangeListener(changes);
        setOrientation(VERTICAL);
        TextView caption = text("Favourite shows", 20);
        caption.setPadding(0, 0, 0, dp(12));
        addView(caption);
        hero = new FrameLayout(activity);
        hero.setFocusable(true); hero.setClickable(true);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFF202A38); background.setCornerRadius(dp(14));
        hero.setBackground(background); hero.setClipToOutline(true);
        hero.setForeground(AdultUi.outline(activity, 12));
        AdultUi.buttonSemantics(hero);
        artwork = new ImageView(activity); artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout.LayoutParams artLayout = new FrameLayout.LayoutParams(dp(540), -1, Gravity.RIGHT);
        hero.addView(artwork, artLayout);
        View shade = new View(activity);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF101923, 0xF0101923, 0x00101923}));
        hero.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout copy = new LinearLayout(activity); copy.setOrientation(VERTICAL);
        copy.setGravity(Gravity.CENTER_VERTICAL); copy.setPadding(dp(24), dp(12), dp(24), dp(12));
        title = text("", 30); title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(title, new LinearLayout.LayoutParams(dp(390), -2));
        detail = text("", 16); detail.setTypeface(getResources().getFont(com.gathin.tvhome.R.font.outfit_regular)); detail.setTextColor(0xFFD0D8E5); detail.setPadding(0, dp(10), 0, 0);
        copy.addView(detail);
        hero.addView(copy, new FrameLayout.LayoutParams(-1, -1));
        hero.setOnKeyListener((v, key, event) -> {
            if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN && (event.getRepeatCount() == 0 || event.getRepeatCount() % 3 == 0)) move(key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            return true;
        });
        hero.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) { touchX = event.getX(); return true; }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                float distance = event.getX() - touchX;
                if (Math.abs(distance) > dp(40)) move(distance < 0 ? 1 : -1);
                else v.performClick();
                return true;
            }
            return true;
        });
        hero.setOnClickListener(v -> open());
        addView(hero, new LinearLayout.LayoutParams(-1, dp(180)));
        reload();
    }

    private void move(int delta) {
        if (shows.isEmpty()) return;
        selected = (selected + delta + shows.size()) % shows.size();
        preferences.edit().putString("selected_favourite", identity(shows.get(selected))).apply();
        render();
    }
    private void reload() {
        shows = FavouriteShows.load(activity);
        String identity = preferences.getString("selected_favourite", "");
        selected = Math.min(selected, Math.max(0, shows.size() - 1));
        for (int i = 0; i < shows.size(); i++) if (identity(shows.get(i)).equals(identity)) { selected = i; break; }
        render();
    }
    private void render() {
        int request = ++generation;
        artwork.animate().cancel();
        if (pendingImage != null) pendingImage.cancel(true);
        if (shows.isEmpty()) {
            artwork.setImageDrawable(null); displayedArt = "";
            title.setText("Make yourself at home"); detail.setText("Add a show in Customise or on your phone"); return;
        }
        FavouriteShows.Show show = shows.get(selected);
        String service = FavouriteShows.ABC.equals(show.pkg) ? "ABC iview" :
                FavouriteShows.NINE.equals(show.pkg) ? "9Now" : show.pkg;
        title.setText(show.title);
        detail.setText(service + "   •   " + (selected + 1) + " / " + shows.size() + "\n‹  Browse  ›    OK to open");
        hero.setContentDescription(show.title + ", " + service + ", " + (selected + 1) + " of " + shows.size());
        if (show.art.isEmpty()) { artwork.setImageDrawable(null); displayedArt = ""; return; }
        if (show.art.equals(displayedArt)) return;
        Bitmap hit = cache.get(show.art);
        if (hit != null) { showImage(hit, show.art); return; }
        pendingImage = images.submit(() -> {
            if (request != generation || Thread.currentThread().isInterrupted()) return;
            Bitmap bitmap = loadImage(show.art);
            if (bitmap != null) cache.put(show.art, bitmap);
            post(() -> {
                if (closed || request != generation || activity.isDestroyed()) return;
                if (bitmap == null) { artwork.setImageDrawable(null); displayedArt = ""; return; }
                showImage(bitmap, show.art);
            });
        });
    }
    private String identity(FavouriteShows.Show show) { return show.pkg + "|" + show.link; }
    void focusContent() { hero.requestFocus(); }
    private void showImage(Bitmap bitmap, String source) {
        displayedArt = source;
        artwork.setImageBitmap(bitmap);
        artwork.setAlpha(1f);
        if (!new io.github.dariusquack.kidsworld.addon.kidsmode.KidsLock(activity).calmMotion()) {
            artwork.setAlpha(.65f); artwork.animate().alpha(1f).setDuration(180).start();
        }
    }
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (artwork != null) {
            artwork.getLayoutParams().width = Math.round(w * .66f);
            artwork.requestLayout();
        }
    }
    private Bitmap loadImage(String source) {
        try {
            if (source.startsWith("asset:")) {
                String name = source.substring(6);
                if (!name.matches("[a-z]+\\.jpg")) return null;
                try (InputStream input = activity.getAssets().open("favourites/" + name)) { return decode(input); }
            }
            if (!"https".equals(Uri.parse(source).getScheme())) return null;
            File file = new File(activity.getCacheDir(), "show-" + digest(source));
            if (file.exists()) {
                try (InputStream input = new FileInputStream(file)) {
                    Bitmap hit = decode(input);
                    if (hit != null) { file.setLastModified(System.currentTimeMillis()); return hit; }
                }
                file.delete();
            }
            HttpURLConnection connection = (HttpURLConnection) new URL(source).openConnection();
            connection.setConnectTimeout(6000); connection.setReadTimeout(6000);
            // Do not follow redirects to an unexpected protocol.
            connection.setInstanceFollowRedirects(false);
            try {
                if (connection.getResponseCode() != 200) return null;
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (InputStream input = connection.getInputStream()) {
                    byte[] buffer = new byte[8192]; int count;
                    while ((count = input.read(buffer)) != -1) {
                        if (Thread.currentThread().isInterrupted() || bytes.size() + count > 6 * 1024 * 1024) return null;
                        bytes.write(buffer, 0, count);
                    }
                }
                Bitmap bitmap = decode(new ByteArrayInputStream(bytes.toByteArray()));
                if (bitmap != null) {
                    // Bound this private artwork cache; Android may also reclaim it.
                    File[] existing = activity.getCacheDir().listFiles((dir, name) -> name.startsWith("show-"));
                    if (existing != null) {
                        java.util.Arrays.sort(existing, java.util.Comparator.comparingLong(File::lastModified));
                        long size = bytes.size(); for (File old : existing) size += old.length();
                        int remaining = existing.length;
                        for (File old : existing) {
                            if (remaining < 32 && size < 24L * 1024 * 1024) break;
                            long length = old.length(); if (old.delete()) { size -= length; remaining--; }
                        }
                    }
                    try (OutputStream out = new FileOutputStream(file)) { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out); }
                }
                return bitmap;
            } finally { connection.disconnect(); }
        } catch (Exception unavailable) { return null; }
    }
    private Bitmap decode(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; int count;
        while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
        byte[] data = bytes.toByteArray();
        BitmapFactory.Options options = new BitmapFactory.Options(); options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, options);
        options.inSampleSize = 1;
        while (options.outWidth / options.inSampleSize > 1600 || options.outHeight / options.inSampleSize > 900) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    }
    private String digest(String value) throws Exception {
        byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder(); for (byte b : hash) result.append(String.format("%02x", b)); return result.toString();
    }
    private void open() {
        if (shows.isEmpty()) { configure(); return; }
        FavouriteShows.Show show = shows.get(selected);
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(show.link)).setPackage(show.pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            RecentApps.record(activity, show.pkg);
        } catch (android.content.ActivityNotFoundException | SecurityException missing) {
            Toast.makeText(activity, "Could not open this show. Check its app and link in Edit favourites.", Toast.LENGTH_LONG).show();
        }
    }
    void configure() {
        reload();
        final String revision = Integer.toString(FavouriteShows.remoteState(activity).hashCode());
        CharSequence[] labels = new CharSequence[shows.size() + 1];
        for (int i = 0; i < shows.size(); i++) labels[i] = shows.get(i).title;
        labels[shows.size()] = "+ Add favourite";
        new AlertDialog.Builder(activity).setTitle("Edit favourites").setItems(labels, (d, index) -> {
            if (!revision.equals(Integer.toString(FavouriteShows.remoteState(activity).hashCode()))) { configure(); return; }
            if (index == shows.size()) edit(-1);
            else new AlertDialog.Builder(activity).setTitle(shows.get(index).title)
                    .setItems(new String[]{"Edit", "Move left", "Move right", "Remove"}, (dialog, action) -> {
                        if (!revision.equals(Integer.toString(FavouriteShows.remoteState(activity).hashCode()))) { configure(); return; }
                        if (action == 0) edit(index);
                        else if (action == 3) new AlertDialog.Builder(activity).setTitle("Remove this favourite?")
                                .setMessage(shows.get(index).title).setNegativeButton("Cancel", null)
                                .setPositiveButton("Remove", (a, b) -> { change("remove", index, revision, null); configure(); }).show();
                        else {
                            int target = index + (action == 1 ? -1 : 1);
                            if (target >= 0 && target < shows.size()) change(action == 1 ? "left" : "right", index, revision, null);
                            configure();
                        }
                    }).show();
        }).setNegativeButton("Done", null).show();
    }
    private void edit(int index) {
        final String revision = Integer.toString(FavouriteShows.remoteState(activity).hashCode());
        FavouriteShows.Show old = index < 0 ? new FavouriteShows.Show("", FavouriteShows.ABC, "", "") : shows.get(index);
        LinearLayout form = new LinearLayout(activity); form.setOrientation(VERTICAL); form.setPadding(dp(24), 0, dp(24), 0);
        EditText name = field(form, "Show name", old.title);
        EditText pkg = field(form, "App package (ABC: au.net.abc.iview / 9Now: au.com.ninenow.ctv)", old.pkg);
        EditText link = field(form, "Show link (https://… or iview://show/…)", old.link);
        EditText art = field(form, "Artwork URL (optional HTTPS image; keep asset:… for supplied artwork)", old.art);
        ScrollView scroll = new ScrollView(activity); scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(index < 0 ? "Add favourite" : "Edit favourite")
                .setView(scroll).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String titleValue = name.getText().toString().trim(), packageValue = pkg.getText().toString().trim();
            String linkValue = link.getText().toString().trim(), artValue = art.getText().toString().trim();
            String scheme = Uri.parse(linkValue).getScheme();
            if (titleValue.isEmpty()) { name.setError("Enter a show name"); return; }
            if (!packageValue.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")) { pkg.setError("Enter an app package"); return; }
            if (!("https".equals(scheme) || "iview".equals(scheme) || "ninenow".equals(scheme))) { link.setError("Use an HTTPS, iview or ninenow show link"); return; }
            if (!artValue.isEmpty() && !artValue.startsWith("asset:") && !"https".equals(Uri.parse(artValue).getScheme())) { art.setError("Use an HTTPS image URL or leave empty"); return; }
            FavouriteShows.Show updated = new FavouriteShows.Show(titleValue, packageValue, linkValue, artValue);
            if (change("save", index, revision, updated)) dialog.dismiss();
        }));
        dialog.show();
    }
    private EditText field(LinearLayout form, String hint, String value) {
        TextView caption = text(hint, 12); form.addView(caption);
        EditText field = new EditText(activity); field.setText(value); field.setSingleLine(true);
        field.setTextSize(16); form.addView(field, new LinearLayout.LayoutParams(-1, -2)); return field;
    }
    private boolean change(String operation, int index, String revision, FavouriteShows.Show updated) {
        java.util.Map<String, String> values = new java.util.HashMap<>();
        values.put("operation", operation); values.put("index", Integer.toString(index)); values.put("revision", revision);
        if (updated != null) {
            values.put("title", updated.title); values.put("package", updated.pkg);
            values.put("link", updated.link); values.put("art", updated.art);
        }
        String error = FavouriteShows.change(activity, values);
        if (error != null) { Toast.makeText(activity, error, Toast.LENGTH_LONG).show(); return false; }
        reload(); return true;
    }
    void close() { closed = true; preferences.unregisterOnSharedPreferenceChangeListener(changes); generation++; images.shutdownNow(); cache.evictAll(); }
    private TextView text(String value, int size) {
        TextView view = new TextView(activity); view.setText(value); view.setTextSize(size); view.setTextColor(Color.WHITE);
        view.setTypeface(getResources().getFont(com.gathin.tvhome.R.font.outfit_medium)); return view;
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}
