# NotyIsFolded

简体中文 · [English](README.en.md)

NotyIsFolded 是面向 HyperOS 的 LSPosed 模块，用于按应用和通知类别（`NotificationChannel`）配置折叠规则，将通知折叠至「更多通知」或在通知列表中正常显示。模块不修改通知原有的重要程度。

本项目由人工智能生成。

## 安装和使用

环境要求：Android 14 或更高版本、具备「更多通知」折叠功能的 HyperOS，以及支持 libxposed API 102 的 LSPosed。HyperOS 4 已实机验证，HyperOS 1–3 为实验性支持。

1. 安装 [Releases](https://github.com/Gitucc/NotyIsFolded/releases) 中的 APK。
2. 在 LSPosed 中启用模块，将「系统界面」（`com.android.systemui`）纳入作用域，并重启一次系统界面。
3. 打开 NotyIsFolded，选择目标应用及通知类别，将规则设为「折叠」「取消折叠」或「跟随系统」。

规则保存后即时生效。如需恢复所有通知的系统默认行为，可在设置中重置通知规则，或将「系统界面」移出作用域并重启系统界面。

功能说明：

- 设置中的「全部折叠」作用于重要程度为 1（`IMPORTANCE_MIN`）的通知类别。
- 筛选与「最近通知时间」排序基于模块运行期间记录的通知类别与发送时间，打开对应页面时同步并保存在本机。
- 设置支持通知规则与配置的备份还原，以及从启动器隐藏应用图标（隐藏后仍可在 LSPosed 中打开）。

## 构建

需要 JDK 21 或更高版本和 Android SDK 37.2。在项目根目录运行 `./gradlew :app:assembleDebug`（Windows 上运行 `gradlew.bat :app:assembleDebug`）。

构建产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

推送到 `main` 或提交面向 `main` 的 PR 时，GitHub Actions 会构建 Debug 与 Release APK 并运行 Android Lint。Debug APK 与 Lint 报告可在对应运行记录的 Artifacts 中下载。

## 反馈问题

请通过 [GitHub Issues](https://github.com/Gitucc/NotyIsFolded/issues) 提交缺陷报告或功能建议。

提交缺陷报告时，请提供设备型号、Android 与 HyperOS 版本、LSPosed 与 NotyIsFolded 版本，并说明复现步骤、预期结果与实际结果。

可附带相关截图或 LSPosed 日志片段。上传前请遮盖通知内容、账号等个人信息。

提交功能建议时，请说明使用场景和预期行为。

## 许可证

Copyright (C) 2026 Gitucc

本项目的原创代码和资源采用 [GPL-3.0-or-later](LICENSE)，即 GNU GPL 第 3 版或任何后续版本。第三方组件见[许可声明](THIRD_PARTY_NOTICES.md)。

发布 APK 时，在同一 Release 提供该版本的完整对应源码和构建文件，并保留许可证及第三方声明。
