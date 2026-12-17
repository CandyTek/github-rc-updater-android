# RC Updater Android 开发约定

## 边界

- `:updater` 位于 `updater/`，包名 `com.rc.updater`，最低 API 21、compileSdk 35。只用 Java 和 Android 系统控件。保持零第三方运行时依赖。JUnit 和 org.json 仅用于 JVM 测试。
- `:sample` 是可单独运行的使用示例，包名 `com.rc.updater.sample`。仓库路径、文件名前缀、版本标签和发布页回调由宿主提供。库不能依赖示例或糖果阅读的代码和资源。
- 所有用户可见文案同时维护 `values/strings.xml` 和 `values-zh/strings.xml`。使用新 API 时检查最低版本。
- 本仓库使用 Apache License 2.0（`Apache-2.0`）。保留根目录的 `LICENSE`、`NOTICE` 和原项目归属。检查 AAR 和示例 APK 的 `assets/rc-updater/` 中包含这两个文件。
- `Updater.init` 的六参数入口和 `Versions.newer` 还供糖果阅读调用。自定义版本表使用带 Map 的入口。改接口或资源时一并验证宿主和示例。

## 代码与行为

- `Updater` 在主线程维护检查状态。初始化零请求。启动检查、预发布和备用源三个选项默认关闭。不要改变设置键。自动检查按渠道记录成功时间，跳过标签只影响自动提示。
- `ReleaseVersion` 解析发布标签，`Versions` 还支持较宽松的脚本版本。`ReleaseSource` 实现渠道选择和备用清单，`UpdateHttp` 处理 HTTPS、重定向及限流。不要在库中嵌入凭据或使用宿主浏览器的 Cookie。
- `Catalog` 和 `Release` 限定候选包，匹配仓库、标签、精确文件名、大小和 SHA-256。优先按设备 ABI 顺序选择同功能版本，最后使用通用包。切换版本需要用户明确选择。
- `UpdateActivity` 管理用户交互，`UpdateService` 只在用户确认后开始前台下载。`Transfer` 只续传同摘要文件，服务端忽略 Range 时从头写。`ApkInstaller` 在交给系统前重新校验摘要、应用 ID、签名、调试标记、功能、架构和版本。保留系统确认和 `InstallResult` 回调。
- 更新协议有变化时，同步修改英文 `README.md`、中文 `README_zh.md`、示例 Manifest 和 `tools/prepare-release.ps1`，还要检查宿主自己的发布工具。保留两份 README 顶部的语言导航。

## 构建与测试

在本仓库根目录配置 SDK。使用 JDK 17 或 21，Gradle 8.9，AGP 8.7.3。Windows 使用 `.\gradlew.bat`。

```sh
./gradlew :updater:testDebugUnitTest :updater:lintDebug :sample:lintDebug
./gradlew :sample:assembleDebug :sample:assembleRelease :updater:assembleRelease
```

测试使用模拟响应。修改选包、渠道、校验或续传逻辑时，在 `updater/src/test` 添加成功与拒绝用例。安装示例时先确认专用设备，始终为 adb 指定 `-s`。检查开关初始状态与重启后的保存、手动检查和错误提示。不要清除私人设备的数据。

## 与 CandyReader 联调

1. 在糖果阅读根目录运行 `git submodule update --init --recursive`，或首次克隆时加 `--recurse-submodules`。已有未提交的子模块改动时先保护现场。
2. 糖果阅读直接编译 `github-rc-updater-android/updater`。修改这里的代码后，在宿主运行 `.\gradlew.bat :updater:testDebugUnitTest :app:assembleDebug`。示例可以在子模块根目录独立打开。两边共享同一份源码。
3. 宿主的 `app/src/androidTest/java/com/rc/updater/UpdateScreenTest.java` 验证设置、跳过、切换和包校验。按宿主的 `AGENTS.md` 在专用设备运行 `sh tools/devtest.sh com.rc.updater.UpdateScreenTest`。该脚本会清空测试设备上的糖果阅读数据。
4. 子模块可能处于 detached HEAD。编辑前确认分支和锁定的提交。得到提交授权后，先提交并推送子仓库，再在宿主暂存 `github-rc-updater-android` 更新指针。不要把子模块里的源码再次复制进宿主。

## 发布

仅在用户明确要求时推送或发布。维护示例的 `versionName` 和递增的 `versionCode`，使用示例专用证书。密钥、口令、机器配置、测试数据和构建输出均留在 Git 外。按 README 生成附件，核对证书指纹和四个文件的摘要，在草稿中验证后发布。糖果阅读的 APK 和更新清单从糖果阅读仓库单独发布。
