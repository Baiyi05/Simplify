# Simplify

Android 记账 App，AI 后端位于 [`backend`](backend/README.md)。

## Android AI 接入

默认使用真实后端 `https://simplify-backend-six.vercel.app/`，包括预算问答、
每周分析、自然语言记账、PDF 导入和付款截图识别。
APK 仅包含公开后端地址，OpenRouter 密钥保留在 Vercel。

使用 JDK 21 和 Android SDK 构建、测试：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

构建纯离线演示版：

```powershell
.\gradlew.bat :app:assembleDebug -PuseFakeAi=true
```

可通过 `-PaiBaseUrl=https://your-backend.example/` 更换真实后端地址。
设置中的 Demo data / AI offline 开关仍可模拟失败，关闭后使用已选后端。
真实网络错误不会自动退回假数据；Ask 页在用户提问或点击建议后才请求真实 API。

手机读取的文件最大 4 MiB，截图支持 PNG/JPEG/WebP。账单 PDF 在手机端打开、解锁和脱敏，
仅发送交易文字（最多 80,000 字符）；密码和 PDF 不上传。后端也保留 multipart PDF 接口用于测试。
网络操作在后台执行，取消协程会取消对应 HTTP 请求。
截图返回的日期会保留并进入确认表单；没有时间时以 00:00 占位，用户可修改。
金额缺失时留空，保留已手动编辑的字段。

交易、预算、分类规则、Ask AI 对话和每周分析缓存使用当前账户的 Room / SQLite 数据库。
Supabase 只负责 Google 身份认证，不保存这些业务数据；演示账户独立保存演示数据和演示日期。
单元测试使用本地 MockWebServer，不调用付费 AI。

## 功能状态

已接通：真实 AI 五个接口、账户 Room 存储、预算、导出、交易增删改和撤销、
手机端解锁与脱敏账单。付款与批量导入在数据库写入成功后才提示完成。
未设置预算与零预算分开传给 AI；周报说明会跟随交易更新。

Google 登录代码已接入 Android Credential Manager 和 Supabase Auth，需要在手机完成真实账户验收。
令牌由 Android Keystore 加密并保存在不参与备份的目录，Supabase SDK 负责会话恢复和刷新。
正式 Google 账户的 Room 文件以 Supabase 用户 ID 区分，改名不会换账本，同名用户不会共用账本。
旧测试账户仍是本机资料，不会自动认领为真实 Google 账户；其数据保留在旧文件中。

已实现 TNG 通知自动记账、保存后的查看/撤销通知和三个桌面小组件，需要在手机授权并完成真实 TNG 通知验收。
尚未开放：80% 预算提醒和每周通知发送；保存付款后的即时通知已经实现。
演示账户仍可使用，开发时可以显式传入 `-PuseFakeAuth=true` 测试模拟登录。
已保存的旧测试账户数据保留，但显示为本机资料，不代表已通过 Google 验证。

## Google 登录配置与验收

项目使用公开的 Supabase Project URL、publishable key 和 Google Web Client ID。
可用 Gradle 属性 `SUPABASE_URL`、`SUPABASE_PUBLISHABLE_KEY`、`GOOGLE_WEB_CLIENT_ID` 覆盖默认项目。
Google Android Client ID 配在 Google Cloud / Supabase 后台，Android 代码请求令牌时使用 Web Client ID。
不要把 Google Client Secret、service_role 或 sb_secret key 写进 APK。

后台配置：Google provider 启用；Client IDs 中 Web ID 在前，Android ID 在后；nonce 检查保持开启。
当前 Android OAuth 客户端 ID 为 `791818620495-ra9lug4kbso7vd58vvvm5vd6ssnj8csm.apps.googleusercontent.com`。
Google Android OAuth 包名应为 `com.simplify.app`，签名 SHA-1 必须与安装包一致。
本机 Debug SHA-1 为 `1A:6A:CF:6D:9F:B2:E9:68:62:81:CF:90:0F:A9:94:EF:FF:ED:9A:B9`。
其他开发者的 Debug 签名、Release 和 Play App Signing 签名需单独登记。
Google Audience 在 Testing 时，将测试邮箱加入 Test users。

实机验收：登录后出现真实名称；重启仍恢复账户；退出后回到 Welcome；取消选账户不显示登录失败。
换另一个 Google 用户应看到独立空账本；再切回原用户应保留原账本。
按产品要求，账单、预算和 AI 历史仅保存在本机，不实现 Supabase 业务数据同步；卸载后没有云端恢复。

参考：[Supabase Google 登录](https://supabase.com/docs/guides/auth/social-sign-in/auth-google)。

## 用户与后端连接检查（2026-12-03）

| 功能 | 用户关联 | 后端连接与缺口 |
| --- | --- | --- |
| Google 登录、会话恢复、退出 | 使用 Supabase 用户 ID；实机待验收 | Supabase Auth；公开 settings 端点确认 Google provider 已启用 |
| 交易新增、编辑、删除、撤销 | 当前用户的本机 Room | 按需求只在本机保存 |
| 月预算、分类限额、商户分类规则 | 当前用户的本机 Room | 按需求只在本机保存 |
| Summary、Spending、预算图表 | 根据当前用户本机账本计算 | 本地计算 |
| Ask AI、每周 AI insights | 对话与分析缓存写入当前用户的 Room | 已接真实 AI 后端；后端仍待 JWT 校验和按用户配额；业务记录不保存 Supabase |
| 导入草稿、截图预填、跨页面提示 | 切换账户时统一清除，异步导入和 Toast 检查来源账户 | 仅内存暂存，不上传 Supabase |
| 一句话记账、截图识别、PDF 识别 | 确认后写当前用户本机账本 | 已接三个真实识别接口；确认后的交易本机保存；PDF 和密码留在手机 |
| CSV 导出 | 导出当前本机账本 | 本地导出，无云端文件存储需求；导出不是云同步 |
| 80% 提醒、每周通知偏好 | 偏好按本机账户保存 | 没有通知发送、后台调度或推送注册 |
| TNG 通知自动记账、记账提醒、三个小组件 | 按当前真实 Google 用户的本机账户保存；权限与连接状态来自系统 | 本地严格解析，不上传通知文字；需要实机授权与验收 |
| Delete all my data | 清当前用户本机账本、预算、规则、设置、AI 聊天和分析缓存 | 不会删除 Supabase Auth 用户；迟到的 AI 回复不能重新写回被清除的数据 |
| 旧测试账户资料、Demo | 本机资料或独立 Demo 数据库 | 不会绑定或上传到新 Google 用户 |

后续可补 AI 接口的 JWT 校验和用户额度，以及预算提醒、每周通知；不需要创建 Supabase 业务表。

## Room 中的 AI 数据

每位 Google 用户使用独立 SQLite 文件（按 Supabase 用户 ID 生成文件名）；同名不会共享，改名仍使用原账本。
`ai_chat_turns` 保存问题、结构化回答、时间、所属月份和请求状态，界面恢复最近 200 轮对话。
退出、重启后可以读取已保存的历史；未完成或失败的问题只显示手动重试，不会在打开页面时自动调用付费 AI。
`ai_insights` 按周和请求内容的 SHA-256 缓存分析：交易不变复用缓存，交易变化重新请求。
截图、PDF 和一句话记账仍经确认后保存为 `payments`；不额外保存原图、PDF、密码或未经确认的 AI 草稿。
账户库从 v1 无损迁移到 v2；登录资料在应用 Room 库，认证令牌单独以 Keystore 加密保存。
AI 推理仍通过 Next.js / OpenRouter 联网执行，本机保存的是业务数据和返回结果。

## TNG 自动记账与桌面组件

登录真实 Google 账户后进入 Settings → Check setup：

1. 点击 Allow access，允许 Simplify 的通知读取权限；返回后打开 Auto-save expenses。
2. Android 13 及以上允许发送通知，才会显示保存后的 View / edit 与 Undo；拒绝提醒权限不会阻止已授权的自动保存。
3. 展开 More options 可管理付款提醒、测试提醒、TNG 通知和电池设置；确保 TNG 通知与 Simplify 后台运行已开启。
4. 选择添加 Quick add（2×1）、Today（4×2）或 TNG listener（4×1）。不支持直接固定的桌面可长按桌面 → Widgets → Simplify。

监听器只处理包名 `my.com.tngdigital.ewallet` 的非汇总、非持续通知，其他 App（包括 Simplify 自己的提醒）立即忽略。
按用户提供的 “DuitNow Transfer is successful! / You have successfully transferred RM 29.42 to …” 模板，
本地提取金额与收款人；也支持严格匹配的英文付款成功模板。默认分类 Other，已保存的商户规则优先；DuitNow 转账附加转账备注。
失败、待处理、到账、退款、充值、验证码、未知格式和金额不明确的通知不会自动记账。
通知原文、钱包号和手机号不写入数据库，也不发送给 AI；Room 只保存交易和去重用的哈希/付款 ID/时间。

交易与去重凭证在同一个 SQLite 事务提交后才发送提醒；撤销保留去重凭证，系统重发同一事件不会恢复已撤销的交易。
事件由通知 key、原始事件时间、金额和收款人生成指纹；不同时间的同额付款仍是独立事件。
切换用户会设置并持久化新的监听时间窗口，旧用户留下的通知和通知按钮不能操作新账户。
暂停/退出/清空数据后停止记录；重新启用从新的时间窗口开始。库从 v1/v2 无损升级到 v3。

Quick add 直接打开记账表单；Today 显示当前账户今日支出并提供 Add / View；Listener 按状态提供 Set up / Resume / Reconnect。
Resume 只恢复当前账户已授权的自动保存；Reconnect 调用 Android `requestRebind`，实际连接成功以系统回调为准。
交易、用户或监听状态变化会刷新组件；系统定期更新最短 30 分钟，日期变化后的空闲刷新可能有延迟。
退出会隐藏组件金额，演示账户明确标记 DEMO。

重新连接仅检查当前仍可见、15 分钟内、且在本次用户登录及开启自动保存之后的通知；不能恢复已被划掉的历史。
测试通知只验证 Simplify 自己的提醒权限，不冒充 TNG、不新增交易。真实捕获需等待一次正常 TNG 付款通知验收。
Android、厂商省电限制或 TNG 未发出通知都可能导致无法捕获，遗漏记录可用账单导入补充。

## 本地运行与手机测试

用 Android Studio 打开项目根目录，等待 Gradle Sync。Gradle JDK 选择 Android Studio 自带的 JBR 21。

- 电脑：在 Device Manager 创建 Android 模拟器（API 26 以上），选择该设备，点击 Run ▶。
- USB 手机：开启开发者选项和 USB 调试，用数据线连接电脑，在手机允许调试；在 Android Studio 设备列表选手机，点击 Run ▶。
- Wi-Fi 手机（Android 11 以上）：电脑与手机连接同一 Wi-Fi；手机开启开发者选项 → 无线调试；Android Studio 选择 Pair Devices Using Wi-Fi，用二维码或配对码配对，再选择手机点击 Run ▶。

Run 会自动构建、安装并启动调试版，无需手动导出或传送 APK。后续修改后再次 Run；兼容的修改也可用 Apply Changes。
如果手机已有不同签名的版本，直接更新可能失败；不要为排障直接卸载，先导出需要保留的本机账本。

PowerShell 命令行构建与检查：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
# 手机或模拟器连接后，直接安装调试版
.\gradlew.bat :app:installDebug
```

TNG 页面验收：使用真实 Google 账户进入 Settings → Check setup；确认默认只显示两步设置与状态。
授权后返回页面，开启 Auto-save expenses，等待 Ready for your next payment。
展开 More options，检查提醒、测试提醒、排障入口与桌面组件；折叠后这些控件应隐藏。
在窄屏、系统大字体下检查文字换行、按钮和滚动，底部 Done 应始终可操作。
Test reminder 仅测试 Simplify 提醒，不新增支出。完整自动记账需在装有 TNG 的真机上等待一次正常付款通知，检查账本与查看/撤销操作。
Demo 账户使用独立的演示设置流程，不用于验收真实监听。

官方步骤：[真机 USB / Wi-Fi 调试](https://developer.android.com/studio/run/device)、[模拟器运行](https://developer.android.com/studio/run/emulator)。
