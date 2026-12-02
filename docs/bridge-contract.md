# Serans 桥接契约（JS ↔ 原生）

> 页面：`assets/web/app-main-design-v11-native.html`；原生：`ProbeActivity.ShellBridge`。
> 规则：**所有触达 WebView / 悬浮窗的方法必须在主线程执行**（`runOnUiThread`）。JS 接口调用运行在 WebView 的后台线程，直接摸 View 会抛 `Java exception was raised`。

## 1. 方法表

| 方法 | 参数 | 返回 | 说明 |
|---|---|---|---|
| `getState()` | — | JSON 字符串 | 页面初始化/刷新时读取 |
| `setSetting(key, value)` | string, boolean | boolean | 写入 `web_<key>`，同时刷新悬浮窗 |
| `saveTheme(theme)` | `"day"` / `"night"` | — | 持久化到 `theme` |
| `setQuality(level)` | `"low"` / `"medium"` / `"high"` | — | 渲染质量 |
| `setTextZoom(zoom)` | int（80–200） | — | 页面字号 |
| `openWindow()` | — | — | 打开隐私小窗（悬浮窗 + 防截屏） |
| `closeWindow()` | — | — | 关闭悬浮窗 |
| `analyzeScreen()` | — | — | 抓一帧发送给已配置模型；累加 `stat_scanCount` |
| `toggleSubtitles()` | — | — | 实时字幕开关 |
| `openPermissionSettings()` | — | — | 跳到系统「显示在其他应用上层」 |
| `showToast(text)` | string | — | 轻提示 |
| `goBack()` | — | — | 回到首页 tab |
| `saveAnalysisConfig(endpoint, apiKey, model)` | string×3 | boolean | 写入 AES 加密的 `analysis_profile`；apiKey 传空字符串表示保留原值 |
| `getAnalysisConfig()` | — | JSON `{endpoint, model, hasKey}` | 不回传明文密钥 |
| `setOverlayStyle(colorIndex, opacity)` | int, int | — | 配色索引 + 透明度（30–100），立即重绘 |
| `getOverlayStyle()` | — | JSON `{color, opacity, roundCorners, edgeHighlight}` | |
| `setRoundCorners(bool)` / `setEdgeHighlight(bool)` | boolean | — | 圆角/描边开关 |

## 2. `getState()` 返回结构

```json
{
  "theme": "day",
  "windowOpen": false,
  "status": "模型配置已保存",
  "textZoom": 100,
  "stats": { "blockCount": 28, "protectedMs": 8820000, "scanCount": 1, "lastScanAt": 1764000000000 },
  "quality": "medium",
  "settings": { "autoStart": true, "riskAlert": true, "hideStatusInfo": true, "lowDisturb": true }
}
```

## 3. 持久化键（`appearance` SharedPreferences）

| 键 | 类型 | 说明 |
|---|---|---|
| `theme` | int | 0 白天 / 1 夜间 |
| `color` | int | 配色索引 0–2 |
| `opacity` | int | 30–100 |
| `web_*` | boolean | 页面开关，前缀固定 |
| `webTextZoom` | int | 页面字号 |
| `renderQuality` | string | low / medium / high |
| `stat_scanCount` / `stat_lastScan` | int / long | 识图统计 |
| `stat_blockCount` / `stat_protectedMs` | int / long | 遮挡统计 |

分析配置单独存放在 `analysis_profile.xml`（AES-GCM + AndroidKeyStore，见 `AnalysisProvider`）。

## 4. 已知约束

1. `setSetting` 只接受布尔值；数值型配置走 `setOverlayStyle` / `setTextZoom` 等专用方法。
2. 悬浮窗绘制参数在 `drawFloatingCard()` 读取，改动后调用 `redrawOverlay()`。
3. 防截屏依赖 `SurfaceControl.Transaction#setSkipScreenshot`（隐藏 API）。若系统策略回收，悬浮窗会拒绝显示并提示，而不是露出内容。
