package io.github.dariusquack.kidsworld.addon.kidsmode;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.gathin.tvhome.R;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;

import io.github.dariusquack.kidsworld.AppEntry;
import io.github.dariusquack.kidsworld.AdultActivity;
import io.github.dariusquack.kidsworld.AdultUi;
import io.github.dariusquack.kidsworld.HomeActivity;
import io.github.dariusquack.kidsworld.AppRepository;
import io.github.dariusquack.kidsworld.HomeApps;

/**
 * Elternbereich von Kids Mode: erst die PIN (beim ersten Mal festlegen), dann Kinder verwalten (Name, Farbe, Apps,
 * Favoriten), Einstellungen öffnen, PIN ändern. Schließt sich nach zwei Minuten ohne Eingabe von selbst, damit ein offen gelassener
 * Elternbereich nicht beim Kind landet; beim Verlassen ist er sofort wieder zu (noHistory).
 */
public final class ParentActivity extends Activity {
    private static final long IDLE_MS = 120_000;

    private enum Mode { CHECK, NEW, REPEAT }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable idle = this::finish;
    private KidsLock lock;
    private KidsProfiles profiles;
    private KidsGate gate;
    private KidsDb db;
    private LinearLayout root;
    private Typeface regular, medium;
    /** Position des Sprach-Knopfs im Menü: Er behält den Fokus, damit man weiterschalten kann. */
    private int languageRow;
    private Runnable backAction;
    private final java.util.concurrent.ExecutorService appWorker = Executors.newSingleThreadExecutor();
    private int appGeneration;

    // PIN-Eingabe
    private Mode mode;
    private final StringBuilder entered = new StringBuilder();
    private String firstPin;
    private TextView pinTitle, pinDots, pinError;
    private final LinearLayout[] pinRows = new LinearLayout[4];
    private int selectedPinRow;
    private final Set<Integer> pinKeysDown = new java.util.HashSet<>();
    private final Runnable pinSubmission = this::submitPin;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        KidsLanguage.apply(this);
        lock = new KidsLock(this);
        profiles = new KidsProfiles(this);
        gate = new KidsGate(this);
        db = KidsDb.get(this);
        regular = getResources().getFont(R.font.outfit_regular);
        medium = getResources().getFont(R.font.outfit_medium);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setMinimumHeight(getResources().getDisplayMetrics().heightPixels);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(64), dp(40), dp(64), dp(32));
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        // Das Bild gehört zur Seite, nicht zum Inhalt: Es bleibt stehen, wenn lange Menüs scrollen.
        page.setBackgroundColor(AdultUi.CANVAS);
        page.addView(root);
        setContentView(page);
        showPin(lock.hasPin() ? Mode.CHECK : Mode.NEW);
    }

    @Override
    protected void onResume() {
        super.onResume();
        onUserInteraction();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(idle);
        super.onPause();
    }

    @Override
    public void onUserInteraction() {
        handler.removeCallbacks(idle);
        handler.postDelayed(idle, IDLE_MS);
    }

    // ---------- PIN ----------

    private void showPin(Mode m) {
        mode = m;
        handler.removeCallbacks(pinSubmission);
        root.setPadding(dp(64), dp(24), dp(64), dp(24));
        entered.setLength(0);
        root.removeAllViews();
        root.addView(text(getString(R.string.sc_parent_title), 30, medium, Color.WHITE));
        pinTitle = text(getString(m == Mode.CHECK ? R.string.sc_parent_pin_enter
                : m == Mode.NEW ? R.string.sc_parent_pin_new : R.string.sc_parent_pin_repeat), 18, regular, 0xCCFFFFFF);
        pinTitle.setPadding(0, dp(8), 0, 0);
        root.addView(pinTitle);
        pinDots = text("", 32, medium, Color.WHITE);
        pinDots.setPadding(0, dp(12), 0, 0);
        root.addView(pinDots);
        pinError = text("", 15, regular, 0xFFFF8A8A);
        root.addView(pinError);

        TextView hint = text("Up / Down chooses a row. Left / OK / Right enters a digit.",
                16, regular, AdultUi.SECONDARY);
        hint.setPadding(0, dp(8), 0, dp(8));
        root.addView(hint);
        LinearLayout headings = new LinearLayout(this);
        for (String heading : new String[]{"LEFT", "OK", "RIGHT"}) {
            headings.addView(text(heading, 14, medium, AdultUi.SECONDARY),
                    new LinearLayout.LayoutParams(0, dp(24), 1));
        }
        root.addView(headings, new LinearLayout.LayoutParams(dp(432), -2));
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"Delete", "0", "Clear"}};
        for (int row = 0; row < keys.length; row++) {
            LinearLayout strip = new LinearLayout(this);
            strip.setGravity(Gravity.CENTER_VERTICAL);
            strip.setFocusable(true);
            strip.setBackground(AdultUi.surface(this, 8));
            strip.setContentDescription("Row " + (row + 1) + ": " + String.join(", ", keys[row]));
            // The entire row is the focus stop. Digits never receive focus, clicks or pressed feedback.
            strip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            for (String key : keys[row]) {
                TextView digit = text(key, key.length() == 1 ? 24 : 16, medium, AdultUi.TEXT);
                digit.setFocusable(false); digit.setClickable(false);
                digit.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                strip.addView(digit, new LinearLayout.LayoutParams(0, dp(44), 1));
            }
            final int position = row;
            strip.setOnFocusChangeListener((v, focused) -> { if (focused) selectedPinRow = position; });
            pinRows[row] = strip;
            LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(dp(432), dp(44));
            layout.topMargin = dp(6);
            root.addView(strip, layout);
        }
        updateDots();
        selectedPinRow = 1;
        pinRows[selectedPinRow].requestFocus();
        long locked = lock.lockedFor();
        if (m == Mode.CHECK && locked > 0) showLocked(locked);
    }

    private boolean isPinKey(int key) {
        return key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN
                || key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT
                || key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                || key == KeyEvent.KEYCODE_NUMPAD_ENTER || key == KeyEvent.KEYCODE_BUTTON_A
                || key == KeyEvent.KEYCODE_DEL || (key >= KeyEvent.KEYCODE_0 && key <= KeyEvent.KEYCODE_9);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        // Consume the matching key-up even if the final digit has already opened the parent menu.
        if (event.getAction() == KeyEvent.ACTION_UP && pinKeysDown.remove(key)) return true;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() > 0
                && pinKeysDown.contains(key)) return true;
        if (mode != null && pinDots != null && pinDots.isAttachedToWindow() && isPinKey(key)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                pinKeysDown.add(key);
                if (event.getRepeatCount() == 0) {
                    onUserInteraction();
                    enterPinKey(key);
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void enterPinKey(int key) {
        if (key == KeyEvent.KEYCODE_DEL) { deleteDigit(); return; }
        if (entered.length() >= PinHash.LENGTH) return;
        if (key >= KeyEvent.KEYCODE_0 && key <= KeyEvent.KEYCODE_9) {
            addDigit((char) ('0' + key - KeyEvent.KEYCODE_0)); return;
        }
        if (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN) {
            selectedPinRow = Math.max(0, Math.min(3, selectedPinRow + (key == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1)));
            pinRows[selectedPinRow].requestFocus(); return;
        }
        int column = key == KeyEvent.KEYCODE_DPAD_LEFT ? 0 : key == KeyEvent.KEYCODE_DPAD_RIGHT ? 2 : 1;
        if (selectedPinRow == 3) {
            if (column == 0) deleteDigit();
            else if (column == 1) addDigit('0');
            else { handler.removeCallbacks(pinSubmission); entered.setLength(0); pinError.setText(""); updateDots(); }
        } else addDigit((char) ('1' + selectedPinRow * 3 + column));
    }

    private void addDigit(char c) {
        if (entered.length() >= PinHash.LENGTH) return;
        entered.append(c);
        pinError.setText("");
        updateDots();
        if (entered.length() == PinHash.LENGTH) handler.postDelayed(pinSubmission, 150);
    }

    private void deleteDigit() {
        handler.removeCallbacks(pinSubmission);
        if (entered.length() > 0) entered.setLength(entered.length() - 1);
        updateDots();
    }

    private void updateDots() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < PinHash.LENGTH; i++) s.append(i < entered.length() ? "●" : "○").append(i < 3 ? "  " : "");
        pinDots.setText(s);
        pinDots.setContentDescription(entered.length() + " of " + PinHash.LENGTH + " digits entered");
    }

    private void submitPin() {
        if (mode == null || entered.length() != PinHash.LENGTH) return;
        String pin = entered.toString();
        entered.setLength(0);
        switch (mode) {
            case CHECK:
                KidsLock.Result r = lock.check(pin);
                if (r == KidsLock.Result.OK) {
                    showMenu();
                    return;
                }
                if (r == KidsLock.Result.LOCKED) {
                    showLocked(lock.lockedFor());
                } else {
                    pinError.setText(R.string.sc_parent_pin_wrong);
                }
                break;
            case NEW:
                firstPin = pin;
                showPin(Mode.REPEAT);
                return;
            case REPEAT:
                if (pin.equals(firstPin)) {
                    lock.setPin(pin);
                    KidsRemote.endSessions();
                    firstPin = null;
                    showMenu();
                    return;
                }
                showPin(Mode.NEW);
                pinError.setText(R.string.sc_parent_pin_mismatch);
                return;
        }
        updateDots();
    }

    private void showLocked(long ms) {
        pinError.setText(getString(R.string.sc_parent_pin_locked, (int) Math.ceil(ms / 1000.0)));
    }

    // ---------- Menü ----------

    private void showMenu() {
        mode = null;
        backAction = this::finish;
        appGeneration++;
        root.removeAllViews();
        root.addView(text("Parents", 30, medium, AdultUi.TEXT));
        boolean guard = KidsGuard.running();
        TextView status = text(guard ? "Child protection active" : "Child protection unavailable", 16,
                regular, guard ? 0xFF8CDCB0 : 0xFFFFB4AB);
        status.setPadding(0, dp(8), 0, dp(20));
        root.addView(status);
        View first = addButton("Watch as adult", v -> {
            if (!lock.startAdultMode()) {
                Toast.makeText(this, R.string.sc_adult_unavailable, Toast.LENGTH_LONG).show(); return;
            }
            startActivity(new Intent(this, AdultActivity.class)); finish();
        });
        addButton("Children", v -> showChildren());
        addButton("Approvals (" + db.waiting().size() + ")", v -> showPending());
        addButton("Settings", v -> showParentSettings());
        addButton("Connect your phone", v -> showPhone());
        addButton("Return to children", v -> {
            if (!lock.endAdultMode()) {
                Toast.makeText(this, R.string.sc_adult_lock_failed, Toast.LENGTH_LONG).show(); return;
            }
            startActivity(new Intent(this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
        first.requestFocus();
    }

    private void showParentSettings() {
        backAction = this::showMenu;
        appGeneration++;
        root.removeAllViews();
        root.addView(text("Parent settings", 28, medium, AdultUi.TEXT));
        View first = addButton("Child app access", v -> showAppChildren());
        menuButton(lock.calmMotion() ? R.string.sc_parent_calm_on : R.string.sc_parent_calm_off, v -> {
            lock.setCalmMotion(!lock.calmMotion()); showParentSettings();
            root.getChildAt(2).requestFocus();
        });
        String language = lock.language();
        View languageButton = menuButton(KidsLanguage.GERMAN.equals(language) ? R.string.sc_parent_lang_de
                : KidsLanguage.ENGLISH.equals(language) ? R.string.sc_parent_lang_en : R.string.sc_parent_lang_auto, v -> {
            lock.setLanguage(KidsLanguage.next(lock.language())); KidsLanguage.apply(this);
            showParentSettings(); root.getChildAt(languageRow).requestFocus();
        });
        languageRow = root.indexOfChild(languageButton);
        menuButton(R.string.sc_parent_settings, v -> { lock.pauseGuard(); HomeApps.openSettings(this); });
        menuButton(R.string.sc_parent_change_pin, v -> showPin(Mode.NEW));
        menuButton(R.string.sc_parent_forget_phones, v -> new AlertDialog.Builder(this)
                .setTitle("Remove all paired phones?")
                .setMessage("Each phone will need the parent PIN and a new TV pairing code to connect again.")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Remove phones", (d, w) -> { KidsRemote.forgetDevices(this);
                    Toast.makeText(this, "Paired phones removed", Toast.LENGTH_SHORT).show(); }).show());
        addButton("Back", v -> showMenu());
        first.requestFocus();
    }

    private void showPhone() {
        backAction = this::showMenu;
        appGeneration++;
        root.removeAllViews();
        root.addView(text("Connect your phone", 28, medium, AdultUi.TEXT));
        String address = KidsGuard.running() ? KidsRemote.address() : null;
        TextView help = text(address == null ? "Phone control is unavailable. Check child protection and Wi-Fi."
                : "Open Blowes TV, or use this address on the same Wi-Fi:\n\n" + address
                + "\n\nSign in with the parent PIN. A new phone also needs the code shown on this TV.",
                18, regular, AdultUi.SECONDARY);
        help.setPadding(dp(24), dp(24), dp(24), dp(24));
        root.addView(help, new LinearLayout.LayoutParams(dp(620), -2));
        addButton("Back", v -> showMenu()).requestFocus();
    }

    @Override public void onBackPressed() {
        if (mode != null) { finish(); return; }
        if (backAction != null) backAction.run(); else finish();
    }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        appGeneration++; appWorker.shutdownNow();
        super.onDestroy();
    }

    private View menuButton(int label, View.OnClickListener click) {
        TextView b = button(getString(label), 20);
        b.setOnClickListener(click);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(24), 0, dp(24), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(620), dp(52));
        lp.topMargin = dp(8);
        root.addView(b, lp);
        return b;
    }

    // ---------- Bestätigungen ----------

    private void showPending() {
        backAction = this::showMenu;
        appGeneration++;
        root.removeAllViews();
        root.addView(text(getString(R.string.sc_parent_title_pending), 28, medium, Color.WHITE));
        View first = null;
        for (KidsDb.Task t : db.waiting()) {
            KidsProfile p = profiles.byId(t.kid);
            String who = (p != null ? p.name : "?") + ": " + t.title + " (+" + t.minutes + ")";
            View b = addButton(getString(R.string.sc_parent_confirm_task, who), v -> {
                db.confirm(profiles, t.runId);
                showPending();
            });
            addButton(getString(R.string.sc_parent_reject_task), v -> {
                db.reject(t.runId, "");
                showPending();
            });
            if (first == null) first = b;
        }
        View done = addButton(getString(R.string.sc_parent_done), v -> showMenu());
        (first != null ? first : done).requestFocus();
    }

    // ---------- Kinder ----------

    private void showChildren() {
        backAction = this::showMenu;
        appGeneration++;
        root.removeAllViews();
        root.addView(text(getString(R.string.sc_parent_children), 30, medium, Color.WHITE));
        View first = null;
        for (KidsProfile p : profiles.list()) {
            View b = addButton(p.name, v -> showChild(p.id));
            if (first == null) first = b;
        }
        addButton(getString(R.string.sc_parent_new_child), v -> askName());
        addButton(getString(R.string.sc_parent_done), v -> showMenu());
        if (first != null) first.requestFocus();
    }

    /** Direkter Weg zu den Apps: Bei einem Kind sofort die Liste, sonst erst das Kind wählen. */
    private void showAppChildren() {
        backAction = this::showParentSettings;
        appGeneration++;
        List<KidsProfile> kids = profiles.list();
        if (kids.size() == 1) {
            showApps(kids.get(0).id, this::showParentSettings);
            return;
        }
        root.removeAllViews();
        root.addView(text(getString(R.string.sc_parent_menu_apps), 30, medium, Color.WHITE));
        View first = null;
        for (KidsProfile p : kids) {
            View b = addButton(p.name, v -> showApps(p.id, this::showAppChildren));
            if (first == null) first = b;
        }
        addButton(getString(R.string.sc_parent_done), v -> showMenu());
        first.requestFocus();
    }

    private void askName() {
        EditText name = new EditText(this);
        name.setSingleLine(true);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.sc_parent_child_name)
                .setView(name)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (!n.isEmpty()) showChild(profiles.add(n).id);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private KidsProfile child(String id) {
        for (KidsProfile p : profiles.list()) {
            if (p.id.equals(id)) return p;
        }
        return profiles.active();
    }

    private void showChild(String id) {
        backAction = this::showChildren;
        appGeneration++;
        KidsProfile p = child(id);
        root.removeAllViews();
        ImageView face = new ImageView(this);
        face.setImageBitmap(KidsArt.avatar(this, p));
        root.addView(face, new LinearLayout.LayoutParams(dp(84), dp(84)));
        root.addView(text(p.name, 26, medium, Color.WHITE));
        root.addView(text(getString(R.string.sc_parent_used, (int) (db.account(p).usedMs / 60_000)), 14, regular, 0xCCFFFFFF));
        View first = addButton(getString(R.string.sc_parent_child_apps), v -> showApps(p.id, () -> showChild(p.id)));
        addButton(getString(R.string.sc_parent_child_avatar), v -> {
            KidsProfile c = child(p.id);
            c.avatar = (c.avatar + 1) % KidsProfile.AVATARS.length;
            profiles.save(c);
            showChild(p.id);
        });
        addButton(limitLabel(p), v -> {
            KidsProfile c = child(p.id);
            KidsProfile.Day d = todayOf(c);
            d.base = next(LIMITS, d.base);
            c.timeOn = d.base > 0;
            profiles.save(c);
            showChild(p.id);
        });
        addButton(bedLabel(p), v -> {
            KidsProfile c = child(p.id);
            KidsProfile.Day d = todayOf(c);
            d.to = next(TV_ENDS, d.to);
            profiles.save(c);
            showChild(p.id);
        });
        addButton(getString(R.string.sc_parent_bonus), v -> {
            db.correct(child(p.id), BONUS_MIN, getString(R.string.sc_parent_bonus));
            showChild(p.id);
        });
        if (profiles.list().size() > 1) {
            addButton(getString(R.string.sc_parent_child_delete), v -> {
                new AlertDialog.Builder(this).setTitle("Delete " + p.name + "?")
                        .setMessage("This removes the child profile and its tasks. This cannot be undone.")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Delete profile", (dialog, which) -> {
                            db.deleteTasksOf(p.id); profiles.remove(child(p.id)); showChildren();
                        }).show();
            });
        }
        addButton(getString(R.string.sc_parent_done), v -> showChildren());
        first.requestFocus();
    }

    private static final int[] LIMITS = {0, 30, 60, 90, 120, 180};
    /** Am TV lässt sich nur der heutige Tag ändern; die ganze Woche gibt es am Handy. */
    private static final int[] TV_ENDS = {KidsProfile.WHOLE_DAY_END, 18 * 60, 19 * 60, 19 * 60 + 30, 20 * 60, 20 * 60 + 30, 21 * 60};
    private static final int BONUS_MIN = 30;

    private static int next(int[] options, int current) {
        for (int i = 0; i < options.length; i++) {
            if (options[i] == current) return options[(i + 1) % options.length];
        }
        return options[0];
    }

    private KidsProfile.Day todayOf(KidsProfile p) {
        return p.week()[KidsCalendar.weekday(db.today())];
    }

    private String limitLabel(KidsProfile p) {
        return p.timeOn ? getString(R.string.sc_parent_limit, todayOf(p).base) : getString(R.string.sc_parent_limit_off);
    }

    private String bedLabel(KidsProfile p) {
        KidsProfile.Day d = todayOf(p);
        if (d.from == 0 && d.to == KidsProfile.WHOLE_DAY_END) return getString(R.string.sc_parent_bed_off);
        return getString(R.string.sc_parent_bed, d.from / 60, d.from % 60, d.to / 60, d.to % 60);
    }

    private View addButton(String label, View.OnClickListener click) {
        TextView b = button(label, 18);
        b.setOnClickListener(click);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(24), 0, dp(24), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(620), dp(52));
        lp.topMargin = dp(6);
        root.addView(b, lp);
        return b;
    }

    // ---------- Apps eines Kindes ----------

    private void showApps(String id, Runnable back) {
        backAction = back;
        appGeneration++;
        root.removeAllViews();
        root.addView(text(child(id).name + ": " + getString(R.string.sc_parent_apps), 30, medium, Color.WHITE));
        TextView hint = text("Choose an app to review access, favourites and screen time.", 16, regular, AdultUi.SECONDARY);
        hint.setPadding(0, dp(4), 0, dp(12));
        root.addView(hint);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(dp(620), dp(330)));
        TextView done = button(getString(R.string.sc_parent_done), 20);
        done.setOnClickListener(v -> back.run());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(300), dp(56));
        dlp.topMargin = dp(12);
        root.addView(done, dlp);

        int generation = appGeneration;
        appWorker.execute(() -> {
            List<AppEntry> apps = AppRepository.load(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || generation != appGeneration) return;
                Set<String> settings = KidsLock.settingsPackages(this);
                for (AppEntry a : apps) {
                    if (!settings.contains(a.pkg)) list.addView(appRow(a, id));
                }
                if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
            });
        });
    }

    private View appRow(AppEntry app, String id) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(AdultUi.surface(this, 8));
        AdultUi.buttonSemantics(row);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.setFocusable(true);
        row.setClickable(true);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(app.icon);
        row.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView name = text(app.label, 18, regular, Color.WHITE);
        name.setGravity(Gravity.START);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, -2, 1);
        nlp.setMarginStart(dp(16));
        row.addView(name, nlp);
        TextView state = text("", 16, medium, Color.WHITE);
        row.addView(state);
        Runnable paint = () -> {
            KidsProfile p = child(id);
            boolean f = row.isFocused(), on = p.allowed.contains(app.pkg), fav = p.favorites.contains(app.pkg);
            name.setTextColor(AdultUi.TEXT);
            String label = getString(on ? R.string.sc_parent_allowed : R.string.sc_parent_blocked);
            if (fav) label += " · " + getString(R.string.sc_parent_favorite);
            if (p.free.contains(app.pkg)) label += " · " + getString(R.string.sc_parent_free);
            state.setText(label);
            state.setTextColor(on ? 0xFF8CDCB0 : 0xFFFFB4AB);
        };
        row.setOnFocusChangeListener((v, f) -> paint.run());
        row.setOnClickListener(v -> {
            KidsProfile p = child(id);
            boolean[] selected = {p.allowed.contains(app.pkg), p.favorites.contains(app.pkg), !p.free.contains(app.pkg)};
            new AlertDialog.Builder(this).setTitle(app.label)
                    .setMultiChoiceItems(new String[]{"Allowed for this child", "Favourite in child home", "Counts toward screen time"},
                            selected, (dialog, which, checked) -> selected[which] = checked)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("Save", (dialog, which) -> {
                        KidsProfile latest = child(id);
                        if (selected[0]) latest.allowed.add(app.pkg); else latest.allowed.remove(app.pkg);
                        if (selected[0] && selected[1]) latest.favorites.add(app.pkg); else latest.favorites.remove(app.pkg);
                        if (selected[2]) latest.free.remove(app.pkg); else latest.free.add(app.pkg);
                        profiles.save(latest); paint.run(); row.requestFocus();
                    }).show();
        });
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(60));
        lp.topMargin = dp(6);
        row.setLayoutParams(lp);
        return row;
    }

    // ---------- Bausteine ----------

    private TextView text(String s, int sp, Typeface tf, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private TextView button(String s, int sp) {
        TextView b = text(s, sp, medium, Color.WHITE);
        b.setBackground(AdultUi.surface(this, 8));
        AdultUi.buttonSemantics(b);
        b.setFocusable(true);
        b.setClickable(true);
        b.setTextColor(AdultUi.TEXT);
        b.setLayoutParams(new ViewGroup.LayoutParams(-2, -2));
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
