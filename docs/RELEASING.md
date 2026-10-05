# 发布

## 公开源码

只使用正向允许清单导出，先运行检查，再选择尚不存在的输出目录：

```bash
python3 scripts/export_source.py --check
python3 scripts/export_source.py --output artifacts/MobileIR-source-0.4.1
```

脚本生成目录、ZIP、SHA-256 及逐文件 SOURCE_MANIFEST，拒绝符号链接、密钥和意外二进制。Gradle Wrapper JAR 按固定散列允许；已审核实机 JPEG 只按 `images` 中的明确路径、格式和 SHA-256 允许。修改或新增截图需同步审查并更新清单。备份、诊断、原厂 APK、捕获和分析资料不会导出。

若在当前目录建立 Git，提交前用相同检查验证索引。`.gitignore` 不会移除已经跟踪的文件；历史误提交须单独处理。

## 安装包

0.4.1 独立运行时不需要原厂内容，可由上述公开源码构建。发布前运行完整测试、lint，检查 APK 无 vendor 库/色板并核对签名、版本及真实设备恢复行为。没有参考工具验证时继续明确温度是表面估算，不能声明测温准确度或医疗用途。

正式签名由维护者提供。复制并参考 `config/release-signing.env.example`，配置全部四项：`CB360_KEYSTORE_FILE`、`CB360_KEY_ALIAS`、`CB360_KEYSTORE_PASSWORD`、`CB360_KEY_PASSWORD`。密钥与值不进入仓库。随后执行：

```bash
bash android/gradlew --no-daemon -p android :app:assembleRelease
```

本地无签名测试可使用 `-PunsignedRelease=true`；未签名 APK 不能安装。公开 Release 使用正式签名，记录 APK SHA-256，附源代码版本、构建说明、LICENSE 和 NOTICE。调试版用于本地验证，不作为稳定发行签名。

## 许可边界与备份

项目自有代码采用 MIT，第三方工具保持其许可。来源与历史 GPL 另授 MIT 的说明见 [PROVENANCE](PROVENANCE.md)。当前包不包含 NativeCore、FFmpeg、x264、原厂色板或 GPL 研究实现，因此旧版这些组件的分发问题不进入当前包。

`backup/vendor-0.3.14` 是忽略的本地备用，不属于公开版本。恢复时应在另一个本地目录解压并重新核对构建、许可及签名；不能直接把其中原厂库和历史 APK 作为 MIT Release 发布。公开分发旧版需另行满足其适用条件。

目标仓库为 [CroissanTTs/MobileIR](https://github.com/CroissanTTs/MobileIR)。源码仓库与 APK 发行分别管理；正式签名、Release 和应用商店上架按维护者发布流程进行。两张实机截图已审核纳入 `docs/screenshots/`。
