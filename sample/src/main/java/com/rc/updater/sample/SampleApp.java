package com.rc.updater.sample;

import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.rc.updater.Updater;

import java.util.Collections;

public final class SampleApp extends Application {
    static final String REPO = "CandyTek/github-rc-updater-android";

    @Override public void onCreate() {
        super.onCreate();
        Updater.init(this, REPO, "rcupdater", "lite", BuildConfig.VERSION_NAME, SampleApp::open,
                Collections.singletonMap("lite", R.string.sample_edition));
    }

    static void open(Context context, String url) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, R.string.no_browser, Toast.LENGTH_LONG).show();
        }
    }
}
