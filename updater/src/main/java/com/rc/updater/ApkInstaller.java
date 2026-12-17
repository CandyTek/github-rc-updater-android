package com.rc.updater;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

/** Check the payload against the selected asset before handing it to Android for final approval. */
final class ApkInstaller {
    static final class Rejected extends IOException {
        Rejected() {}
        Rejected(String message) { super(message); }
    }

    @SuppressWarnings("deprecation")
    static void validate(Context c, File path, Release.Apk expected) throws Exception {
        PackageManager pm = c.getPackageManager();
        int flags = PackageManager.GET_META_DATA | PackageManager.GET_SIGNATURES;
        PackageInfo local = pm.getPackageInfo(c.getPackageName(), flags);
        PackageInfo next = pm.getPackageArchiveInfo(path.getAbsolutePath(), flags);
        if (next == null || next.applicationInfo == null) throw new Rejected();
        if (!local.packageName.equals(next.packageName)) throw new Rejected();
        if (local.signatures == null || local.signatures.length == 0
                || !Arrays.equals(local.signatures, next.signatures)) throw new Rejected();
        boolean debug = (local.applicationInfo.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (debug != archiveDebuggable(pm, path, next.applicationInfo)) throw new Rejected();
        Bundle data = next.applicationInfo.metaData;
        if (data == null || !expected.edition.equals(data.getString("com.rc.updater.edition"))
                || !expected.arch.equals(data.getString("com.rc.updater.abi"))) throw new Rejected();
        ReleaseVersion version = ReleaseVersion.parse(next.versionName);
        ReleaseVersion current = ReleaseVersion.parse(local.versionName);
        if (version == null || current == null || version.compareTo(ReleaseVersion.parse(expected.tag)) != 0)
            throw new Rejected();
        int change = version.compareTo(current);
        int code = Build.VERSION.SDK_INT >= 28 ? Long.compare(next.getLongVersionCode(), local.getLongVersionCode())
                : Integer.compare(next.versionCode, local.versionCode);
        if (change < 0 || code < 0 || (change > 0 && code == 0)
                || (change == 0 && expected.edition.equals(Updater.edition))) throw new Rejected();
    }

    static boolean archiveDebuggable(PackageManager pm, File apk, ApplicationInfo info) throws Exception {
        if ((info.flags & ApplicationInfo.FLAG_HAS_CODE) != 0)
            return (info.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;

        // Android 15 can return an uninitialized flags field for an archive. Read the
        // signed APK's manifest directly, never the installed application's resources.
        ApplicationInfo archive = new ApplicationInfo(info);
        archive.sourceDir = archive.publicSourceDir = apk.getAbsolutePath();
        Resources res = pm.getResourcesForApplication(archive);
        // The default asset search may return an overlay's manifest. Use a resource
        // from the APK itself to select its AssetManager cookie.
        int cookie = 0;
        for (int id : new int[] {archive.labelRes, archive.icon}) {
            if (id == 0 || !archive.packageName.equals(res.getResourcePackageName(id))) continue;
            TypedValue value = new TypedValue();
            res.getValue(id, value, false);
            if (value.assetCookie > 0) {
                cookie = value.assetCookie;
                break;
            }
        }
        try (XmlResourceParser xml = res.getAssets().openXmlResourceParser(cookie, "AndroidManifest.xml")) {
            while (xml.next() != XmlResourceParser.END_DOCUMENT) {
                if (xml.getEventType() != XmlResourceParser.START_TAG) continue;
                if (xml.getDepth() == 1) {
                    String name = xml.getAttributeValue(null, "package");
                    if (!"manifest".equals(xml.getName()) || !info.packageName.equals(name))
                        throw new Rejected("Unexpected archive manifest for " + name + " (cookie " + cookie + ")");
                }
                if (xml.getDepth() != 2 || !"application".equals(xml.getName())) continue;
                for (int i = 0; i < xml.getAttributeCount(); i++) {
                    if (xml.getAttributeNameResource(i) == android.R.attr.debuggable)
                        return debugValue(xml.getAttributeValue(i));
                }
                return false; // Manifest default when android:debuggable is absent.
            }
        }
        throw new Rejected();
    }

    static boolean debugValue(String value) throws Rejected {
        if ("true".equals(value)) return true;
        if ("false".equals(value)) return false;
        throw new Rejected();
    }

    static void install(Context c, File file, Release.Apk apk) throws Exception {
        Transfer.verify(file, apk);
        validate(c, file, apk);
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        params.setSize(apk.size);
        int id = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (FileInputStream in = new FileInputStream(file);
                 OutputStream out = session.openWrite("update.apk", 0, apk.size)) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
                session.fsync(out);
            }
            Intent result = new Intent(c, InstallResult.class);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            session.commit(PendingIntent.getBroadcast(c, id, result, flags).getIntentSender());
            committed = true;
        } finally {
            if (!committed) installer.abandonSession(id);
        }
    }
}
