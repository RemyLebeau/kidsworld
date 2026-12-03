package io.github.dariusquack.kidsworld.addon.kidsmode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.gathin.tvhome.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.shadows.ShadowSQLiteConnection;
import org.robolectric.util.ReflectionHelpers;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.dariusquack.kidsworld.AdultActivity;
import io.github.dariusquack.kidsworld.HomeActivity;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@LooperMode(LooperMode.Mode.PAUSED)
public class AdultModeTest {
    private Context context;
    private KidsLock lock;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("sc_kids", Context.MODE_PRIVATE).edit().clear().commit();
        Settings.Global.putInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 100);
        lock = new KidsLock(context);
        // Exercise the real SQL/accounting without Windows temporary-file dependencies.
        ShadowSQLiteConnection.setUseInMemoryDatabase(true);
        ReflectionHelpers.setStaticField(KidsDb.class, "instance", null);
    }

    @Test(timeout = 30000)
    public void unlockSurvivesNewInstancesAndExpiresOnNextBoot() {
        assertFalse(lock.adultMode());
        assertTrue(lock.startAdultMode());
        assertTrue(new KidsLock(context).adultMode());
        Settings.Global.putInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 101);
        assertFalse(new KidsLock(context).adultMode());
    }

    @Test(timeout = 30000)
    public void missingBootCountCannotUnlockAdults() {
        Settings.Global.putString(context.getContentResolver(), Settings.Global.BOOT_COUNT, null);
        KidsLock unavailable = new KidsLock(context);
        assertFalse(unavailable.startAdultMode());
        assertFalse(unavailable.adultMode());
    }

    @Test(timeout = 30000)
    public void returningToChildrenClearsAdultAccessAndTemporarySettingsPause() {
        assertTrue(lock.startAdultMode());
        lock.pauseGuard();
        assertTrue(lock.endAdultMode());
        KidsLock restored = new KidsLock(context);
        assertFalse(restored.adultMode());
        assertFalse(restored.guardPaused());
    }

    @Test(timeout = 30000)
    public void adultPageCannotBeOpenedWithoutUnlocking() {
        try (ActivityController<AdultActivity> controller = Robolectric.buildActivity(AdultActivity.class).create()) {
            AdultActivity activity = controller.get();
            assertTrue(activity.isFinishing());
            Intent redirect = Shadows.shadowOf(activity).getNextStartedActivity();
            assertEquals(HomeActivity.class.getName(), redirect.getComponent().getClassName());
        }
    }

    @Test(timeout = 30000)
    public void homeRoutesToAdultPageOnlyDuringUnlockedSession() {
        lock.startAdultMode();
        try (ActivityController<HomeActivity> controller = Robolectric.buildActivity(HomeActivity.class).setup()) {
            Intent redirect = Shadows.shadowOf(controller.get()).getNextStartedActivity();
            assertNotNull(redirect);
            assertEquals(AdultActivity.class.getName(), redirect.getComponent().getClassName());
        }
    }

    @Test(timeout = 30000)
    public void returningToChildrenRoutesHomeBackToChildMode() {
        lock.startAdultMode();
        try (ActivityController<AdultActivity> controller = Robolectric.buildActivity(AdultActivity.class).setup()) {
            AdultActivity activity = controller.get();
            View returnButton = findText(activity.getWindow().getDecorView(),
                    activity.getString(R.string.sc_adult_children));
            assertNotNull(returnButton);
            returnButton.performClick();
            assertFalse(lock.adultMode());
            assertTrue(activity.isFinishing());
            assertEquals(HomeActivity.class.getName(), Shadows.shadowOf(activity)
                    .getNextStartedActivity().getComponent().getClassName());
        }
        try (ActivityController<HomeActivity> controller = Robolectric.buildActivity(HomeActivity.class).create()) {
            boolean redirected = ReflectionHelpers.callInstanceMethod(controller.get(), "openAdultHome");
            assertFalse(redirected);
            assertNull(Shadows.shadowOf(controller.get()).getNextStartedActivity());
        }
    }

    @Test(timeout = 30000)
    public void parentMenuRequiresCorrectPinBeforeAdultModeCanBeChosen() {
        lock.setPin("2468");
        try (ActivityController<ParentActivity> controller = Robolectric.buildActivity(ParentActivity.class).setup()) {
            ParentActivity activity = controller.get();
            String title = activity.getString(R.string.sc_adult_mode);
            assertNull(findText(activity.getWindow().getDecorView(), title));
            enterPin(activity, "1111");
            assertFalse(lock.adultMode());
            assertNull(findText(activity.getWindow().getDecorView(), title));
            enterPin(activity, "2468");
            View adultButton = findText(activity.getWindow().getDecorView(), title);
            assertNotNull(adultButton);
            adultButton.performClick();
            assertTrue(lock.adultMode());
            assertEquals(AdultActivity.class.getName(), Shadows.shadowOf(activity)
                    .getNextStartedActivity().getComponent().getClassName());
        }
    }

    @Test(timeout = 30000)
    public void settingsKeyIsBlockedAgainAfterLeavingAdultMode() {
        KidsGuard guard = new KidsGuard();
        ReflectionHelpers.setField(guard, "lock", lock);
        KeyEvent key = new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SETTINGS);
        assertTrue(guard.onKeyEvent(key));
        lock.startAdultMode();
        assertFalse(guard.onKeyEvent(key));
        lock.endAdultMode();
        assertTrue(guard.onKeyEvent(key));
    }

    @Test(timeout = 30000)
    public void phoneLockEndsAdultModeAndPhoneUnlockCannotReenterIt() {
        AtomicBoolean returnedHome = new AtomicBoolean();
        KidsRemote remote = new KidsRemote(context, new KidsRemote.Listener() {
            @Override public void onChange() {}
            @Override public void onMessage(String text) {}
            @Override public void onOpenSettings() {}
            @Override public void onLock() { returnedHome.set(true); }
        });
        try {
            lock.startAdultMode();
            Map<String, String> request = new HashMap<>();
            request.put("a", "lock");
            request.put("v", "1");
            String error = ReflectionHelpers.callInstanceMethod(remote, "act",
                    ReflectionHelpers.ClassParameter.from(Map.class, request));
            assertNull(error);
            assertFalse(lock.adultMode());
            assertTrue(returnedHome.get());
            assertTrue(new KidsGate(context).lockedNow());
            request.put("v", "0");
            ReflectionHelpers.callInstanceMethod(remote, "act",
                    ReflectionHelpers.ClassParameter.from(Map.class, request));
            assertFalse(new KidsGate(context).lockedNow());
            assertFalse(lock.adultMode());
        } finally {
            remote.stop();
        }
    }

    @Test(timeout = 30000)
    public void adultViewingIsExcludedAndChildAccountingResumesAfterRelocking() {
        KidsDb db = KidsDb.get(context);
        KidsProfile child = new KidsProfile("adult-accounting-test", "Child", 0);
        db.addUsage(child.id, 3_000);
        KidsGuard guard = new KidsGuard();
        ReflectionHelpers.setField(guard, "lock", lock);
        ReflectionHelpers.setField(guard, "db", db);
        ReflectionHelpers.setField(guard, "foreground", "example.video");
        ReflectionHelpers.setField(guard, "payer", child);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        ReflectionHelpers.setField(guard, "countedAt", SystemClock.elapsedRealtime());
        lock.startAdultMode();
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30));
        ReflectionHelpers.callInstanceMethod(guard, "count");
        assertEquals(3_000, db.account(child).usedMs);
        lock.endAdultMode();
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10));
        ReflectionHelpers.callInstanceMethod(guard, "count");
        assertEquals(13_000, db.account(child).usedMs);
    }

    private void enterPin(Activity activity, String pin) {
        for (char digit : pin.toCharArray()) {
            int keyCode = KeyEvent.KEYCODE_0 + digit - '0';
            activity.onKeyDown(keyCode, new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
    }

    private View findText(View root, String text) {
        if (root instanceof TextView && text.contentEquals(((TextView) root).getText())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
