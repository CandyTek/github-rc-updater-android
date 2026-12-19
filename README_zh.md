[English](./README.md) | **简体中文**

# RC Updater for Android

从 GitHub Releases 为 Android 应用检查更新、选择 APK、断点续传并交给系统安装。使用 Java 和 Android 原生控件，最低支持 Android 5.0（API 21），没有第三方运行时依赖。

[下载 AAR](https://github.com/CandyTek/github-rc-updater-android/releases/download/v1.0.1/rc-updater-1.0.1.aar) · [安装示例 APK](https://github.com/CandyTek/github-rc-updater-android/releases/latest/download/rcupdater.apk) · [版本和校验文件](https://github.com/CandyTek/github-rc-updater-android/releases/latest)

如需兼容 Android 5.x，请使用当前源码。v1.0.1 的二进制附件仍需 API 23 或更高版本。

当前源码采用 [Apache License 2.0](LICENSE)。如需使用该许可的 AAR，请按下方步骤从源码构建。上面的 v1.0.1 附件对应[该标签的许可](https://github.com/CandyTek/github-rc-updater-android/blob/v1.0.1/LICENSE)。

<img src="docs/sample.png" width="260" align="right" alt="RC 更新示例的检查按钮和三个默认关闭的开关">

## 运行示例

用 Android Studio 打开仓库根目录，选择 `sample` 运行。命令行需要 JDK 17 或 21、Android SDK 35 和项目自带的 Gradle Wrapper。配置 `ANDROID_HOME` 或在本地 `local.properties` 中设置 `sdk.dir`。

```sh
git clone https://github.com/CandyTek/github-rc-updater-android.git
cd github-rc-updater-android
./gradlew :sample:assembleDebug :updater:testDebugUnitTest :updater:assembleRelease
```

Windows 使用 `.\gradlew.bat`。调试包位于 `sample/build/outputs/apk/debug/sample-debug.apk`，库位于 `updater/build/outputs/aar/updater-release.aar`。

[示例应用](sample/src/main/java/com/rc/updater/sample/) 检查本仓库的 `rcupdater.apk`。首次启动不会联网。点“检查更新”可查看结果，点“切换版本”可查看其他可选包。当前只提供通用版，因此同版本下会提示没有其他版本。调试包和发布包签名不同，测试覆盖安装时需用同一把密钥签署的两个发布包。

<br clear="right">

## 接入自己的应用

### 1. 引入模块

需要同时修改宿主和更新库时，可以像 [糖果阅读](https://github.com/CandyTek/CandyReader) 一样把本仓库作为 Git 子模块。在宿主仓库根目录运行以下命令。

```sh
git submodule add -b main https://github.com/CandyTek/github-rc-updater-android.git github-rc-updater-android
```

在根项目声明 `com.android.library` 插件，版本和应用插件一致。在 `settings.gradle` 中添加以下配置。

```groovy
include ':updater'
project(':updater').projectDir = file('github-rc-updater-android/updater')
```

在宿主应用的 `build.gradle` 中加入 `implementation project(':updater')`。如果只想使用发行包，也可把下载的 AAR 放到 `app/libs`，改用 `implementation files('libs/rc-updater-1.0.1.aar')`。两种方式选其一。

### 2. 标记要安装的包

在宿主的 `<application>` 内声明功能版本和架构。每个构建变体都要写入与文件名一致的值，安装前会校验这两项。

```xml
<meta-data android:name="com.rc.updater.edition" android:value="lite" />
<meta-data android:name="com.rc.updater.abi" android:value="universal" />
```

库的 [Manifest](updater/src/main/AndroidManifest.xml) 合并网络、前台下载、通知和安装权限，以及内部 Activity、Service 和接收器。宿主按需申请通知权限。即使没有通知权限，仍可通过“检查更新”回到下载任务。系统可能要求用户允许该应用安装未知来源的应用。

### 3. 初始化并检查

在 `Application.onCreate()` 调用一次。将仓库、文件前缀、版本号和字符串资源换成自己的值。示例使用应用模块的 `BuildConfig.VERSION_NAME`，需开启 `buildFeatures { buildConfig true }`。

```java
Map<String, Integer> editions = new LinkedHashMap<>();
editions.put("lite", R.string.standard);
editions.put("pro", R.string.professional);
Updater.init(this, "owner/project", "myapp", "lite", BuildConfig.VERSION_NAME,
        (context, url) -> context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)), editions);
```

`editions` 包含当前版本和允许切换的版本，顺序决定列表顺序。值为字符串资源 ID，填 `0` 会显示标识本身。标识以小写英文字母开头，用小写字母、数字和下划线分段，末段不能占用架构名。六参数 `init` 兼容糖果阅读原有版本表。完整示例见 [SampleApp.java](sample/src/main/java/com/rc/updater/sample/SampleApp.java)。

在 Activity 主线程调用下列方法。

| 方法 | 时机 |
|---|---|
| `Updater.installed(this)` | 显示当前功能版本与版本号 |
| `Updater.check(this)` | 用户点检查更新，也可回到当前下载任务 |
| `Updater.choose(this)` | 用户主动切换功能版本，下载前再次确认 |
| `Updater.auto(this)` | 应用启动时调用。开关关闭时直接返回 |

[MainActivity.java](sample/src/main/java/com/rc/updater/sample/MainActivity.java) 用 `PreferenceManager.getDefaultSharedPreferences` 保存三个布尔开关，默认均为 `false`。

| 键 | 开启后的行为 |
|---|---|
| `app_update` | 启动时检查，默认关闭。跳过的标签只影响自动提示，“不再提示”会关闭启动检查 |
| `app_update_weekly` | 启用启动检查后，同一渠道成功检查的间隔为 24 小时，设为 `true` 则为 7 天 |
| `app_update_preview` | 从最近 20 条发布记录中选择版本号最高的正式版或预发布版 |
| `app_update_fallback` | API 出错或限流时尝试最新正式版附件 `updates.json` |

宿主可以通过 `Updater.frequency()` 读取频次，调用 `Updater.setFrequency(Updater.Frequency.WEEKLY)` 修改频次。可选值为 `DAILY`、`WEEKLY` 和 `NEVER`。手动检查不受间隔和跳过标签限制。

## 发布能被识别的 APK

使用公开仓库。正式版标签如 `v1.0.1`，预发布版如 `v1.1.0-beta.2`。`versionName` 与标签对应，每次发布递增 `versionCode`，同一次发布的各功能版本共用包名、签名、版本名和版本码。

| 功能版本 | 架构 | 文件前缀为 `myapp` 时的附件名 |
|---|---|---|
| `lite` | `universal` | `myapp.apk` |
| `lite` | `arm64` | `myapp_arm64.apk` |
| `pro` | `universal` | `myapp_pro.apk` |
| `pro` | `x86_64` | `myapp_pro_x86_64.apk` |

- `lite` 和 `universal` 省略后缀。架构支持 `arm64`、`arm32`、`x86`、`x86_64`。先按设备 ABI 顺序匹配，再找同功能的通用包。
- 正式版检查读取 `releases/latest`。草稿、命名不匹配、重复文件、无有效大小或 SHA-256 的附件都不会成为安装候选项。附件地址必须指向指定仓库和标签。
- 用户确认下载后可暂停或续传。安装前再次校验文件摘要、包名、签名、调试标记、版本、功能版本和架构，最后由用户在系统界面确认。
- 备用清单沿用 GitHub Release 的 `tag_name`、`prerelease` 和 `assets` 字段，可参考本仓库的 [updates.json](https://github.com/CandyTek/github-rc-updater-android/releases/latest/download/updates.json)。支持单个对象或包含正式版和预发布版的数组。只在启用备用源后使用。

## 维护与发布本示例

在 Windows 上先构建，再用 [发版脚本](tools/prepare-release.ps1) 签署示例。传入本机 Build Tools 目录和示例专用密钥库。脚本可交互读取口令，也可读取进程环境变量 `RC_UPDATER_STORE_PASSWORD`。

```powershell
.\gradlew.bat :updater:testDebugUnitTest :updater:lintDebug :sample:lintDebug :updater:assembleRelease :sample:assembleRelease
.\tools\prepare-release.ps1 -Version 1.0.1 -BuildTools "$env:ANDROID_HOME\build-tools\34.0.0" -KeyStore "$HOME\.android\rc-updater-sample\sample.p12"
```

新版本可在构建时指定 `"-PsampleVersion=1.0.2" "-PsampleVersionCode=10002"`，并相应调整 `-Version`。核对证书指纹后，把 `build/dist/v1.0.1/` 中的 AAR、`rcupdater.apk`、`updates.json` 和 `SHA256SUMS` 附到同名标签的 GitHub Release。脚本只生成本地文件。

## 来源与许可

本仓库的更新库、示例应用和发布工具采用 [Apache License 2.0](LICENSE)（`Apache-2.0`）。版权及来源见 [NOTICE](NOTICE)。从当前源码构建的 AAR 和示例 APK 在 `assets/rc-updater/` 下附带这两个文件。

本库源自 [CandyReader 的更新模块](https://github.com/CandyTek/CandyReader/tree/8acc73c/updater)。历史版本的许可见各自标签。开发约定和联调步骤见 [AGENTS.md](AGENTS.md)。
