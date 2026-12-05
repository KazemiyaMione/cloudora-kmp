<div align="center">
  <img src="docs/icon.png" alt="Cloudora KMP Icon" width="128" height="128" />
  <h1>Cloudora KMP</h1>
  <p>基于 <strong>Kotlin Multiplatform + Jetpack Compose + Material 3 Expressive</strong> 构建的第三方开源 Android 客户端</p>
  <p>
    <a href="https://github.com/KazemiyaMione/cloudora-kmp/actions/workflows/android-build.yml">
      <img src="https://github.com/KazemiyaMione/cloudora-kmp/actions/workflows/android-build.yml/badge.svg" alt="Android CI" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-MIT-blue.svg" alt="License: MIT" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-2.2.20-7F52FF.svg" alt="Kotlin 2.2.20" />
    <img src="https://img.shields.io/badge/Material%203-Expressive-006A6A.svg" alt="Material 3 Expressive" />
  </p>
</div>

---

> **重要免责声明**：本项目仅为个人技术学习与研究用途的第三方独立开源客户端，与原厂及其关联公司无任何隶属、授权或合作关系。使用前请完整阅读 [DISCLAIMER.md](DISCLAIMER.md)。

## 功能特性

- **Material 3 Expressive 外观系统**
  - 内置 6 套 MD3 精选色板（青碧 / 海蓝 / 森绿 / 紫藤 / 琥珀 / 珊瑚）+ Android 12+ 壁纸动态取色（Monet）
  - 支持浅色 / 深色 / 跟随系统切换
  - 支持 3 套几何形状风格切换（圆润胶囊 / 经典圆角 / 利落方圆）与 M3 花瓣徽章、Hero 卡片
- **账号与安全**
  - 首次启动 10 秒阅读倒计时免责声明
  - 图形验证码 + 短信验证码登录、Token / UID 快速登录、环境地址配置
  - 个人资料展示、服务端昵称修改、本机自定义头像
- **设备扫码与实时控制**
  - CameraX + MLKit 高清多码制扫码（轻触对焦、手电筒、相册选图、短链重定向解析、手动输入）
  - 常用设备收藏管理、设备启停控制与「运行中」状态实时轮询展示
- **钱包、账单与支付宝**
  - 默认钱包与机构钱包余额查看、账单历史与状态筛选、退款申请
  - 充值套餐与自定义金额充值（接入官方支付宝 SDK `PayTask`）
  - 支付宝代扣签约（`OpenAuthTask` + 官方支付宝小程序入口）与解约
- **积分与签到**
  - 个人积分余额、每日签到、积分明细、积分抵扣开关与支付宝代金券入口
  - 积分任务领取按钮由**云控**（`remote-config.json` 的 `claim` 段）实时控制：可正常开启 / 置灰暂停 / 完全隐藏，无需发版

## 云控配置（remote-config.json）

App 启动时会从仓库根目录的 [`remote-config.json`](remote-config.json) 拉取配置（jsDelivr → GitHub Raw → gh-proxy 三个地址依次尝试），
修改该文件即可**不发版**地控制客户端行为；网络失败时使用本地缓存/内置默认值。

| 字段 | 作用 |
|---|---|
| `minSupportedVersionCode` / `latestVersionCode` / `latestVersionName` / `forceUpdate` / `downloadUrl` / `changelog` | 版本更新与强制更新 |
| `announcement` | 首页公告 |
| `server.defaultBaseUrl` / `server.backupBaseUrls` | 服务器域名热更新 |
| `killSwitch` | 紧急熔断（停服） |
| `claim` | **积分任务领取按钮的云控开关**（见下） |

### `claim` 段

```json
"claim": {
  "buttonMode": "hidden",
  "oneTapEnabled": true,
  "cooldownSeconds": 300,
  "notice": ""
}
```

- `buttonMode`：`enabled` 正常领取 / `disabled` 置灰暂停 / `hidden` 隐藏领取按钮（默认，fail-closed）
- `oneTapEnabled`：是否显示「一键领取」
- `cooldownSeconds`：命中服务端 `-98 请求过于频繁` 后的基础冷却秒数（30~7200，连续限流会自动递增）
- `notice`：任务区提示文案，空则不显示

> 领取请求的签名与真实请求格式与 3.1.10 客户端一致；开源仓库默认 `hidden`，维护者按需改为 `enabled` 即可开启。
> App 在**启动时**和**进入积分页时**都会刷新云控，所以改完 `remote-config.json` 后回到积分页（或重启 App）即可生效。

## 项目架构

```text
cloudora-kmp/
├── shared/                     # Kotlin Multiplatform 共享核心（Android + JVM）
│   └── src/commonMain/kotlin/com/cloudora/kmp/
│       ├── crypto/             # 纯 Kotlin 请求签名实现
│       ├── model/              # 数据模型与请求参数
│       ├── network/            # Ktor HTTP 客户端与接口定义
│       ├── points/             # 积分抵扣换算逻辑
│       ├── qr/                 # 多格式二维码与短链参数解析
│       └── repository/         # 业务仓储层
├── androidApp/                 # Android Jetpack Compose + Material 3 UI
│   └── src/main/kotlin/com/cloudora/app/
│       ├── data/               # SharedPreferences 本地存储
│       ├── pay/                # 支付宝 SDK 调起封装
│       ├── ui/theme/           # Material 3 Expressive 主题与外观定制
│       ├── ui/screens/         # 各功能页面
│       └── viewmodel/          # 状态管理
└── .github/workflows/          # GitHub Actions 自动测试与 APK 打包工作流
```

## 本地构建指南

### 环境要求

- **JDK 17 或 JDK 21**（不兼容 JDK 25，请确保 `JAVA_HOME` 指向 JDK 17/21）
- **Android SDK**（`compileSdk = 35`，`minSdk = 24`）

### 编译与测试

```bash
# 1. 运行 KMP 共享模块单元测试
./gradlew :shared:jvmTest

# 2. 构建 Release APK
./gradlew :androidApp:assembleRelease
```

产物位于：`androidApp/build/outputs/apk/release/androidApp-release.apk`

## GitHub Actions 自动打包

本仓库内置 [android-build.yml](.github/workflows/android-build.yml)：

- 每次推送到 `main` / `master`、提交 PR 或手动触发 `workflow_dispatch` 时，自动执行单元测试并构建 **Release APK**，产物上传至 **Actions Artifacts**。
- 当推送 `v*` 标签（例如 `v1.0.1`）时，自动创建 **GitHub Release** 并附带 `cloudora-kmp-<tag>-release.apk`。
- 如需使用正式签名证书，可在仓库 **Settings → Secrets and variables → Actions** 中配置 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`（未配置时自动使用默认签名保证可直接安装）。

## 免责声明与开源协议

- 完整免责声明见 [DISCLAIMER.md](DISCLAIMER.md)
- 本项目基于 [MIT License](LICENSE) 开源
