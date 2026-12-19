package com.rc.updater.sample;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.widget.Switch;
import android.widget.TextView;

import com.rc.updater.Updater;

public final class MainActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        if (getResources().getConfiguration().screenWidthDp > 540)
            findViewById(R.id.content).getLayoutParams().width = Math.round(540 * getResources().getDisplayMetrics().density);
        ((TextView) findViewById(R.id.installed)).setText(Updater.installed(this));
        ((TextView) findViewById(R.id.repository)).setText(SampleApp.REPO);
        findViewById(R.id.check).setOnClickListener(v -> Updater.check(this));
        findViewById(R.id.choose).setOnClickListener(v -> Updater.choose(this));
        findViewById(R.id.releases).setOnClickListener(v ->
                SampleApp.open(this, "https://github.com/" + SampleApp.REPO + "/releases"));
        bind(R.id.automatic, "app_update");
        bind(R.id.preview, "app_update_preview");
        bind(R.id.fallback, "app_update_fallback");
        if (state == null) Updater.auto(this);
    }

    @Override protected void onResume() {
        super.onResume();
        ((Switch) findViewById(R.id.automatic)).setChecked(Updater.frequency() != Updater.Frequency.NEVER);
    }

    private void bind(int id, String key) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        Switch toggle = findViewById(id);
        toggle.setChecked(prefs.getBoolean(key, false));
        toggle.setOnCheckedChangeListener((button, enabled) ->
                prefs.edit().putBoolean(key, enabled).apply());
    }
}
