# NotyIsFolded

简体中文 · [English](README.en.md)

NotyIsFolded 是 HyperOS 的 LSPosed 模块。你可以按应用和通知类别，把通知折叠到「更多通知」或移回主列表。通知原有的重要程度保持不变。

本项目由人工智能生成。

## 安装和使用

需要 Android 14 或更高版本、带「更多通知」的 HyperOS，以及支持 libxposed API 102 的 LSPosed。HyperOS 4 已实机验证，HyperOS 1–3 为实验性支持。

1. 安装 [Releases](https://github.com/Gitucc/NotyIsFolded/releases) 中的 APK。
2. 在 LSPosed 启用模块，把「系统界面」（`com.android.systemui`）加入作用域，然后重启系统界面一次。
3. 打开应用，选中应用和通知类别，再选择「折叠」「取消折叠」或「跟随系统」。

保存规则即生效。要恢复所有通知的系统行为，可以在设置中重置规则，也可以移除作用域后重启系统界面。

设置里的「全部折叠」适用于重要程度为 1 的通知类别。筛选和最近通知时间排序使用模块观察到的类别和时间，打开对应页面时读取这些记录并保存在本机。

## 构建

使用 JDK 21 或更高版本和 Android SDK 37。运行 `./gradlew :app:assembleDebug`，Windows 上运行 `gradlew.bat :app:assembleDebug`。

APK 路径为 `app/build/outputs/apk/debug/app-debug.apk`。

GitHub Actions 会在推送到 `main` 或提交面向 `main` 的 PR 时构建 Debug 和 Release APK，并运行 Android Lint。Debug APK 和 Lint 报告可在运行记录的 Artifacts 中下载。

## 反馈问题

请到 [GitHub Issues](https://github.com/Gitucc/NotyIsFolded/issues) 提交问题或功能建议。

反馈故障时，请写明设备型号、Android 和 HyperOS 版本，以及 LSPosed 和 NotyIsFolded 版本。说明复现步骤、预期结果和实际结果。

可以附上相关截图或 LSPosed 日志片段。上传前请遮盖通知内容、账号等个人信息。

提交功能建议时，请说明使用场景和希望实现的行为。

## 许可证

Copyright (C) 2026 Gitucc

本项目的原创代码和资源采用 [GPL-3.0-or-later](LICENSE)，即 GNU GPL 第 3 版或任何后续版本。第三方组件见[许可声明](THIRD_PARTY_NOTICES.md)。

发布 APK 时，在同一 Release 提供该版本的完整对应源码和构建文件，并保留许可证及第三方声明。
