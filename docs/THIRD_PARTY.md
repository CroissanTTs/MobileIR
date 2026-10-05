# 第三方组件

当前项目自有代码按 MIT（自 0.4.0 起）。第三方工具按其许可使用，根 MIT 不重新授权第三方作品。

| 组件 | 用途 | 许可 / 来源 | 是否进入 APK |
| --- | --- | --- | --- |
| Gradle Wrapper / Gradle 8.13 | 下载固定发行包与构建 | [Apache-2.0](https://github.com/gradle/gradle/blob/v8.13.0/LICENSE)；本库保留文本 | 否 |
| Android Gradle Plugin 8.13.2 | Android 构建 | [Android 构建源码](https://android.googlesource.com/platform/tools/base/)及各组件声明 | 否 |
| JUnit 4.13.2 | JVM 单元测试 | [EPL-1.0](https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt) | 否 |
| Android SDK / 平台 API | 编译与系统服务 | [Android SDK 条款](https://developer.android.com/studio/terms)，平台组件各自许可 | 由手机系统提供 |

当前应用未声明第三方运行时库依赖。独立算法和色板为项目自有 Java 实现，没有自带 `.so`；RGB 使用 Camera2，PNG 保存使用 Android Bitmap API。

## 旧版原厂依赖

0.3.x 曾使用 NativeCore 及其 FFmpeg/x264 链接依赖、原厂色板。它们在 0.4.0 正式构建中已移除，原厂导入脚本和桥接留在本地忽略备份，不能作为 MIT 内容公开分发。

FFmpeg 本身开源，但旧版所含厂商构建的源码提供、组合许可及 NativeCore 授权未解决；本次通过替换算法移除这些组件，没有替它们重新授权。当前版本不需要厂商授权来分发那些已经不再包含的二进制。

## 研究参考

[100apps/cb360-pc-thermal](https://github.com/100apps/cb360-pc-thermal) 采用 GPL-3.0-only。其代码不进入当前应用或公开源码。研发参考和自有温度核心的历史授权见 [PROVENANCE](PROVENANCE.md)。

私有 USB 捕获和标定只供本地验证，不是公共测试依赖。分享日志前应脱敏，并确认有权分享。
