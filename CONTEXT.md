# Serans 项目上下文（v2）

> 用途：上下文过长时的快速交接。读这一份即可继续开发，不必回翻聊天记录。
> 最后更新：2026-12-03 18:20（v0.16 / v2 界面）

## 1. 工程与构建

| 项 | 值 |
|---|---|
| 源码 | `tools/serans-src/`（Java，无 Gradle，`build.ps1` 直接调 aapt2/javac/d8/apksigner） |
| 包名 | `local.captureprobe` |
| 版本 | versionCode **21** / versionName 0.15（降级安装会失败，改代码后记得 bump） |
| SDK | minSdk 31 / target 34 |
| 签名 | `probe.jks`（storepass `android`） |
| 构建 | `powershell -File build.ps1` → `CaptureProbe.apk` |
| 安装 | `adb install -r tools\serans-src\CaptureProbe.apk` |
| 分发 | `tools\Serans-test.apk`（同时也拷到了 `Downloads\Serans-test.apk`，走特权执行器） |

## 1.5 v2 界面（当前主线）

- `assets/web/v2.html` 是唯一 UI（单文件，无框架），**底部 tab 已删除**，导航改为左侧抽屉。
- 设计语言取自 DSH Go（AGPL-3.0，仅参考视觉，未复制代码）：暖粉壁纸 + 半透明白面板 + 玫红强调 + 胶囊控件。
- 主题引擎：`scheme`（浅/深/跟随）、`wall`（3 套壁纸，亮暗各一版）、`accent`（6 色）、`icons`、`font`，经 `saveUiPref/getUiPrefs` 存 `shared_prefs/appearance.xml`，启动恢复。
- 字体：`assets/fonts/JetBrainsMono-*.ttf` 用于代码/数字。
- **Shizuku 已彻底移除**（类、jar、manifest、bridge 全删）。
- 防截屏：优先隐藏 API；拿不到时降级 `FLAG_SECURE`，**不再阻止开窗**（v0.15 的致命 bug）。

## 2. 代码结构

| 文件 | 职责 |
|---|---|
| `ProbeActivity.java` | WebView 壳 + JS 桥 `ShellBridge` + 悬浮窗 `FloatingCard`（Canvas 绘制、灵动岛、展开卡片）+ 识图逻辑 |
| `SplashOverlay.java` | **应用内开屏覆盖层**（单 Activity，WebView 首帧后淡出；不再有 SplashActivity） |
| `WebShell.java` | WebView 初始化（JS/文件访问/DOM/媒体自动播放/宽视口） |
| `AnalysisProvider.java` | AI 识图请求；profile 用 AES-GCM + AndroidKeyStore 存在 `analysis_profile.xml` |
| `ScreenCaptureService.java` | MediaProjection 截图/录音 |
| `PhoneSession*` / `SubtitleStore` | 手机端会话、字幕存储 |
| `assets/web/app-main-design-v11-native.html` | 全部 UI（四 tab、设置、外观、分析、首页魔方） |
| `assets/cube-spin.webp` | 魔方动图（50 帧，兜底） |
| `assets/hero_h264.mp4` | 水晶魔方视频（基线 H.264 720p，928KB，WebView 可解码） |

## 3. 已完成的功能

- **开屏**：单 Activity 覆盖层，卡片错峰进场（每行 60ms）、进度条、淡出；无转场闪屏。
- **首页魔方**：设置 → 首页魔方 →「视频 / 动图」二选一，**同时只挂一层**（旧的三层叠加方案已删除）。
- **灵动岛**：收起态分两段——**显示器挖孔罩（装饰）+ 下方真正的小岛**（绿点 + 计时）；点小岛区域展开为 300×300dp 居中卡片；展开后顶部有「点击此处返回」才会收回，点内容/空白不响应。
- **自动适配摄像头**：`cutoutHug()` 取 `DisplayCutout` 矩形并集；挖孔矩形为空时回退屏幕中线。尺寸 = 挖孔宽+22dp、挖孔高+44dp。
- **手动位置**：收起态可拖动，写入 `islandX/islandY/islandManual=true`；下次打开按手动值（目前没有"重置为自动"的 UI）。
- **分析页**：API 配置（加密保存）、开始分析（内联 loading，2.6s 兜底）、结果卡滑入、失败红点。
- **外观页**：色板/透明度/圆角/高光接原生；灵动岛预览（HTML）。
- **动效**：页面错峰进场、磁贴飞行、主题揭开（View Transition）、玻璃降级、`prefers-reduced-motion`。
- **防截屏**：`SurfaceControl.Transaction#setSkipScreenshot`（隐藏 API，需豁免）。

## 4. 测试设备

| 设备 | 标识 | 参数 |
|---|---|---|
| Redmi K50G | `651ee7a5`（USB） | 1080×2400，density 2.75，挖孔 `509..571 × 0..84` |
| 荣耀 Magic5 | `ARMR023331000253`（USB） | 1312×2848，MagicOS 10 / Android 16；挖孔上报不稳定，曾返回空矩形 |

安装后需要：

```bash
adb shell appops set local.captureprobe SYSTEM_ALERT_WINDOW allow
adb shell settings put global hidden_api_blacklist_exemptions \
'Landroid/view/SurfaceControl$Transaction;->setSkipScreenshot(Landroid/view/SurfaceControl;Z)Landroid/view/SurfaceControl$Transaction;'
```

adb 必须带环境变量：`TMP/TEMP=tools/tmp`、`MSYS_NO_PATHCONV=1`。

## 4.5 识图配置（已跑通，2026-12-02）

| 项 | 值 |
|---|---|
| 服务商 | 阿里云百炼（DashScope 兼容模式） |
| 地址 | `https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions` |
| 模型 | `qwen3-vl-plus`（该账号无 `qwen-vl-max`） |
| 密钥 | 用户提供，已存加密 profile |

排查提示：界面显示「已保存密钥」不代表真的存了——以 `getState()`/启动日志里的 `hasKey` 为准；key 为空时请求会以空 Bearer 收到 401。

## 4.8 性能优化（K50G，2026-12-03）

| 改动 | 原因 |
|---|---|
| 拖动/缩放**松手才落盘** | 之前 ACTION_MOVE 每帧 `preferences.apply()`，拖一次写几十次盘 |
| `visualViewport` 只在 resize 时重算 `--vh` | scroll 里重算 CSS 变量会强制重排 |
| 大卡片去掉 `backdrop-filter`，底栏/小面板保留 | 卡片面积最大、滚动时逐帧重算背景模糊，是主要卡顿源 |
| 魔方视频移出视口时 `pause()` | 省解码与 GPU 合成 |
| `updateCubeCollapse` 到顶直接返回 | 避免无意义 rAF |

基准（K50G，同手势三次）：95 分位帧耗时 **23ms → 14–17ms**；Janky 6.7%–18%（WebView 统计波动大，以 95th 为准）。冷启动 694–908ms。

## 4.9 底栏定稿（K50G，2026-12-03）

用户按"手指腹弧形 + 手机壳"的体感最终选定**极端贴底**：

```css
.tabbar{ height:198px; bottom:0; padding:22px 34px 0; }
.content{ bottom:190px }
```

- 顶沿比初始抬高 20px（给内容区留呼吸），底边与屏幕齐平；
- `padding-bottom:0`，文字下沿距系统手势条仅一条细缝；
- 中间试过 55 → 38 → 30 → 25 → 16 → 22 → 0，最终 0；
- 若要回调，只改 `padding-bottom` 一个值即可。
- 最终视觉（用户确认）：胶囊刚好包住图标与文字，高 110px 不再调整。
- 底栏有三层：`nav-wash` / `nav-ghost`（拖尾）/ `nav-indicator`，**改垂直位置必须三层一起改**，否则静止时出现重影；`nav-ghost` 现在静止时 `opacity:0`，切换动画中才显示。

## 5. 已知问题 / 待办

1. **魔方视频的灰色底**：video 自带灰背景，页面是纸色，边缘能看出矩形。当前方案是"接受"（无混合、无 mask，避免闪烁）。可选：生成带 alpha 的 WebM（之前 chroma key 抠坏过玻璃，需换更稳的 matte 方案）。
2. **灵动岛点击**：屏幕最上方状态栏区域会吞触摸，只能点挖孔下方的小岛；荣耀机状态栏更高，可点区域更窄。
3. **手动位置**：只有拖动保存，没有"恢复自动适配"入口。
4. **旧 SplashActivity 已删除**，manifest 启动项是 `ProbeActivity`。
5. **多机型视口**：WebView 的 `100vh` 可能大于真实可视区（荣耀实测 1688 vs 1502），必须用 `.screen{height:var(--vh)}` + `--vh=visualViewport.height`，否则 `position:absolute;bottom:0` 的底栏会被推到屏幕外。已修。
6. 文档：`docs/design.md`、`docs/motion.md`、`docs/bridge-contract.md` 已写；本文件是压缩上下文。

## 6. 常用验证

```bash
# 窗口几何
adb shell dumpsys input | grep -m1 Serans
# 截图看悬浮窗（调试开关）
adb shell run-as local.captureprobe sh -c "sed -i 's#</map>#<boolean name=\"debugCapture\" value=\"true\" /></map>#' shared_prefs/appearance.xml"
# 关闭前务必删掉 debugCapture
```
