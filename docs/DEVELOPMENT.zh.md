# Simplify

Android 记账 App，AI 后端位于 [`backend`](backend/README.md)。

## Android AI 接入

### 本机 Release 签名

`./gradlew :app:assembleRelease` 会从项目根目录的 `keystore.properties` 读取 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`。配置存在时生成已签名的 `app/build/outputs/apk/release/app-release.apk`；没有配置时只生成未签名包。

本机发布密钥在 `signing/simplify-release.p12`，密码在 `keystore.properties`；两者均被 Git 忽略，必须一起做离线备份，后续直接分发 APK 的更新应复用此密钥。公开证书与 Google 登录配置指引保存在 `signing/RELEASE-KEY-README.txt`。Release 使用新证书，需要在 Google Cloud 为 `com.simplify.app` 登记对应的 Release SHA-1；上架 Play App Signing 时还需登记 Play 的应用签名证书。

此 Release 签名与之前的 Debug 不同，不能直接覆盖 Debug 安装。卸载会清空本机 Room 数据；CSV 导出可保留记录，但当前 App 尚无 CSV 恢复入口。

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

已实现 TNG 通知自动记账、保存后的查看/撤销通知和七个桌面小组件，需要在手机授权并完成真实 TNG 通知验收。
预算 80% 提醒、周日支出摘要和保存付款后的即时通知均已接入本机通知；仍需手机授权与系统后台调度。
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

| 功能                                   | 用户关联                                                 | 后端连接与缺口                                                           |
| -------------------------------------- | -------------------------------------------------------- | ------------------------------------------------------------------------ |
| Google 登录、会话恢复、退出            | 使用 Supabase 用户 ID；实机待验收                        | Supabase Auth；公开 settings 端点确认 Google provider 已启用             |
| 交易新增、编辑、删除、撤销             | 当前用户的本机 Room                                      | 按需求只在本机保存                                                       |
| 月预算、分类限额、商户分类规则         | 当前用户的本机 Room                                      | 按需求只在本机保存                                                       |
| Summary、Spending、预算图表            | 根据当前用户本机账本计算                                 | 本地计算                                                                 |
| Ask AI、每周 AI insights               | 对话与分析缓存写入当前用户的 Room                        | 已接真实 AI 后端；后端仍待 JWT 校验和按用户配额；业务记录不保存 Supabase |
| 导入草稿、截图预填、跨页面提示         | 切换账户时统一清除，异步导入和 Toast 检查来源账户        | 仅内存暂存，不上传 Supabase                                              |
| 一句话记账、截图识别、PDF 识别         | 确认后写当前用户本机账本                                 | 已接三个真实识别接口；确认后的交易本机保存；PDF 和密码留在手机           |
| CSV 导出                               | 导出当前本机账本                                         | 本地导出，无云端文件存储需求；导出不是云同步                             |
| 80% 提醒、周日支出摘要                 | 当前用户 Room 中的预算、交易和提醒去重凭证               | 本机通知 + WorkManager 持久后台检查，不需要推送服务器                    |
| TNG 通知自动记账、记账提醒、七个小组件 | 按当前账户的本机账本显示；自动监听仅支持真实 Google 用户 | 本地严格解析，不上传通知文字；需要实机授权与验收                         |
| Delete all my data                     | 清当前用户本机账本、预算、规则、设置、AI 聊天和分析缓存  | 不会删除 Supabase Auth 用户；迟到的 AI 回复不能重新写回被清除的数据      |
| 旧测试账户资料、Demo                   | 本机资料或独立 Demo 数据库                               | 不会绑定或上传到新 Google 用户                                           |

后续可补 AI 接口的 JWT 校验和用户额度；不需要创建 Supabase 业务表。

## AI 密钥容错与流式聊天

- 后端读取最多 20 个 `OPEN_ROUTER_KEY_n`，从 `OPEN_ROUTER_KEY_INDEX` 指定位置开始。空值与重复密钥只尝试一次。遇到 401、402 或 429 时换下一个可用 Key；403 只在上游明确标记为 key_limit 时切换。400、普通 403、网络中断和服务器错误不轮转。
- 429 按 Retry-After（秒数或 HTTP 日期）冷却，缺省 60 秒。凭据或余额错误冷却五分钟。成功的备用 Key 在当前服务实例优先复用。每个请求最多遍历一轮已配置 Key，总请求期限 90 秒。所有 Key 冷却时立即返回可重试错误，不循环等待。
- 冷却与成功 Key 只保存在当前 Vercel 实例内。多个实例不共享状态，重启会重置。增加 Key 不会提高 OpenRouter 账户、模型或全局配额。
- 新版 Ask AI 通过 `/ask-stream` 接收真实模型文字片段。只流式输出消费解释；查询条件、记账草稿和操作预览仍等完整结构化校验通过。金额表格继续由手机计算。
- 输出开始前遇到凭据/限流错误可切 Key。已经向手机发送文字后不重新生成和拼接。必须收到完成事件才保存最终回答。停止会取消 HTTP 请求，半段输出不记为完成。解释失败时保留本机计算结果。
- 生产密钥只放 Vercel 敏感环境变量，APK 不包含 OpenRouter Key。

## 消费侦探和聊天助手

- Summary 的 Spending Detective 在手机上对比相邻两个七天区间。本月截至今天，历史月截至月末。点击 See changes & records 可按分类查看两段时间内的账单，再进入单笔详情。没有记录的一段不解读为节省。上期至少五笔时，标出达到上期中位数三倍且高出至少 RM20 的大额付款，最多展示三笔。点击 Ask AI 后才联网解释。
- Ask AI 先请求 `/intent` 解析时间、分类、商户和比较条件，再在当前用户本机账本查询。完整交易 ID 列表只保存在本机，回答里的 See payments 对应当前仍存在的记录。修改交易后历史回答保留原计算结果。新建会话不会继承旧条件。
- 可以依次尝试“这个月吃饭花了多少？”、“那上个月呢？”、“只算周末”。也可以问“过去半年最常去哪里吃饭？”或“收入减支出还剩多少？”。预算余量、已记录收支差额和实际储蓄分别处理。待付账单只按已配置且尚未确认的最近到期日估算。
- 聊天可提出新增交易、调整分类、设置未来商户规则、新增分类、设置本月预算或分类限额、新增月账单提醒、拆分一笔支出。先预览再确认。批量调分类限定 1–50 条已核实、未拆分支出。拆分必须精确等于原金额。没有 AI 删除或支付权限。
- 最新操作的 Undo 在本次打开的会话里有效。切换会话或重启后不能重新执行旧预览。已确认及撤销的状态与账本修改在同一个 Room 事务中保存，后续有人改过相关账单时会拒绝覆盖。
- Quick Add 一次识别 1–20 笔草稿。点选每笔可分别修改或移除，再点击 Review & Save 检查，最后 Confirm & save all 一次性写入。编辑原文会重新识别。
- 联网查询会发送当前问题、分类目录、相关筛选条件及所需统计。按问题可能包含商户、日期、较大支出和收入汇总。周报还会发本周最多 100 条样本和本机全量汇总。不会发送整段历史、账本行 ID、交易备注或原始通知。输入框里的文字会按原文提交。

## Room 中的 AI 数据

每位 Google 用户使用独立 SQLite 文件（按 Supabase 用户 ID 生成文件名）；同名不会共享，改名仍使用原账本。
`ai_conversations` 保存会话标题和时间，`ai_chat_turns` 按会话保存问题、结构化回答、时间、所属月份和请求状态。
AI 页顶部可打开聊天记录或新对话；历史支持按标题/问题搜索、重命名、删除和重新打开。
每次读取最近 100 轮，点击 Load earlier messages 可继续加载更早的记录，没有原来 200 轮的界面限制。
多行输入支持独立发送按钮与停止回答，未发送草稿在切换会话时保留；记录仅属于当前账户并保存在本机。
退出、重启后可以读取已保存的历史；未完成或失败的问题只显示手动重试，不会在打开页面时自动调用付费 AI。
`ai_insights` 按周和请求内容的 SHA-256 缓存分析：交易不变复用缓存，交易变化重新请求。
截图、PDF 和一句话记账仍经确认后保存为 `payments`；不额外保存原图、PDF、密码或未经确认的 AI 草稿。
账户库无损迁移到 v5；旧版聊天归入 Previous chats，不虚构旧记录日期。登录资料在应用 Room 库，认证令牌单独以 Keystore 加密保存。
AI 推理仍通过 Next.js / OpenRouter 联网执行，本机保存的是业务数据和返回结果。

## TNG 自动记账与桌面组件

登录真实 Google 账户后进入 Settings → Check setup：

1. 点击 Allow access，允许 Simplify 的通知读取权限；返回后打开 Auto-save expenses。
2. Android 13 及以上允许发送通知，才会显示保存后的 View / edit 与 Undo；拒绝提醒权限不会阻止已授权的自动保存。
3. 展开 More options 可管理付款提醒、测试提醒、TNG 通知和电池设置；确保 TNG 通知与 Simplify 后台运行已开启。
4. 在 Home screen shortcuts 中添加以下组件。不支持直接固定的桌面可长按桌面 → Widgets → Simplify。

| 组件             | 默认尺寸 | 用途                                           |
| ---------------- | -------- | ---------------------------------------------- |
| Quick add        | 2×1      | 一键打开记账                                   |
| Today            | 4×2      | 当日金额、笔数、添加和查看账单                 |
| TNG listener     | 4×1      | 真实权限与连接状态、Resume / Reconnect / Setup |
| Budget remaining | 4×2      | 本月剩余或超支金额、预算进度，点击打开预算     |
| This month       | 4×2      | 本月总支出及前三大支出分类                     |
| Recent payments  | 4×2      | 最新三笔付款，点击对应账单查看或编辑           |
| Money shortcuts  | 4×1      | 添加账单 / 打开 AI 聊天 / 打开预算             |

选择器使用独立的示例 `previewLayout` 和对应的 PNG `previewImage`，Android 15+ 也尝试发布 generated preview。
预览只包含示例数据；实际桌面组件显示当前账户的本机数据，退出后隐藏金额和账单。
账单、预算和账户变化时刷新；系统另外约每 30 分钟请求更新，跨日与后台刷新可能由 Android 延迟。
预览图可通过 `WidgetTest.pickerPreviewsRenderAllSevenActualWidgetLayouts` 从真实 RemoteViews 渲染，输出到 `app/build/reports/widget-previews/picker-*.png`。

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

## 预算提醒与周日摘要

预算页两个开关现在会控制实际通知，开关写入成功后才更新状态，写入失败显示保存错误。
它们只需要 Simplify 的发送通知权限，不要求 TNG 通知读取权限。

- Alert at 80%：按当月已记录支出与实际生效（含延续）的月预算计算，到达或超过 80% 后每月提醒一次。
  未设置月预算不提醒；明确设置为零且已有支出时提醒超支；调整预算或撤销后再次跨线不会在同月重复提醒。
- Sunday summary：手机本地时间周日 20:00 起，汇总本周一到当前时刻的支出、笔数和最高支出类别。
  后台任务延迟到周一时，汇总截止周日，排除周一支出；允许延迟到周一 20:00 之前，之后不补发旧周。
- 用户、交易、预算和开关变化触发本机检查；预算连续输入静默一秒后检查，避免对中间数字立即报警。
  WorkManager 每 15 分钟补充后台检查，进程关闭或重启后仍可调度，不需要网络或 AI。
  Android 省电、Doze 或强制停止可能延迟/阻止运行，因此周日时间是约定窗口，不是精确闹钟。
- 预算页明确显示通知被阻止，并提供授权入口；Android 13 及以上请求 POST_NOTIFICATIONS。
  “Budget at 80%” 和 “Sunday spending summary” 使用独立通知渠道，可以在系统设置分别关闭。
- 仅在通知接口接受发送后写入当前账户的 `budget_reminder_receipts`；拒绝权限或关闭渠道不消耗提醒名额。
  每月/每周去重凭证保留到清空该账户数据，进程重启不会重复提醒。通知内容在锁屏上隐藏金额。
- 点击月预算提醒打开 Budget，点击摘要打开 Spending；退出/换号会清除可见的预算通知，Demo 不发送真实提醒。

提醒凭证由 v3→v4 迁移添加；当前账户库为 v5，继续迁移聊天会话，不修改 Supabase 数据库。

## 全 App 复核（2026-12-04）

本次检查页面点击回调、导航、Room 写入、系统权限入口、七种组件和五个 AI 接口。已修复：

- 滚动区域延伸到底栏后面，导致部分按钮看得见却点不到；键盘弹出时全局导航栏也会覆盖聊天输入。现在内容裁剪在底栏上方，键盘打开时隐藏底部导航。
- Demo 自动监听设置中的多个步骤只推进展示状态，甚至显示虚构的测试成功。现在 Demo 与真实账户共用真实系统设置和七种组件入口，明确说明 Demo 不采集通知。
- 未授权时测试通知静默无效；未开启监听时 Reconnect 静默无效。现在测试入口请求通知权限，重连仅在具备条件时可点击。
- 导入草稿丢失、打开已不存在的账单时空白且没有退出入口。现在显示明确的恢复说明和返回按钮。
- PDF / 截图的文件名查询失去权限时发生未捕获异常。现在跳转失败恢复页，结束读取状态。
- 从周报询问上周时，跨月仍可能只携带本月账单。现在保存明确日期范围，提供该周总额和账单，不混用月预算额度；固定的 October 对比建议改为本月分析。
- AI 仍在回答时，其他页面发来的问题被直接丢弃。现在保留到输入框并提示等待或停止后发送。
- 快速记账把 `1,2` 等错误千分位静默解释为金额。现在拒绝错误格式。
- Android 15+ 组件预览发布原先仅由后台组件启动触发。现在正常启动 App 也会尝试发布示例预览。
- Android 16 模拟器无法运行旧版 Espresso；测试依赖已更新至 Espresso 3.7.0 / AndroidX JUnit 1.3.0。

验证结果：172 项 Android 单元 / Robolectric 测试通过；Android 16 模拟器 5 项设备测试通过（含 4 条完整交互流程）；后端 19 项契约测试、TypeScript 类型检查、ESLint 通过。Android Lint 为 0 错误，仍有非阻断警告；Debug 和 Release 构建通过。

模拟器实际验证了手动账单新增 / 编辑备注 / 删除、预算修改、聊天键盘不遮挡发送、历史重命名 / 删除和导入确认。PDF 选择与 CSV 导出验证系统文档入口，PDF 解锁与解析、CSV 内容另有自动测试。真实 MainActivity 冷启动成功，线上 `/health` 返回 `ok`。系统已注册七种组件，实际固定 Budget 组件后从示例 RM450 切换为 Demo 账本的 RM357.40。

验收范围与已知限制：

- AI 测试使用模拟模型或 MockWebServer；未执行付费模型全链路验收。线上健康检查只证明服务可达。
- Google 登录的 SDK 交换、nonce、令牌存储、账户隔离已有测试；真实账号授权和 Google 控制台 SHA 配置仍需手机验收。真实 TNG 通知、HONOR 限制设置和后台保活也需对应设备验收。
- CSV 系统保存位置的选择和完整写盘流程尚未在设备测试中覆盖；导出逻辑和格式已检查。
- 旧版历史记录只有回答内容。新版会按会话保存结构化查询范围，后端仍然无状态。
- 账单详情现已支持金额、商户、类型、分类、日期和备注编辑；详见下方记账流程更新。
- AI API 仍未校验 Supabase JWT 或按用户限额，公开发行前应补访问控制。Room 账本没有云端备份，这是当前产品设定。
- AI 自动对账、内部转账自动识别、订阅自动识别和月底预测尚未实现；本次已补手动交易类型与月度账单提醒，见下方更新。

## 记账流程更新（2026-12-04）

- 账户 Room 库升级为 v6，迁移保留旧账单、分类规则、预算和聊天。分类使用稳定字符串 ID，新增、改名、选图标、归档均保存在当前账户；记账、详情、导入、筛选、预算和统计共用分类目录。新建分类直接选中，保留当前输入。
- 账单支持 Expense / Income / Transfer。消费总额、预算、周报、预算通知和消费小组件只统计 Expense；账单列表显示三种类型及各自筛选合计。TNG 充值仍被忽略；无法判断是否内部转账的 DuitNow 转出标记为 Review type，用户在详情确认，不能仅凭转账通知可靠识别账户归属。
- 详情可编辑金额、商户、类型、分类、日期、备注。Record again 和常用模板预填今天的时间，进入表单后由用户确认保存，不会直接重复入账。
- Spending 的 Filters 支持起止日期（含边界）、任意分类、金额上下限和交易类型，可组合商户/备注搜索，并分别展示支出、收入、转账合计。
- 从账单详情保存常用模板或 Monthly bill，Spending → Templates & bills 管理。月度账单支持首个到期日、暂停/恢复、确认已付；确认与下次到期更新为同一事务，重复点击不重复记账。31 日在短月使用月末，之后恢复原日期。逾期确认登记今天一笔并移到下一个未来周期，不自动补记漏掉的月份。
- 到期日 09:00 后本机检查月度提醒，现有 WorkManager 每 15 分钟提供后台补充，通知去重、权限拒绝不消耗提醒、切换账户清除通知；系统省电/强制停止可能延迟提醒。Demo 不发送真实通知。提醒不会自动创建实际支出。
- Split saved expense 支持 2–20 个分类分项，所有金额必须大于零且精确等于原金额，原记录和分项在同一事务保存。分项共享 splitGroup；列表分别展示，消费总额保持不变，保存后的提示提供 Undo。拆分前需先保存其他编辑。
- 五个 AI API 接收当前账户分类目录；AI 返回稳定分类 ID，后端限制到允许的目录，归档分类仅用于历史分析。CSV 增加交易类型、分类 ID、分组 ID，避免导出时丢失新含义。账本仍仅存本机，不向 Supabase 保存账单。
