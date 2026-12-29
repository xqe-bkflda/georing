# 圆心 · 位置圈定

> 输入若干「地点 + 到目标的距离（米）」，在地图上按多圆交汇算出目标可能位置。
> 免 API Key、免登录，地名坐标来自百度地图公开网页搜索，底图来自高德瓦片。

![位置圈定结果示例](docs/screenshot-result.png)

## 它解决什么问题

知道某个人到几个已知地点的**大概距离**，想反推他在哪。每行填一个圆心和一个距离，App 把它们画成圆环，求所有圆环的公共交汇区域，给出最可能的坐标与误差。

典型输入：

```
广州捷泰广场，330米
广州东风东路，950米
广州金融大厦，500米
```

店名不确定具体分店时，点「设置地址」勾选多个候选分店，系统会自动组合出与距离最吻合的一组。

## 两个使用方式

### 1. Android App（推荐，功能完整）

下载 [georing-v1.5.apk](https://github.com/xqe-bkflda/georing/releases/download/v1.5.0/georing-v1.5.apk)（284 KB，versionCode 6，应用名「圆心」），或到 [Releases](../../releases/tag/v1.5.0) 查看记录，安装即可。

- 地名联网搜索走 Java 桥，不受浏览器跨域限制，国内 POI 命中率最高。
- 高德真实底图瓦片本地缓存，支持双指缩放、图上点放圆心、导出高清结果图、系统分享。
- 首次启动有免责声明弹窗，同意后记住选择。

本地构建（需要 Android SDK build-tools 36.0.0 与 JDK）：

```bash
bash build_apk.sh
```

输出 `/sdcard/Download/DSH-Go/圆心-位置圈定-v1.5.apk` 与 `build/圆心.apk`。

### 2. Windows x64 桌面版（免安装）

下载 [georing-win32-x64-v1.5.0.zip](https://github.com/xqe-bkflda/georing/releases/download/v1.5.0/georing-win32-x64-v1.5.0.zip)（约 113 MB），解压后双击 `dist\georing.exe`。主进程直连百度 POI 与高德瓦片，无需代理、无需 Node.js。详见 [desktop/README.md](desktop/README.md)。

### 3. 独立网页版（HTML）

`web/index.html` 是单文件网页版，完全复用 App 的求解、热力图、地图与导出逻辑，去掉了 Android 桥。浏览器直接打开可用「手动加坐标 / 图上点 / 批量文本」，高德底图与地址反查可直连；百度地名搜索因跨域限制需要本地代理：

```bash
python3 web/proxy.py 8765
# 浏览器打开 http://127.0.0.1:8765/
```

代理只把 `map.baidu.com` / `photon.komoot.io` / `api.bigdatacloud.net` / `is.autonavi.com` 的请求转成同源，零第三方依赖。把 `web/` 部署到任意支持反向代理的静态服务器时，把 `/fetch?url=` 指向同样的白名单转发即可。

## 功能

- **多圆交汇求解**：高斯-牛顿 + 网格种子搜索，支持「等距半径」与「最大半径」两种距离模式。
- **严格容差过滤**：只显示每条距离误差都在 ±N 米内的候选；无解时明确提示并只给最接近点，不硬凑吻合度。
- **绿色可能区域**：按最大单圆误差着色，满足容差的范围整块铺满，超出后平滑淡出。
- **自动分店组合**：同名连锁店自动搜多家分店并挑出与距离最吻合的组合，也可手动逐个勾选。
- **真实底图 + 高清导出**：高德 GCJ-02 瓦片、比例尺、指北针，导出 1400px 宽的结果长图。
- **结果反查地址**：BigDataCloud 免费逆地理编码，给出中文区县/街道。

## 坐标系与精度

内部统一使用 **GCJ-02（火星坐标系）**，与高德/腾讯地图一致。距离按各自圆心到目标的球面距离计算，受地图坐标精度、输入距离误差和自动匹配分店影响，结果仅供参考。

## 免责声明

本工具仅用于位置估算、学习与交流，计算结果受地图坐标精度、输入距离误差、自动匹配分店等因素影响，仅供参考，不构成任何保证。请勿将本工具用于跟踪、骚扰、侵犯他人隐私、伤害他人或其他违法用途，因使用本工具产生的任何后果由使用者自行承担。

## 目录结构

```
app/                 Android 原生壳 + WebView 资源
  AndroidManifest.xml
  src/com/yg/georing/  MainActivity / Net / LocalShareProvider
  assets/index.html    核心单页应用（求解、地图、UI、导出）
desktop/             Windows x64 桌面版（Electron 35.7.5）
  main.js / preload.js / app/index.html
  build_win.sh        一键打包脚本
web/
  index.html           独立网页版（去掉 Android 桥，改用真实瓦片 + 同源代理）
  proxy.py             零依赖本地转发代理
docs/
  screenshot-result.png  结果示例图
build_apk.sh          无需 Gradle 的构建与签名脚本
```
