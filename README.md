# toolbox-app · 小工具盒

Android 工具类应用（一期 Android，后续计划同步微信小程序）。第一个小工具为**备忘记录**：增删改备忘、按日/按分设置提醒、月历/年历查看、近期提醒列表、分类与标签；进阶为自然语言输入抽取与拍照识别。

服务端复用 [neko4u/django](https://github.com/neko4u/django)（新增 `apps/toolbox`，接口前缀 `/api/toolbox/`），用户体系沿用其中的 `UserInfo` 表。

## 技术栈

| 层 | 选型 |
|---|---|
| 语言 | Kotlin |
| UI | Jetpack Compose（Material 3） |
| 构建 | Gradle 8.14（Wrapper）+ Android Gradle Plugin 8.7.3 |
| SDK | compileSdk / targetSdk 34，minSdk 26（Android 8.0 及以上） |
| 本地存储 | Room（SQLite）——游客数据存本地，登录后与云端按 `revision` 校验同步 |
| 网络 | OkHttp（服务端 JSON 接口） |
| 提醒 | AlarmManager + BroadcastReceiver + NotificationChannel，原生实现 |
| 开发方式 | 任意编辑器 + Gradle CLI 构建，adb 真机调试 |

## 目录结构

```
toolbox-app/
├── settings.gradle.kts           # 模块与仓库配置
├── build.gradle.kts              # 顶层插件版本
├── gradle.properties
├── gradlew / gradlew.bat         # Gradle Wrapper
├── gradle/wrapper/
├── app/
│   ├── build.gradle.kts          # app 模块依赖
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/neko4u/toolbox/
│       │   ├── MainActivity.kt
│       │   └── ui/theme/Theme.kt # 色板与服务端 docs/THEME.md 对齐
│       └── res/                  # 字符串、主题、图标
└── .gitignore
```

## 开发环境要求

- JDK 17 或以上
- Android SDK Platform 34、Build-Tools 34.0.0、Platform-Tools（adb）
- Gradle 8.14（或直接使用仓库自带的 `./gradlew`）

首次克隆后，用环境变量 `ANDROID_HOME` 指向 Android SDK，或在项目根目录新建 `local.properties` 写入 SDK 路径（该文件已被 `.gitignore` 忽略，不入库）：

```properties
sdk.dir=/path/to/android-sdk
```

```bash
# 构建 debug 包
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 真机安装（手机开启 USB 调试）
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Windows 下使用 `gradlew.bat assembleDebug`。

## 服务端接口约定（draft）

- 登录：`POST /token_login/`（表单字段 `user` / `pwd`）→ `{code, message, token, expires_in}`，注意返回字段名为 `message`
- 注册：`POST /api/toolbox/register/` → `{code, msg}`
- 续期：`POST /api/toolbox/token/refresh/`（请求头 `Authorization: Bearer <token>`）
- 业务接口：`/api/toolbox/...`，统一响应 `{code, msg, data}`
- 同步：`GET /api/toolbox/sync/state/` 取 `revision`；`GET /api/toolbox/sync/pull/`、`POST /api/toolbox/sync/push/`；双端 `revision` 都变化过时，由用户选择「本地覆盖云端 / 云端覆盖本地 / 稍后」
- 接口基地址通过构建配置注入，不写死在代码里

## 路线图

- [x] 空工程骨架 + 构建链路
- [ ] 服务端 `apps/toolbox`（模型 / 接口 / 注册 / token refresh / 同步）
- [ ] 首页小工具入口
- [ ] 备忘记录（新增 / 列表 / 编辑 / 删除 / 分类 / 标签）
- [ ] 提醒（AlarmManager 本地通知 + 权限引导 + 开机重排）
- [ ] 月历 / 年历 / 近期提醒
- [ ] 游客模式与登录模式（Room + 云端同步 + 冲突弹窗）
- [ ] 进阶：自然语言抽取（文本）、拍照识别（OCR）
- [ ] 微信小程序端
