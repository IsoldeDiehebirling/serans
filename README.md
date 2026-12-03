# Serans · 隐私小窗

把「屏幕遮挡」和「屏幕分析」放进一颗悬浮卡片里的 Android 应用。所有识别都在你自己的 API Key 下完成，不经过第三方服务端。

<p align="center">
  <img src="screenshots/home.png" width="260" alt="首页">
  <img src="screenshots/analysis.png" width="260" alt="屏幕分析">
  <img src="screenshots/dark.png" width="260" alt="深色主题">
</p>

## 功能

- **隐私小窗**：可拖动、可缩放的悬浮卡片，遮挡当前画面；二次确认后关闭。
- **屏幕分析**：一键抓取当前屏幕，交给 OpenAI 兼容的视觉模型识别，结果卡片留在记录里。
- **识图**：主界面或小窗内直接发起，不必来回切应用。
- **防截屏**：优先使用系统隐藏 API 让小窗不进截图/录屏；拿不到时自动降级 `FLAG_SECURE`，**遮挡功能不受影响**。
- **主题系统**：浅色 / 深色 / 跟随系统、3 套壁纸、6 种强调色、4 档字号，全部持久化。
- **无 Shizuku 依赖**：不需要装额外框架，装完授权悬浮窗即可使用。

## 安装

到 [Releases](../../releases) 下载最新 `Serans.apk`：

```bash
adb install -r Serans.apk
adb shell appops set local.captureprobe SYSTEM_ALERT_WINDOW allow
```

要求 Android 12+（minSdk 31 / target 34）。

可选：让系统允许 App 调用隐藏 API，小窗就能用「从截图里跳过」而不是 `FLAG_SECURE` 兜底：

```bash
adb shell settings put global hidden_api_blacklist_exemptions \
'Landroid/view/SurfaceControl$Transaction;->setSkipScreenshot(Landroid/view/SurfaceControl;Z)Landroid/view/SurfaceControl$Transaction;'
```

> 部分 ROM（vivo 等）会**静默吞掉**这条命令（返回 0 但不落盘）。可自查：
>
> ```bash
> settings get global hidden_api_blacklist_exemptions | grep -q setSkipScreenshot \
>   && echo OK || echo 'BLOCKED：本机禁止 adb 改设置'
> ```
>
> BLOCKED 也能正常用，App 会自动走安全窗口兜底。

## 识图配置

设置页填写任意 OpenAI 兼容的视觉接口即可，默认适配阿里云百炼：

| 项 | 值 |
|---|---|
| 地址 | `https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions` |
| 模型 | `qwen3-vl-plus` |
| 密钥 | 你自己的 DashScope API Key |

密钥用 AES-GCM + AndroidKeyStore 加密保存在本机，**绑定设备**，界面不回显。

## 构建

无需 Gradle，`build.ps1` 直接调用 aapt2 / javac / d8 / apksigner：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1
```

产物 `CaptureProbe.apk`，使用仓库内 `probe.jks`（开发用签名，storepass `android`，请自行替换）。

## 结构

```
src/local/captureprobe/
  ProbeActivity.java        WebView 壳 + JS 桥 + 悬浮窗 Canvas 绘制
  SplashOverlay.java        应用内开屏覆盖层
  WebShell.java             WebView 初始化
  AnalysisProvider.java     识图请求与加密配置
  ScreenCaptureService.java MediaProjection 截图/录音
assets/web/v2.html          全部界面（原生 HTML/CSS/JS，无框架）
assets/fonts/               JetBrains Mono（代码/数字）
res/                        manifest 资源与图标
docs/                       桥接契约、设计、动效说明
```

## 设计与致谢

- 界面语言参考 [DSH Go](https://github.com/ccch1mneyyy/dsh-Go)（AGPL-3.0）：暖色壁纸、半透明面板、胶囊控件与主题系统。**未复制其 Dart 代码**，仅借鉴视觉结构。
- [JetBrains Mono](https://www.jetbrains.com/lp/mono/)（OFL-1.1）用于等宽字体。
- 图标为项目自绘 SVG。

## 更新日志

### v0.16
- 界面整体重做：抽屉导航、主题系统（壁纸 / 配色 / 字号 / 明暗）、深色模式
- **修复**：防截屏不可用导致小窗完全打不开（改为 `FLAG_SECURE` 降级）
- 移除 Shizuku 依赖与相关代码、权限、jar
- 修复计数与开窗状态不同步、关闭后计数不累加

### v0.15
- 首个公开版本

## License

MIT
