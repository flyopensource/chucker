# flyopensource Chucker 改造与接入

更新日期：2026-11-27

基于官方 4.4.0（`0e3061a58924119f90f777b5a2e9df3a87c503a7`）。原有包名保留，发布坐标改为 `com.github.flyopensource.chucker`，版本为 `4.4.0-fly.3`。

## 功能

- 请求列表左上角增加返回箭头；箭头和系统返回键优先恢复业务 App 的已有任务，无原任务时打开业务 App 启动页，避免退出后只回到系统桌面。

- 修复原来的“分享为 cURL”：完整引用 URL、方法、请求头和正文，多参数 URL 中的 `&` 不会被 shell 解释为命令分隔符。
- 请求详情菜单新增“复制 cURL”“复制响应结果”“复制 cURL＋响应结果”。复制操作直接写入手机剪贴板；原有分享仍使用系统分享选择器。
- 手机分享、手机复制、网页复制共用 cURL 生成逻辑；响应复制包含状态行、响应头和已采集正文。
- 增加显式启停的局域网 HTTP 服务，默认端口 8081，可在请求列表右上角菜单“HTTP 服务端口”中修改并保存；各 App 的设置相互独立。网页提供最近 50 条记录、总数、筛选、刷新及三种复制操作。
- 网页直接读取现有 Chucker Room 数据库，不重复抓包、不导出 HAR 临时文件、不新增 Android Service。
- 增加请求、响应正文截断标记。数据库从 11 升到 12，保留已有记录；旧记录的正文完整性标记为未知。

正文未完整采集、不能解码或压缩请求无法重建时，原有 cURL 分享及 cURL 复制会提示原因，不导出看似完整的命令。独立响应复制仍可使用，并注明正文缺失、截断或历史完整性未知。

## 接入

通过 JitPack 使用版本标签 `4.4.0-fly.3`。仓库中的 `jitpack.yml` 指定 JDK 21，仅发布 `library` 与 `library-no-op` 两个模块。

在 `settings.gradle.kts` 的依赖仓库中加入：

```kotlin
exclusiveContent {
    forRepository {
        maven { url = uri("https://jitpack.io") }
    }
    filter { includeGroup("com.github.flyopensource.chucker") }
}
```

业务项目使用以下坐标，且不要同时引入官方坐标：

```kotlin
debugImplementation("com.github.flyopensource.chucker:library:4.4.0-fly.3")
"alphaImplementation"("com.github.flyopensource.chucker:library:4.4.0-fly.3")
```

release 可保持不引入抓包库。如果共享代码直接调用 Chucker API，可按上游机制使用同版本 `library-no-op`；该产物没有 HTTP 服务依赖或网页资源。

现有 ChuckerCollector、保留期、脱敏和 OkHttp 网络拦截器接入方式不变。抓包开关及持久化状态由 App 管理，网络拦截器仍按开关决定是否采集。

```kotlin
// 开启抓包时调用；仅传入 applicationContext。
val started = Chucker.startWebServer(applicationContext) // 使用已保存端口，初始为 8081
// 需要避让其他调试工具的端口时，可明确传入端口。
// Chucker.startWebServer(applicationContext, 8082)

val status = Chucker.webServerStatus()
// status.running：是否正在监听
// status.addresses：当前可访问的局域网 URL；无局域网接口时为空
// status.error：最近一次启动失败原因

// 关闭抓包时调用；关闭监听端口，保留已采集记录。
Chucker.stopWebServer()
```

修改端口时，运行中的 HTTP 服务会重启；关闭时仅保存设置，不自动开放端口。端口范围为 1–65535；占用或无权限绑定时在对话框中提示，可重新填写，网络采集仍可用。显式传入端口的 API 调用只覆盖当次启动；希望使用页面保存值的 App 应省略端口参数。

启动、停止操作幂等。服务已经运行时重复启动复用已有实例和端口。端口占用时返回 false，并通过 status.error 返回错误，不影响网络采集。库加载或创建拦截器不会自动开放端口。

App 进程启动时自行读取已保存的抓包开关，开启时恢复服务；进程结束后服务结束。显示访问地址的界面应重新读取状态，以反映 Wi-Fi 或有线接口变化。

局域网服务只支持读取页面与记录；沿用客户端局域网/回环限制、Host/Origin 校验、禁止缓存及页面安全策略。网页使用电脑剪贴板，保留普通 HTTP 下的复制回退。网页读取的是选中记录的快照，列表刷新后重新选择可查看最新响应。

## 本地构建与验证

使用 JDK 21、Android SDK 36 和仓库 Gradle wrapper，产物仍输出 Java 17 字节码。当前 UI 依赖 Material 1.14.0，接入应用的最低 Android API 为 23。`local.properties` 设置本机 `sdk.dir`。

```sh
./gradlew :library:testDebugUnitTest :library:assembleRelease \
  :library-no-op:assembleRelease apiCheck \
  :library:lintDebug :library:detekt :library:ktlintCheck :library-no-op:ktlintCheck
```

shell 回归测试使用本机 Bash、Zsh 与 cURL，仅向本地 MockWebServer 发送测试请求。覆盖原有分享、手机剪贴板、请求参数转义、JSON Content-Type、正文完整性、数据库升级、最近记录查询、HTTP 路由及启停。

网页 DOM 测试可单独运行，不需要向项目引入完整前端工程：

```sh
CHUCKER_WEB_TEST_DIR="$(mktemp -d)"
npm install --prefix "$CHUCKER_WEB_TEST_DIR" jsdom@26.1.0
NODE_PATH="$CHUCKER_WEB_TEST_DIR/node_modules" node scripts/test-lan-viewer.cjs
```

本地 Maven 验证可运行：

```sh
./gradlew :library:publishReleasePublicationToMavenLocal \
  :library-no-op:publishReleasePublicationToMavenLocal
```

仅本地消费时，可为该 group 配置受限的 mavenLocal 仓库。公开分发使用明确的版本标签；可在 [JitPack](https://jitpack.io/#flyopensource/chucker/4.4.0-fly.3) 查看远程构建状态，不将本地构建结果视为远程发布验证。

## 验证范围

已通过单元测试、库构建、API 一致性及静态检查，并通过网页 DOM 测试。测试仅使用通用示例数据和回环地址上的测试服务器，不依赖业务服务或真实设备。

手机和局域网电脑的端到端行为需要在接入应用后验证，单元测试与 AAR 构建不能代替实机验收。
