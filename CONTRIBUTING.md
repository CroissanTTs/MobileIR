# 参与贡献

欢迎改进CB360适配、图像、兼容性、测试和文档。先读[README](README.md)、[构建指南](docs/BUILDING.md)、[第三方说明](docs/THIRD_PARTY.md)。

## 流程

1. 使用Issue模板说明问题和复现；大改动先讨论场景与验证。
2. Fork后创建独立分支，保持范围清楚。
3. 修改代码/文档，执行对应检查。
4. PR说明实际行为、原因、命令及实机限制。

公共检查不需要原厂输入：

```bash
python3 -m unittest discover -s scripts/tests -v
python3 scripts/export_source.py --check
bash android/gradlew --no-daemon -p android/core test
```

Android改动使用合法本地输入后补充 `:app:testDebugUnitTest :app:assembleDebug :app:lintDebug`。USB、Camera2、旋转和测温需实机核对，未验证部分明确说明。Windows见构建指南。

## 编码与回归

- Java17、UTF-8、LF，遵循模块风格和editorconfig，避免顺带大规模格式化。
- JNI类名、方法签名和native读取的字段是ABI，改名或混淆需证据与回归。
- 图像增强不改变原始温度，RGB不测温，坐标/镜像对应同一物理位置。
- 无效测量、越界和参考失效不能伪造读数，平滑不等于精度。
- 新增资源独立测试时更新core选择；新增文件类型需审查允许清单。
- 捕获测试源码可保留，未许可/未脱敏数据不能提交；缺失与损坏需区分。

## 许可与隐私

贡献表示有权按MIT提交自己的代码/文档；第三方保留原协议、来源/版本，不能默认为MIT。当前无需额外CLA。

不提交原厂APK/native/色板、反编译、私钥、完整诊断、未授权照片、本机路径或父目录其他项目。日志也需检查，ignore不能代替审查。

发行见[发布指南](docs/RELEASING.md)，漏洞见[SECURITY](SECURITY.md)。维护者可要求实际风险对应的证据，不以测试数量替代行为验证。
