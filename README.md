# toolbox-app · 小工具盒

一个 Android 工具类 APP（一期 Android，后续计划同步微信小程序）。第一个小工具是**备忘记录**：增删改备忘、按日/按分设置提醒、月历/年历查看、近期提醒列表、分类与标签；进阶为自然语言输入抽取与拍照识别。

服务端复用 [neko4u/django](https://github.com/neko4u/django)（新增 `apps/toolbox`，接口前缀 `/api/toolbox/`），用户体系沿用其中的 `UserInfo` 表。

## 技术栈

| 层 | 选型 |
|---|---|
| 语言 | Kotlin |
| UI | Jetpack Compose（Material 3） |
| 构建 | Gradle 8.14 + AGP 8.7.3，compileSdk/targetSdk 34，minSdk 26 |
| 本地存储 | Room（SQLite）——游客数据存本地，登录后与云端按 `revision` 校验同步 |
| 网络 | OkHttp（后续接入，服务端 `/token_login/`、`/api/toolbox/`） |
| 提醒 | AlarmManager + BroadcastReceiver + NotificationChannel（原生，无第三方插件） |
| 调试 | Android 13 真机 + adb（不依赖 Android Studio） |

## 目录结构

```
toolbox-app/
├── settings.gradle.kts           # 模块与仓库配置
├── build.gradle.kts              # 顶层插件版本
├── gradle.properties
├── local.properties              # 本机 SDK 路径（不入库，需自建）
├── app/
│   ├── build.gradle.kts          # app 模块依赖
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/neko4u/toolbox/
│       │   ├── MainActivity.kt
│       │   └── ui/theme/Theme.kt # 色板对齐服务端 docs/THEME.md
│       └── res/                  # 字符串、主题、临时图标
└── .gitignore
```

## 本机环境（这台机器已具备）

| 项 | 路径 |
|---|---|
| JDK | `D:/Android/openjdk/jdk-17.0.8.101-hotspot`（PATH 上的 JDK 21 也可用） |
| Android SDK | `D:/Android/android-sdk`（platforms 33/34、build-tools 34.0.0、platform-tools/adb） |
| Gradle | `C:/Gradle/gradle-8.14/bin/gradle` |
| Gradle 缓存 | `E:/gradle-cache`（`GRADLE_USER_HOME`，避免占 C 盘） |

`local.properties` 不在仓库里，新机器克隆后需自己建一份：

```properties
sdk.dir=D\:\\Android\\android-sdk
```

## 构建与安装

```bash
cd /e/vscode/toolbox-app
export GRADLE_USER_HOME=/e/gradle-cache

# 出 debug 包
gradle assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 真机安装（手机开 USB 调试，首次需在手机上点「允许」）
/d/Android/android-sdk/platform-tools/adb.exe install -r app/build/outputs/apk/debug/app-debug.apk
```

## 服务端接口约定（draft）

- Base URL：`https://sorielflow.com`
- 登录：`POST /token_login/`（form 字段 `user`/`pwd`）→ `{code, message, token, expires_in}`，注意字段名是 `message`
- 注册：`POST /api/toolbox/register/` → `{code, msg}`
- 续期：`POST /api/toolbox/token/refresh/`（`Authorization: Bearer <token>`）
- 业务接口：`/api/toolbox/...`，统一 `{code, msg, data}`
- 同步：`GET /api/toolbox/sync/state/` 取 `revision`，`GET /api/toolbox/sync/pull/`、`POST /api/toolbox/sync/push/`；双端 `revision` 都变过时由用户选择「本地覆盖云端 / 云端覆盖本地 / 稍后」

## 路线图

- [x] 空工程骨架 + 构建链路打通
- [ ] 服务端 `apps/toolbox`（模型 / 接口 / 注册 / token refresh / 同步）
- [ ] 首页小工具入口
- [ ] 备忘记录（新增 / 列表 / 编辑 / 删除 / 分类 / 标签）
- [ ] 提醒（AlarmManager 本地通知 + 权限引导 + 开机重排）
- [ ] 月历 / 年历 / 近期提醒
- [ ] 游客模式与登录模式（Room + 云端同步 + 冲突弹窗）
- [ ] 进阶：自然语言抽取（文本）、拍照识别（OCR）
- [ ] 微信小程序端
