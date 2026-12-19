package com.rc.updater;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Initialise once from Application. The library does no network I/O until a check or download. */
public final class Updater {
    private Updater() {}

    public interface Browser { void open(Context context, String url); }
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static final String SKIP = "app_update_skip";
    private static final String RESET = "app_update_reset";
    private static final long DAY = 86_400_000L;
    private static final String AUTO = "app_update";
    private static final String WEEKLY = "app_update_weekly";
    private static Application app;
    static String edition, version;
    static Browser browser;
    static ReleaseSource source;
    private static Map<String, Integer> labels;
    private static Pending checking;

    /** Main-thread state. A manual tap can take over an in-flight automatic check. */
    private static final class Pending {
        WeakReference<Activity> host;
        boolean manual, choose;

        void target(Activity a, boolean requested, boolean switchEdition) {
            host = new WeakReference<>(a);
            manual = requested;
            choose = switchEdition;
        }
    }

    public static void init(Application application, String repository, String prefix, String installedEdition,
                            String installedVersion, Browser pageBrowser) {
        init(application, repository, prefix, installedEdition, installedVersion, pageBrowser, null);
    }

    /** Supply edition IDs and localized string resource IDs in display order, or null for the original catalog. */
    public static void init(Application application, String repository, String prefix, String installedEdition,
                            String installedVersion, Browser pageBrowser, Map<String, Integer> editions) {
        Map<String, Integer> names = editions == null ? null : new LinkedHashMap<>(editions);
        String[] ids = names == null ? Catalog.EDITIONS : names.keySet().toArray(new String[0]);
        Catalog.validate(ids, installedEdition);
        app = application;
        edition = installedEdition;
        version = installedVersion;
        browser = pageBrowser;
        labels = names;
        source = new ReleaseSource(repository, prefix, Build.SUPPORTED_ABIS, UpdateHttp::open, ids);
    }

    static SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(app);
    }

    public static String installed(Context c) {
        return c.getString(R.string.up_installed, label(c, edition), version);
    }

    static String label(Context c, String id) {
        if (labels != null) {
            Integer name = labels.get(id);
            return name == null || name == 0 ? id : c.getString(name);
        }
        switch (id) {
            case "lite": return c.getString(R.string.up_lite);
            case "all": return c.getString(R.string.up_all);
            case "adblock": return c.getString(R.string.up_adblock);
            default: return id;
        }
    }

    public enum Frequency { DAILY, WEEKLY, NEVER }

    /** Retain the original opt-in flag so existing hosts and user preferences stay compatible. */
    public static Frequency frequency() {
        if (!prefs().getBoolean(AUTO, false)) return Frequency.NEVER;
        return prefs().getBoolean(WEEKLY, false) ? Frequency.WEEKLY : Frequency.DAILY;
    }

    public static void setFrequency(Frequency value) {
        prefs().edit().putBoolean(AUTO, value != Frequency.NEVER)
                .putBoolean(WEEKLY, value == Frequency.WEEKLY).apply();
    }

    public static void auto(Activity a) {
        if (frequency() != Frequency.NEVER) check(a, false, false);
    }

    public static void check(Activity a) { check(a, true, false); }
    public static void choose(Activity a) { check(a, true, true); }

    private static void check(Activity a, boolean manual, boolean choose) {
        SharedPreferences p = prefs();
        boolean preview = p.getBoolean("app_update_preview", false);
        boolean fallback = p.getBoolean("app_update_fallback", false);
        String key = preview ? "app_update_at_preview" : "app_update_at";
        long age = System.currentTimeMillis() - p.getLong(key, 0);
        long reset = p.getLong(RESET, 0);
        if (!manual && age >= 0 && age < (frequency() == Frequency.WEEKLY ? 7 * DAY : DAY)) return;
        if (UpdateService.current != null) {
            if (manual) a.startActivity(UpdateActivity.jobIntent(a, UpdateService.current));
            return;
        }
        if (manual) Toast.makeText(a, R.string.up_checking, Toast.LENGTH_SHORT).show();
        if (checking != null) {
            if (manual) checking.target(a, true, choose);
            return;
        }
        Pending pending = checking = new Pending();
        pending.target(a, manual, choose);
        ReleaseSource client = source;
        IO.execute(() -> {
            Release result = null;
            int error = R.string.up_check_failed;
            try {
                result = client.check(preview, fallback, Math.max(reset, p.getLong(RESET, 0)));
            } catch (ReleaseSource.Unavailable missing) {
                error = R.string.up_no_release;
            } catch (Exception ignored) {
                // The release page is still usable when the API is unavailable.
            }
            SharedPreferences.Editor edit = p.edit().putLong(RESET, client.retryAt);
            if (result != null) edit.putLong(key, System.currentTimeMillis());
            edit.apply();
            Release r = result;
            int reason = error;
            long retry = client.retryAt;
            MAIN.post(() -> {
                checking = null;
                Activity host = pending.host.get();
                if (host == null || host.isFinishing() || host.isDestroyed()) return;
                if (!pending.manual && (!host.hasWindowFocus() || frequency() == Frequency.NEVER)) return;
                if (preview != p.getBoolean("app_update_preview", false)) {
                    if (pending.manual) check(host, true, pending.choose);
                    return;
                }
                if (r == null || ReleaseVersion.parse(version) == null) {
                    if (pending.manual) UpdateActivity.error(host, reason, retry);
                    return;
                }
                int compared = r.compare(version);
                if (compared < 0 || (compared == 0 && !pending.choose)) {
                    if (pending.manual) Toast.makeText(host, app.getString(R.string.up_latest, version), Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!pending.manual && r.tag.equals(p.getString(SKIP, ""))) return;
                UpdateActivity.offer(host, r, pending.choose);
            });
        });
    }
}
