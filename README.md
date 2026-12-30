# toolbox-app · 聚合工具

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
| 网络 | HttpURLConnection + org.json（服务端 JSON 接口） |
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

## 交互与文案规范

后续开发统一遵守以下几点：

1. **多级页面跳转必须防抖**：所有 `navigate` 一律走 `navigation/NavGuard.kt` 的 `NavHostController.navigateOnce(route)`（同一路由 600ms 内只放行一次，并带 `launchSingleTop`）。原因：Compose 页面在转场/重组完成前点击仍会触发，快速连点两次会压入两个相同页面（表现为要点两次返回才退出）。
2. **页面文案从简**：不在页面上写解释性/营销式副标题（如"常用小工具，一个入口""记下提醒，不怕忘"），标题即功能名；只保留三类文字——操作必需项（按钮、输入框、字段名）、状态信息（登录态、同步状态、已处理等）、必要的错误/权限提示。操作提示仅在交互不自明时给一行短句（如"长按 ≡ 拖动排序"）。
3. **列表左滑 = 露出右侧操作按钮**：左滑后停住露出右侧按钮，点按钮才执行（参考主流列表滑动操作）；右滑或点卡片收起；不做整行滑走删除。同一时刻只允许露出一条。备忘列表目前提供「设置分类」「已处理/恢复」两个按钮。
4. **登录态本地写入即同步，失败要有兜底**：登录后所有本地增删改（备忘保存/删除/已处理/延期、分类与标签增删改与排序）都会调用 `pushQuietly()` 上传；上传失败会持久化「待上传」标记，备忘列表顶部显示未同步提示条并可点击重试，进入列表时也会自动重试一次。
5. **同步进度按账号记住**：退出登录只清当前会话，不清各账号上次同步成功的 `revision`（见 `SessionStore` 的 `toolbox_sync_rev`）。同一账号重新登录且云端未变化时直接判定为已同步，不弹冲突弹窗。
6. **头像刷新**：进入「我的」时强制请求一次资料并校验头像（`If-Modified-Since` 条件请求，未变化时服务端返回 304 不重复下载）；首页与「我的」共用同一份缓存。

## 路线图

- [x] 空工程骨架 + 构建链路
- [x] 服务端 `apps/toolbox`（模型 / 接口 / 注册 / token refresh / 同步）
- [x] 首页小工具入口
- [x] 备忘记录（新增 / 列表 / 搜索 / 编辑 / 删除 / 分类 / 标签 / 分类与标签排序）
- [x] 提醒（AlarmManager 本地通知 + 权限引导 + 开机重排 + 通知内已处理/延期 + 同步到系统闹钟）
- [x] 月历 / 年历 / 近期提醒
- [x] 游客模式与登录模式（Room + 云端同步 + 冲突弹窗 + 失败重试提示）
- [x] 进阶：自然语言抽取（文本）、拍照识别（OCR）
- [ ] 微信小程序端
