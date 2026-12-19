# 高级重启 / Deep Reboot

![Deep Reboot icon](docs/icon.png)

一个 Material 3 风格的 Android 重启工具，支持 **Root** 和 **Shizuku** 两种授权方式。

| 项目 | 内容 |
| --- | --- |
| 中文名 | 高级重启 |
| 英文名 | Deep Reboot |
| 包名 | `com.hellowin10.deepreboot` |
| 当前版本 | 1.0（versionCode 9） |
| 最低系统 | Android 7.0（API 24） |
| 目标 SDK | 34 |
| 界面 | Google Material 3 |
| GitHub | <https://github.com/HelloWin10-19045/DeepReboot> |

## 功能

- 六个重启选项：
  1. 重启系统 `reboot`
  2. 重启到 Recovery `reboot recovery`
  3. 重启到 Fastbootd `reboot fastboot`（不支持时置灰禁用）
  4. 重启到 Bootloader `reboot bootloader`（副标题：进入 Bootloader (Fastboot) 模式）
  5. 重启到 EDL (9008) `reboot edl`
  6. 关闭系统 `reboot -p`
- 每个选项都有独立图标和说明，主菜单按钮统一跟随主题色。
- 所有重启操作使用 Material 3 底部确认面板，必须把滑块滑到最右端并松开才会执行。
- 右上角设置：
  - 支持动态取色的设备：动态取色开关只有开 / 关两种状态，下方文字为“使用壁纸颜色”。
  - 不支持动态取色的设备（含 Android 11 及以下）：不显示动态取色卡片，固定使用蓝色主题。
- 设置页顶部“主题”分组提供 **深浅色**：系统 / 浅色 / 深色；使用居中的 Material 3 单选对话框，横屏和大屏不会贴在屏幕底部。
- 设置页显示完整当前版本号（例如 **DeepReboot 1.0**）和 GitHub 开源地址；点击地址会用默认浏览器打开仓库。
- 重启确认提示全局只保留一个；多指同时点击不同重启项时，旧提示会被关闭，不会出现两个确认弹窗。
- 无 Root 诊断、无传统 AlertDialog、无底部说明文字。

## 自动授权

打开软件后自动按 **Root → Shizuku** 顺序尝试授权：

1. 先请求 Root（`su -c id`）。
2. Root 流程结束后，继续检查/请求 Shizuku。
3. 至少拿到一种权限即可正常使用，两种权限可以同时存在。
4. 两种都失败时：
   - 顶部显示“授权失败”；
   - 显示 Material 3 Snackbar 提示；
   - 可点击“前往授权”手动选择 Root 或 Shizuku。

执行重启命令时优先使用 Root；Root 不可用时自动改用已授权的 Shizuku。两者都授权时，Root 失败会回退到 Shizuku。

自动授权有一次性的保护逻辑，旋转屏幕不会重复弹出授权框；Root / Shizuku 流程都有超时和重试上限。

## 主题

- 使用 `Theme.Material3.DayNight.NoActionBar`。
- `ThemeManager` 在 Activity 的 `super.onCreate()` 之前应用主题。
- API 31+ 且动态取色开启：`DynamicColors.applyToActivityIfAvailable()`。
- 关闭动态取色或 API < 31：使用基础蓝色主题。
- 主题只保留动态取色和基础蓝色两种状态，不再提供自定义主题色。
- 设置保存在 `SharedPreferences`（`deep_reboot_prefs`）。

## Fastbootd 检测

`DeviceSupport` 读取以下属性/文件，任一满足则启用 Fastbootd 选项：

- `ro.boot.dynamic_partitions=true`
- `ro.fastbootd.available=true`
- `ro.fastbootd.support=true`
- `ro.fastbootd=true`
- `/system/bin/fastbootd` 存在

检测在后台线程执行；不支持时选项置灰并禁用点击。

## 构建

要求：

- JDK 17 或更高
- Android SDK Platform 34
- Android SDK Build-Tools 34.0.0
- Gradle 8.7（项目包含 Gradle Wrapper）

```bash
./gradlew assembleRelease
```

> 如果 Gradle Wrapper 下载较慢，可将 `gradle/wrapper/gradle-wrapper.properties` 的 `distributionUrl` 换成可访问的 Gradle 8.7 镜像。

Windows：

```bat
gradlew.bat assembleRelease
```

输出：

```text
app/build/outputs/apk/release/app-release.apk
```

首次构建前，复制 `local.properties.example` 为 `local.properties`：

```bash
cp local.properties.example local.properties
```

```properties
sdk.dir=/path/to/Android/Sdk
```

## 签名配置

仓库不包含签名密钥。复制示例文件并填写自己的 keystore：

```bash
cp keystore.properties.example keystore.properties
```

```properties
storeFile=keystore/release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

`keystore.properties` 和 `*.jks / *.keystore` 已加入 `.gitignore`，不要提交到 GitHub。

如果不存在 `keystore.properties`，`assembleRelease` 会回退到 debug 签名，仅适合本地测试，不能用于正式发布。

## 发布到 GitHub

推荐流程：

1. 在 GitHub 新建空仓库（例如 `DeepReboot`）。
2. 在 `source code` 目录初始化并推送源码：

```bash
git init
git add .
git commit -m "Deep Reboot 1.0"
git branch -M main
git remote add origin https://github.com/HelloWin10-19045/DeepReboot.git
git push -u origin main
```

3. 打开仓库的 **Releases → Draft a new release**。
4. Tag 填 `v1.0`，标题填 `Deep Reboot 1.0`。
5. 上传签名后的 `DeepReboot-1.0.apk` 作为 Release asset。
6. 不要直接提交 APK、keystore 或 `keystore.properties` 到源码仓库。

## 项目结构

```text
.
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/hellowin10/deepreboot/
│       └── res/
├── docs/icon.png
├── gradle/wrapper/
├── tools/make_icons.js
├── build.gradle
├── settings.gradle
├── gradle.properties
├── gradlew
├── gradlew.bat
├── local.properties.example
├── keystore.properties.example
├── CHANGELOG.md
└── README.md
```

## Root / Shizuku 说明

Android 应用不能直接把自己的进程提升为 root。应用通过 `su -c <命令>` 请求 Root 管理器（Magisk、KernelSU、APatch、SuperSU 等）授权，然后以 root 身份执行重启命令。

Shizuku 方案通过 `dev.rikka.shizuku:api` 和 `dev.rikka.shizuku:provider` 接入，Manifest 中注册了 `ShizukuProvider`，通过 Shizuku 服务执行 shell 命令。

如果系统不弹 Root 授权框，请检查：

- Root 管理器的超级用户访问是否开启；
- 本应用是否在 DenyList 中；
- Root 管理器里是否有旧的拒绝记录；
- 设备是否确实已经 Root。

如果 Shizuku 授权不可用，请检查：

- 是否已安装并启动 Shizuku；
- Shizuku 服务是否正在运行；
- 是否在 Shizuku 中拒绝过本应用。

## 安全提示

重启、Recovery、Fastbootd、Bootloader、EDL 和关机都属于高风险操作。请先保存数据，并确认自己了解设备进入对应模式后的恢复方式。

## 第三方组件

- [Shizuku API](https://github.com/RikkaApps/Shizuku-API)（MIT）
- [Material Components for Android](https://github.com/material-components/material-components-android)（Apache-2.0）
- AndroidX（Apache-2.0）

## 许可证

本仓库暂未附带开源许可证。发布前请根据你的需要添加 `LICENSE` 文件（例如 MIT 或 Apache-2.0）。
