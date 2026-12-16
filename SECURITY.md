# 安全报告

当前 Mobile IR 0.4.1 为正式稳定发布、精度待验证的 CB360 适配版本。发行 APK 沿用维护者已验证的 Debug 构建和原签名，保留可调试标记；具体分发方式见[发布指南](docs/RELEASING.md)。优先处理当前源码版本，未为旧版承诺长期维护或响应时限。MIT 不授予原厂依赖支持或再分发权。

## 私下报告

项目仓库为 [CroissanTTs/MobileIR](https://github.com/CroissanTTs/MobileIR)。仓库开启 GitHub Private Vulnerability Reporting 后使用 **Security → Report a vulnerability**，本文不列虚构邮箱。

若未开启，在普通Issue请求私密渠道，**不要公开细节、利用代码、密钥、个人图像或原始诊断**，获得渠道后私下报告。普通崩溃/兼容性问题使用脱敏bug模板。

报告包含受影响版本/提交、手机/Android、输入前提、复现、影响、最小脱敏样例与修复建议。不要测试他人设备或账号。

## 范围

关注 USB 解析、独立算法的输入边界、异常帧、权限生命周期、文件保存、发布工具误包含私有资料。皮肤估算不能诊断，精度问题用可靠工具验证。

当前正式构建不含原厂 native。报告算法、协议与供应链问题时请注明版本；旧版私有备份不属于当前 MIT 发布范围。
