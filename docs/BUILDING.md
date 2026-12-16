# 构建与验证

0.4.1 使用独立算法；完整 Android APP 不再需要原厂 APK、JNI 库、原厂色板或 NDK。界面支持中文与 English，仓库根目录 README 默认中文，README.en.md 为英文。

## 环境

- JDK 17（`JAVA_HOME` 指向该 JDK）。
- Python 3.9+，仅标准库。
- Gradle Wrapper 8.13 / AGP 8.13.2，版本已固定。
- 完整 APP 需要 Android SDK Platform 36，minSdk 21 / targetSdk 35。

首次构建需要下载固定 Gradle 发行包和 Maven 依赖。Android Studio 打开 `android/`，Gradle JDK 使用 17。

## SDK 配置

复制 `config/local.properties.example` 为 `android/local.properties`，填写 `sdk.dir`，或设置 `ANDROID_HOME`。Windows SDK 路径使用正斜线。本机路径不提交。

## 公共检查

在仓库根目录运行：

```bash
python3 scripts/export_source.py --check
python3 -m unittest discover -s scripts/tests -v
bash android/gradlew --no-daemon -p android/core test
```

核心 JVM 项目复用生产算法源码，无 Android SDK、原厂文件、设备或密钥。其覆盖范围以 `android/core/build.gradle` 的清单为准，不代表 Camera2 / USB 硬件已经验证。报告位于 `android/core/build/reports/tests/test/`。

## 完整 Android 构建

```bash
bash scripts/build.sh
```

等效命令：

```bash
bash android/gradlew --no-daemon -p android :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Windows PowerShell 使用：

```powershell
python -m unittest discover -s scripts/tests -v
.\android\gradlew.bat --no-daemon -p android :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

产物：

| 产物 | 路径 |
| --- | --- |
| Debug APK | `android/app/build/outputs/apk/debug/app-debug.apk` |
| 按版本复制的本地包 | `artifacts/cb360-verification-<version>.apk` |
| 单元测试报告 | `android/app/build/reports/tests/testDebugUnitTest/` |
| Lint | `android/app/build/reports/lint-results-debug.html` |

Debug 使用本机调试签名，不保证与维护者已发布 APK 的签名或字节一致。当前 v0.4.1 稳定发行保留原 Debug 包；后续非 Debug 构建的签名配置及更新兼容性见 [发布指南](RELEASING.md)。

## 私有捕获测试

公开源码不含实机捕获。缺少 `src/test/resources/cb360-noh-an00/` 时跳过 `CapturedCalibrationTest`；缺少 `cb360-noh-an00-011/` 时跳过 `Cb360CalibrationTest`、`Cb360ParametersTest`及依赖该捕获的渲染用例，Gradle 会明确打印。其余合成数据测试照常执行。目录存在但不完整会失败，不作为缺失处理。

连接时读取设备标定并验证布局。当前独立核心只支持经验证的六组 FPA、两档距离、600 点布局，不能用未知设备数据强行获得温度。冻结帧重放只验证算法一致性，绝对精度需要同表面的可靠参考工具。

## 排错

| 问题 | 处理 |
| --- | --- |
| SDK location / missing Platform 36 | 检查 SDK 路径并安装 Platform 36 |
| Java toolchain 17 missing | 配置 JDK 17 |
| Release signing not configured | 配置全部四个签名变量，见发布指南 |
| Tracked paths outside public manifest | 检查 Git 索引是否混入备份或私有数据，不直接扩大清单 |
| 校正后无温度 | 检查诊断中的布局、曲线覆盖和参考状态；未知输入会明确限制读数 |
| JVM 检查通过但 USB / RGB 不可用 | 核对设备供电、USB 权限和手机 Camera2 能力，提供脱敏复现 |
