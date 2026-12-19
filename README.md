**English** | [简体中文](./README_zh.md)

# RC Updater for Android

RC Updater checks GitHub Releases for updates, selects a compatible APK, supports resumable downloads, and hands installation over to Android. It uses Java and native Android views, runs on Android 5.0 (API 21) and later, and has no third-party runtime dependencies.

[Download the AAR](https://github.com/CandyTek/github-rc-updater-android/releases/download/v1.0.1/rc-updater-1.0.1.aar) · [Install the sample APK](https://github.com/CandyTek/github-rc-updater-android/releases/latest/download/rcupdater.apk) · [Releases and checksums](https://github.com/CandyTek/github-rc-updater-android/releases/latest)

For Android 5.x, use the current source. The v1.0.1 binaries require API 23 or later.

The current source is available under the [Apache License 2.0](LICENSE). To use an AAR under this license, build it from source as described below. The v1.0.1 download above is covered by the [license at that tag](https://github.com/CandyTek/github-rc-updater-android/blob/v1.0.1/LICENSE).

<img src="docs/sample.png" width="260" align="right" alt="RC Updater sample showing the Check for updates button and three switches, all off by default">

## Run the sample

Open the repository root in Android Studio and run the `sample` module. To build from the command line, use JDK 17 or 21, Android SDK 35, and the included Gradle Wrapper. Set `ANDROID_HOME` or specify `sdk.dir` in your local `local.properties` file.

```sh
git clone https://github.com/CandyTek/github-rc-updater-android.git
cd github-rc-updater-android
./gradlew :sample:assembleDebug :updater:testDebugUnitTest :updater:assembleRelease
```

On Windows, use `.\gradlew.bat`. The debug APK is in `sample/build/outputs/apk/debug/sample-debug.apk` and the library is in `updater/build/outputs/aar/updater-release.aar`.

The [sample app](sample/src/main/java/com/rc/updater/sample/) checks this repository for `rcupdater.apk`. It makes no network requests on first launch. Tap **Check for updates** to see the result or **Switch edition** to see other available packages. The sample currently ships in a single universal edition, so there are no alternatives when you have the latest version installed.

Debug and release builds use different signing keys. To test an in-place upgrade, use two release builds signed with the same key.

<br clear="right">

## Integrate RC Updater into your app

### 1. Add the library

To develop your app and the library together, add this repository as a Git submodule, as [Candy Reader](https://github.com/CandyTek/CandyReader) does. Run the following command from the root of your app repository.

```sh
git submodule add -b main https://github.com/CandyTek/github-rc-updater-android.git github-rc-updater-android
```

Declare the `com.android.library` plugin in the root project using the same version as the application plugin. Add the following lines to `settings.gradle`.

```groovy
include ':updater'
project(':updater').projectDir = file('github-rc-updater-android/updater')
```

Add `implementation project(':updater')` to the `dependencies` block in your app module’s `build.gradle`.

If you prefer the prebuilt library, place the downloaded AAR in `app/libs` and use `implementation files('libs/rc-updater-1.0.1.aar')`. Choose only one integration method.

### 2. Declare the APK edition and architecture

Add the edition and architecture to the `<application>` element in your app manifest. Each build variant must declare values that match its APK filename. RC Updater verifies both values before installation.

```xml
<meta-data android:name="com.rc.updater.edition" android:value="lite" />
<meta-data android:name="com.rc.updater.abi" android:value="universal" />
```

The [library manifest](updater/src/main/AndroidManifest.xml) adds the permissions for network access, foreground downloads, notifications, and package installation. It also registers the internal activity, service, and broadcast receiver.

Your app can request notification permission as needed. Users can return to an active download through **Check for updates** even when notifications are disabled. Android may ask users to allow your app to install apps from unknown sources.

### 3. Initialize the library and check for updates

Call `Updater.init` once in `Application.onCreate()`. Supply your own repository, filename prefix, installed edition, version, and string resources. The example uses `BuildConfig.VERSION_NAME` from the application module, which requires `buildFeatures { buildConfig true }`.

```java
Map<String, Integer> editions = new LinkedHashMap<>();
editions.put("lite", R.string.standard);
editions.put("pro", R.string.professional);
Updater.init(this, "owner/project", "myapp", "lite", BuildConfig.VERSION_NAME,
        (context, url) -> context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)), editions);
```

Include the installed edition and all editions users can switch to in `editions`. The map’s iteration order determines the display order. Each value is a string resource ID. Use `0` to display the edition ID itself.

Edition IDs must start with a lowercase English letter. Use lowercase letters and digits, with underscores between segments. Architecture names are reserved and cannot be used as suffixes. The six-argument version of `init` retains Candy Reader’s original edition list. See [SampleApp.java](sample/src/main/java/com/rc/updater/sample/SampleApp.java) for a complete example.

Call these methods on the main thread from an activity.

| Method | When to use it |
|---|---|
| `Updater.installed(this)` | Display the installed edition and version number. |
| `Updater.check(this)` | Check for updates on request or reopen an active download. |
| `Updater.choose(this)` | Let users select another edition. They must confirm before the download starts. |
| `Updater.auto(this)` | Check on launch. The method returns immediately if automatic checks are off. |

[MainActivity.java](sample/src/main/java/com/rc/updater/sample/MainActivity.java) stores three boolean preferences using `PreferenceManager.getDefaultSharedPreferences`. All three default to `false`.

| Key | Behavior when enabled |
|---|---|
| `app_update` | Enables launch checks. Skipping a tag suppresses only automatic prompts for that tag. “Don't remind me again” disables launch checks. |
| `app_update_weekly` | With launch checks enabled, wait seven days instead of the default 24 hours after a successful check on that channel. |
| `app_update_preview` | Selects the highest version among stable releases and pre-releases in the 20 most recent releases. |
| `app_update_fallback` | Tries `updates.json` from the latest stable release if the API fails or rate-limits the request. |

Hosts can read `Updater.frequency()` and call `Updater.setFrequency(Updater.Frequency.WEEKLY)`. Available values are `DAILY`, `WEEKLY` and `NEVER`. Manual checks ignore the interval and skipped tag.

## Publish APKs that RC Updater can recognize

Use a public repository. Tag stable releases with versions such as `v1.0.1` and pre-releases with versions such as `v1.1.0-beta.2`. Match `versionName` to the tag and increase `versionCode` for each release. All editions in one release must share the same package name, signing certificate, version name, and version code.

| Edition | Architecture | Asset name with the prefix `myapp` |
|---|---|---|
| `lite` | `universal` | `myapp.apk` |
| `lite` | `arm64` | `myapp_arm64.apk` |
| `pro` | `universal` | `myapp_pro.apk` |
| `pro` | `x86_64` | `myapp_pro_x86_64.apk` |

- Omit the `lite` and `universal` suffixes. Supported architecture suffixes are `arm64`, `arm32`, `x86`, and `x86_64`. RC Updater follows the device’s ABI preference order, then looks for a universal APK of the same edition.
- Stable update checks use `releases/latest`. RC Updater ignores drafts, mismatched or duplicate filenames, and assets without a valid size or SHA-256 digest. Each download URL must point to the configured repository and release tag.
- Users can pause and resume downloads after confirming them. Before installation, RC Updater rechecks the digest, package name, signing certificate, debug flag, version, edition, and architecture. Android asks the user for final confirmation.
- The optional fallback index uses the GitHub Release fields `tag_name`, `prerelease`, and `assets`. See this repository’s [updates.json](https://github.com/CandyTek/github-rc-updater-android/releases/latest/download/updates.json). The index accepts a single object or an array containing stable releases and pre-releases. RC Updater reads it only when the fallback option is enabled.

## Maintain and publish the sample

On Windows, build the release artifacts, then sign the sample with the [release script](tools/prepare-release.ps1). Pass the path to your local Android SDK Build Tools directory and the sample’s dedicated keystore. The script can prompt for the password or read it from the `RC_UPDATER_STORE_PASSWORD` environment variable.

```powershell
.\gradlew.bat :updater:testDebugUnitTest :updater:lintDebug :sample:lintDebug :updater:assembleRelease :sample:assembleRelease
.\tools\prepare-release.ps1 -Version 1.0.1 -BuildTools "$env:ANDROID_HOME\build-tools\34.0.0" -KeyStore "$HOME\.android\rc-updater-sample\sample.p12"
```

For a new version, pass options such as `"-PsampleVersion=1.0.2" "-PsampleVersionCode=10002"` to Gradle and update the script’s `-Version` argument accordingly.

The script only prepares local files. Verify the signing certificate fingerprint, then attach the AAR, `rcupdater.apk`, `updates.json`, and `SHA256SUMS` from the output directory (`build/dist/v1.0.1/` in this example) to the GitHub release with the matching tag.

## Origin and license

The library, sample app, and release tools are available under the [Apache License 2.0](LICENSE) (`Apache-2.0`). See [NOTICE](NOTICE) for copyright and attribution. AARs and sample APKs built from the current source include both files under `assets/rc-updater/`.

RC Updater began as [Candy Reader’s update module](https://github.com/CandyTek/CandyReader/tree/8acc73c/updater). For earlier releases, see the license at the corresponding tag. See [AGENTS.md](AGENTS.md) for development guidelines and instructions for working on both projects together.
