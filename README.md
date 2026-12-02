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
真实网络错误不会自动退回假数据；Ask 页的首次概览也从真实 API 获取。

手机读取的文件最大 4 MiB，截图支持 PNG/JPEG/WebP。账单 PDF 在手机端打开、解锁和脱敏，
仅发送交易文字（最多 80,000 字符）；密码和 PDF 不上传。后端也保留 multipart PDF 接口用于测试。
网络操作在后台执行，取消协程会取消对应 HTTP 请求。
截图返回的日期会保留并进入确认表单；没有时间时以 00:00 占位，用户可修改。
金额缺失时留空，保留已手动编辑的字段。

交易和预算使用当前账户的 Room 数据库；演示账户独立保存演示数据和演示日期。
单元测试使用本地 MockWebServer，不调用付费 AI。

## 功能状态

已接通：真实 AI 五个接口、账户 Room 存储、预算、导出、交易增删改和撤销、
手机端解锁与脱敏账单。付款与批量导入在数据库写入成功后才提示完成。
未设置预算与零预算分开传给 AI；周报说明会跟随交易更新。

尚未开放：真实 Google OAuth、通知自动记账、桌面小组件、80% 提醒和每周通知发送。
这些功能不能当作已完成；正式构建不会模拟 Google 登录成功，也不会显示虚假的通知捕获状态。
演示账户仍可使用，开发时可以显式传入 `-PuseFakeAuth=true` 测试模拟登录。
已保存的旧测试账户数据保留，但显示为本机资料，不代表已通过 Google 验证。
