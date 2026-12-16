# 轻驭（LeapLite）

零跑车主的轻量车控 App。原生 Android（Kotlin + Compose，单 Activity），安装包 1.4 MB，直连零跑中国区官方云，打开就能用。

官方 App 里天天要用的其实只有几个动作：看一眼电量、锁车、开空调、瞄一眼充电、翻翻电耗。轻驭只做这几件事——没有社区、商城、购车、资讯，也没有后台常驻（除非你自己开离车提醒）。

> 非官方项目，与零跑汽车无任何关联。用的是官方云接口，官方服务一调整就可能失效，风险自负。

## 功能

### 车（首页）

电量环、剩余续航、总里程、当前车速，四轮独立胎压，以及门锁 / 车窗 / 尾门 / 充电枪 / 驻车的状态汇总。一组快捷动作：鸣笛寻车、开后备箱、车窗全关、上锁、解锁、遮阳帘、空调速控。支持下拉刷新。

### 空调

圆环一键开关，温度与风量当场可调；制冷 / 制热 / 换气 / 自动，内循环 / 外循环；一键除霜、极速降温、极速升温、快速除味；主副驾座椅加热与通风（各三档）、方向盘加热、后视镜加热、后风挡加热。

### 充电

充电状态、当前功率、充电上限、电池温度、电池加热功率；电池预热开关（跟车端真实状态走，不受本地乐观状态影响，开启前会弹窗说明可能手动关不掉）；健康充电、充电开始 / 停止、充电计划读取与下发；驻车照片（需要账号权限）。

### 记录

云端上周能耗拆分（驱动 / 空调 / 其它）、近六周百公里电耗、每日里程、车龄；本机用电记录（7 / 14 / 30 天可切，按天耗电与「最费电的几天」排行）；电池温度与车内温度曲线（逐日均价 + 当天最高）；本机月度账本（里程、记录天数、估算充电量、估算电费，可导出 / 导入 CSV）。

### 更多

座舱舒适、安全、位置（车辆坐标，点一下交给手机地图）、离车提醒、自动化、信号自检，以及设置页：账本口径、轮询间隔、主题（跟随系统 / 白天 / 黑夜）、退出登录。

### 桌面小组件

4×3 可缩放，显示车型、电量、续航、门锁与充电状态，部分图标可直达动作；跟随系统深浅色。

### 离车提醒

前台服务盯着车：你离开后检查门锁、车窗、尾门，异常直接推通知；低电量三档阈值提醒；支持开机自启。

### 自动化

位置场景（进入设定半径触发动作，留最近 10 条触发记录）与定时备车（设定时刻、重复、空调温度、座椅加热档位）。

## 支持范围

| 项目 | 说明 |
|---|---|
| 车型 | C10 / C11 / B10 共用一套信号映射（主开发目标是 C10 2024 款）；能力表里还有 C16 / C01 / T03 / B01。按车型自动显隐卡片，比如六座才出三排座椅、增程版才出油量 |
| 系统 | Android 8.0+（minSdk 26），targetSdk 35，在 Android 15 上实测 |
| 账号 | 仅零跑中国区账号 |
| 语言 | 简体中文 |

## 安装

1. 到 [Releases](https://github.com/Lumowo/leaplite/releases) 下载最新的 `LeapLite-<版本>.apk`
2. 手机允许「安装未知来源应用」后安装
3. 首次打开用手机号 + 短信验证码登录

> **建议用副账号。** 同一账号同时只允许一个会话，轻驭登录会把官方 App 顶下线，反之亦然。

## 编译

需要 JDK 17、Android SDK 35（build-tools 35.0.0）、Gradle 8.9。仓库没带 gradle wrapper，用系统 Gradle，或自己 `gradle wrapper` 生成。

```powershell
.\build.ps1              # 出 release APK，按版本号命名后复制到上级目录
.\build.ps1 -Install     # 插上手机后 adb 直接装
.\build.ps1 -Clean       # 先 clean 再编
```

不想用脚本就直接：

```bash
gradle -p . assembleRelease
```

产物在 `app/build/outputs/apk/release/`。

### 签名

仓库不含任何签名库与密码，签名信息从 `local.properties`（已被忽略）或环境变量读，四项缺任意一项时仍可编译，只是 `release` 产出未签名包：

```properties
leaplite.storeFile=E:/path/to/your.jks
leaplite.storePassword=******
leaplite.keyAlias=******
leaplite.keyPassword=******
```

对应环境变量：`LEAPLITE_STORE_FILE` / `LEAPLITE_STORE_PASSWORD` / `LEAPLITE_KEY_ALIAS` / `LEAPLITE_KEY_PASSWORD`。

## 项目结构

```
app/src/main/java/cn/imartin/leaplite/
├── MainActivity.kt     单 Activity 路由、底部胶囊导航、全局消息条
├── data/
│   ├── Proto.kt        协议常量、签名与加密、云端客户端（登录 / 车况 / 车控 / 图片）
│   ├── CarState.kt     signalMap → 语义字段，车型差异都在这里兜底
│   ├── CarModel.kt     车型能力表（座位数、有没有增程版）
│   ├── Repo.kt         会话保鲜、车辆列表、指令封装、充电计划、记录
│   ├── Store.kt        SharedPreferences：会话、设置、提醒开关
│   ├── Ledger.kt       本机账本（SQLite）：月度汇总、逐日耗电与温度、CSV 导入导出
│   ├── Scene.kt        位置场景模型、haversine 距离
│   ├── Prep.kt         定时备车模型
│   └── Sample.kt       采样点，供每日里程与充电历史还原
├── ui/                 晨雾设计语言（Theme / Kit）与各页面
├── svc/
│   ├── WatchService.kt 离车提醒前台服务 + 通知 + 开机自启（含场景判定）
│   ├── WidgetProvider.kt 桌面小组件 RemoteViews、锁车广播
│   ├── PrepScheduler.kt  定时备车调度
│   └── PrepReceiver.kt   备车闹钟接收
└── vm/MainViewModel.kt 状态与指令调度
```

## 它是怎么工作的

官方 App 的车控逻辑在加固后的 dex 里，所以这里走的是社区已经摸清的开源协议路径（MiRaToo 的 `ha-leapmotor-cn`、choksta/LeapCo），移植到 Kotlin。中国区四套服务：

| 用途 | 端点 |
|---|---|
| 短信验证码 | `GET appuser.leapmotor.cn/app-user/applogin/compliance/sendmessagecode?phoneNo=<RSA>` |
| 登录 | `POST .../applogin/check_login_with_phone`（参数在 query） |
| 账号 token 续期 | `GET .../appuseroperate/getnewtoken`，refreshToken 走 `XFX-CDN-CROSS-REFRESH-NODE` 头 |
| 换车端 JWT | `POST app-gw-global-master.leapmotor.com/base/base-user/account/v1/login` |
| 车况 | `POST appgateway.leapmotor.com/app/app-signal-service/signal/info/query` |
| 车控 | `POST appgateway.leapmotor.com/carownerservice/v3/api/appremotectl` |

- 手机号登录：RSA / ECB / PKCS1Padding → base64url，再拼 `check_login_with_phone`
- 业务签名：`HMAC-SHA256(hkdfKey, 按 key 排序拼接的 value)`，同时填 `sign` 与 `digest`
- `hkdfKey = base64url(r2) XOR base64url(r3) XOR base64url(JWT 第三段)`
- 操作密码：`AES-128-CBC + PKCS7 + base64`，key = `md5(JWT[:32])[8:24]`，iv = `md5(JWT[32:64])[8:24]`
- 车端 JWT 2 小时，账号 token 6 小时且可免密续期；应用启动时自动换新

## 已知边界

- 单车单会话：**用副账号**，主账号会把官方 App 顶下线
- 哨兵（指令 400）要主账号权限，子账号常见 `code=40`
- 车窗只有 0 / 2 / 5 / 10 四档，车端只回报开或关，量不出实际开度
- 充电开始 / 停止（193）部分车型不支持，云端受理但车不动
- 逐条行程官方已下线，只能看总里程与周电耗
- Android 15 起 `dataSync` 前台服务单次上限 6 小时，超时降为 15 分钟一次

## 更新记录

逐版改动见 [CHANGELOG.md](CHANGELOG.md)。当前版本 1.48（versionCode 49）。

## 许可

Copyright (C) 2026 Lumowo

以 **GNU General Public License v3.0** 发布，全文见 [LICENSE](LICENSE)。可自由使用、修改、分发，也可商用；但分发时必须同样以 GPL-3.0 开源（含修改后的源码），并保留版权声明与免责条款。软件按「现状」提供，不附带任何担保。

GPL 只覆盖本仓库代码。零跑官方云接口、商标、车机固件等权利归零跑汽车所有，不在本许可范围内；使用前请自行确认符合官方用户协议。
