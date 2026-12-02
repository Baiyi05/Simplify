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

上传最大 4 MiB，截图支持 PNG/JPEG/WebP；PDF 限制见后端说明。
网络操作在后台执行，取消协程会取消对应 HTTP 请求。
截图返回的日期会保留并进入确认表单；没有时间时以 00:00 占位，用户可修改。
金额缺失时留空，保留已手动编辑的字段。

当前交易仓库、预算和演示日期仍沿用现有 demo 数据；本次接入没有迁移 Room。
单元测试使用本地 MockWebServer，不调用付费 AI。
