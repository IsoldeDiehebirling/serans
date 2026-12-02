# Serans · 隐私小窗

一个把「屏幕分析」和「隐私遮挡」揉在一起的 Android 小工具：悬浮窗常驻在屏幕上，随时遮挡、随时识图，所有识别都在你自己的 API Key 下完成。

![首页](screenshots/home.png)
![小窗](screenshots/window.png)

## 它能做什么

- **隐私小窗**：一颗可拖动、可缩放的悬浮卡片，盖在屏幕上做遮挡；不想要时点 × 二次确认关闭。
- **屏幕分析**：一键抓取当前屏幕，发给视觉模型识别，结果卡片滑入记录列表。
- **识图**：在小窗里点「识图」直接分析当前画面，不用来回切 App。
- **防截屏**：通过系统隐藏 API 让小窗不出现在截图/录屏里（需一次性豁免，见下）。
- **外观自定义**：色板、透明度、圆角、高光，实时预览；深色主题跟随。
- **首页魔方**：视频 / 动图两种形态可切换，作为产品的主视觉。

## 安装

到 [Releases](../../releases) 下载最新 `Serans.apk`，然后执行两条一次性命令（**第二条不能省**，否则小窗会拒绝显示）：

```bash
adb install -r Serans.apk
adb shell appops set local.captureprobe SYSTEM_ALERT_WINDOW allow
adb shell settings put global hidden_api_blacklist_exemptions \
'Landroid/view/SurfaceControl$Transaction;->setSkipScreenshot(Landroid/view/SurfaceControl;Z)Landroid/view/SurfaceControl$Transaction;'
```

要求 Android 12+（minSdk 31 / target 34），并允许「显示在其他应用上层」。
此版仅为测试版，下载使用正常，但功能等还在开放中，界面美观等也在开发中。

## 识图配置

设置页填写任意 OpenAI 兼容的视觉接口即可。默认适配阿里云百炼：

| 项 | 值 |
|---|---|
| 地址 | `https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions` |
| 模型 | `qwen3-vl-plus` |
| 密钥 | 你自己的 DashScope API Key |

密钥用 AES-GCM + AndroidKeyStore 加密保存在本机，**绑定设备**，换机需要重填；界面上永远不回显。

## 构建

无需 Gradle，`build.ps1` 直接调用 aapt2 / javac / d8 / apksigner：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1
```

产物 `CaptureProbe.apk`，使用仓库内 `probe.jks`（开发用签名，storepass `android`，请自行替换）。

依赖：JDK、Android SDK build-tools（脚本内路径按需修改）、`dependencies/` 下的 Shizuku jar。

## 结构

```
src/local/captureprobe/
  ProbeActivity.java       WebView 壳 + JS 桥 + 悬浮窗 Canvas 绘制
  SplashOverlay.java       应用内开屏覆盖层
  WebShell.java            WebView 初始化
  AnalysisProvider.java    识图请求与加密配置
  ScreenCaptureService.java MediaProjection 截图/录音
  PhoneSession*/SubtitleStore  会话与字幕
assets/web/                前端页面（原生 HTML/CSS/JS）
res/                       manifest 资源与图标
docs/                      桥接契约、设计、动效说明
```

## 已知限制

- 悬浮窗的触摸区域受状态栏高度影响，屏幕最上方一段会被系统拦截。
- 不同厂商 WebView 的可视区高度不一致，已用 `visualViewport` 校正；极窄分屏下仍可能有偏差。
- 识图依赖第三方接口，费用与可用性由你的账号决定。
- 下一版将在2月份发表并解决以上问题。
***0.1.02预告
1.界面美化，添加新功能，新的动画过度。
2.主界面3D建模重构。
3.优化并重构代码。
4.加入适配灵动岛功能。

## 致谢

Shizuku API（Apache-2.0）用于授权链路；魔方视频/动图/APP一切开发为自制。

## License

MIT
