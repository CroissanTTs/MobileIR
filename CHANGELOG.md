# 版本记录

记录当前可审查实现，不为缺少记录的历史版本补造日期。

## 0.4.1 正式发布 — 2026-12-16

- 维护者确认当前版本的日常使用稳定，将既有 0.4.1 安装包作为首个正式稳定版发布，版本号和 versionCode 41 保持不变。
- 发布文件为 `MobileIR-0.4.1.apk`；沿用原 Debug 构建和签名，不重新编译或更换算法。稳定发布状态与 Gradle 构建类型分别记录。
- 中英文 README 补齐直接下载、安装、签名兼容更新、校验值及构建说明；GitHub Release 提供 APK、当前公开源码包和 SHA-256。
- 温度仍为表面估算，绝对精度尚未通过参考工具验证；原厂备份和私有诊断不进入此次分发。

English: Publishes the existing, maintainer-tested 0.4.1 APK as the first stable release, retaining its Debug build, signing certificate, algorithms, and versionCode 41. Adds bilingual download, installation, update and checksum guidance. Absolute temperature accuracy remains unverified.

## 0.4.1 — 2026-10-05

- 设置新增“语言 / Language”，支持中文与 English，保存语言选择；界面、状态提示、相机与对齐操作、可访问性及照片文案同步切换。
- 关于页面补充 CB360 专用定位、当前版本更新摘要与 CroissanTTs/MobileIR 仓库入口。
- README 默认中文，新增完整英文版和两张维护者提供的实机截图，完整说明现有功能、读数边界及准确度限制。
- 更新仓库配置和公开导出：截图按明确路径、JPEG 格式和 SHA-256 审核纳入，未审核素材继续排除。
- 保持单路自研核心算法，不提供原厂算法切换或双图对照。

English: Adds a persistent Chinese/English UI choice, updated CB360-specific About/repository information, complete bilingual READMEs, and approved real-device screenshots. The app continues to use only the independent core.

## 0.4.0 — 2026-10-05

- 默认替换为独立成像和温度算法，测点、周边、区域、人脸方框及全图颜色共用逐信号转换缓存。
- 去掉实时原厂对照入口；旧版保存的开关不会重新启用原厂路径。
- 完整构建移除 NativeCore、FFmpeg/x264、原厂 LUT 和导入任务，色板改为项目生成，无需原厂 APK。
- 原创温度核心追加 MIT 授权，历史 GPL 授权仍有效；补充来源与第三方说明。
- 0.3.14 原厂运行时、测试包及旧许可保留在本地忽略备份，不进入公开版本。
- 修复异常闭快门 B 被误记为有效参考导致自动重试延迟；保留 USB 完整收帧及校正恢复逻辑；相似读数不能替代参考工具的绝对精度验证。

## 历史 — 原厂版本开源准备

- 提供MIT LICENSE、完整README、贡献/安全/隐私及第三方边界。
- 增加源码允许清单、ZIP/哈希导出、原厂导入回归。
- 提供无SDK/原厂APK的JVM核心测试、公共CI、Issue/PR模板。
- 提供SDK/签名范例，环境变量Release校验，保留Debug构建。
- 排除原厂APK/native/色板、捕获、诊断、分析和密钥；当时原厂版本完整APK的公开分发问题尚待解决，独立版本见 0.4.0。

上述开源准备最初基于0.3.11完成，尚未建立远端公开Release。

## 0.3.14 — 修复开启对照后的 USB 断流

- 移除对照模式额外的 1 ms bulk 读取；只合并已经完整组装的帧，避免短超时消耗半帧数据后失去同步。
- 补充实际 UsbSession 数据流的合成慢端点回归，覆盖单图控制、运行中开启对照和保持开启重连。
- 连接失败、拔出和连接中状态传给两幅空白预览，避免错误统一显示为未接设备或等待共同快门。
- 原厂与独立算法的数学换算保持不变；仅交付本地修正版 APK。

## 0.3.13 — 双图实时算法对照（本地实验版）

- 设置增加实时算法对照开关；默认保持原厂单图，不增加独立单图模式。
- 竖屏上下、横屏左右并列，支持同帧选点、选区、定格和双图拍照。
- 从同一原始帧、快门参考和活动 K 分别计算图像及摄氏温度，共享显示窗口。
- 显示目标 Δ、配对有效像素平均/最大绝对差；处理预算不足时明确隐藏全图统计。
- 新增实验 Java 核心、离线差分测试与来源说明；未验证绝对测温精度。
- 保留 0.3.12 安装包；versionCode 38。

## 0.3.12 — Mobile IR命名与项目说明

- APP显示名改为Mobile IR，同步系统USB选择器、关于页面及照片标题；包名和安装签名保留。
- 仓库展示名Mobile IR-CB360，GitHub有效名称Mobile-IR-CB360，定位为高德CB360增强版手机端。
- README补充原人脸/人体测温设备用于物体温差勘察的背景，明确可使用阶段与准确度尚未验证。
- 预留实机截图说明，补充FFmpeg实际加载关系与当前原厂二进制分发条件。
- versionCode37；未更改测温、校正、镜头配准和显示增强算法。

## 0.3.11 — 当前本地功能验证版

- 统一“物体／测自己／测别人”，预选安装方向和前后RGB，关闭RGB时不自动打开相机。
- 人体场景切入默认0.5m补偿，物体设置独立。
- 前后RGB使用自然坐标，前摄新对齐空间升级后首次需重新对齐，测别人不额外镜像。
- 人脸静止仅四角点，操作时框线/淡椭圆，支持移动/四角缩放/框外重画。
- 保留热力彩虹、测点/周边/区域、人脸有效像素均温、A/H/L、校正、RGB与本地导出。

本地JUnit477项/54suites及模拟器验证已记录，不等于精度认证或公开APK发行。
