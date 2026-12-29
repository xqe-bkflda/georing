# 圆心 · Windows x64 桌面版

基于 Electron 35.7.5（win32-x64）打包，免安装解压即用。与 Android App 共用同一套求解内核、真实高德底图、严格容差过滤、绿色可能区域与高清导出。

## 运行

1. 下载 `georing-win32-x64-v1.5.0.zip`（约 113 MB）。
2. 解压后双击 `dist\georing.exe`。
3. 首次启动点「同意并继续」接受免责声明。

无需 Node.js、无需 API Key、无需登录。联网仅用于百度地图 POI 搜索、高德瓦片加载、BigDataCloud 地址反查，全部由主进程直连，不受浏览器跨域限制。

## 与网页版的区别

| 能力 | 桌面版 | 网页版 |
|---|---|---|
| 百度地名搜索 | 主进程直连，免代理 | 需 `web/proxy.py` |
| 真实底图 | 高德瓦片 + 主进程请求重定向 | 高德瓦片直连 |
| 结果图片 | 系统「另存为」对话框 | 浏览器下载 / share |
| 离线使用 | 直接运行 | 直接运行 |

## 从源码重建

在 Linux/macOS 上：

```bash
cd desktop
bash build_win.sh
```

脚本会自动从 npmmirror 下载 Electron 35.7.5 win32-x64，把 `app/index.html` + `main.js` + `preload.js` 注入 `resources/app/`，生成 `georing-win32-x64-v1.5.0.zip`。

## 文件说明

- `main.js` — Electron 主进程：窗口、HTTP 桥、瓦片重定向、保存图片对话框
- `preload.js` — contextBridge 暴露 `desktopBridge`
- `app/index.html` — 桌面版页面（从 `app/assets/index.html` 派生，替换网络与导出桥）
- `build_win.sh` — 一键打包脚本
