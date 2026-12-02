# Simplify backend

Next.js App Router + TypeScript，无状态后端，接口契约来自根目录 [API.md](../API.md)。
交易保存在手机 Room 数据库；每次请求独立，不在后端保存文件或会话。

## 启动

建议使用 Node.js 24，与本次开发和验证环境一致。

```powershell
cd backend
npm ci
# 新机器首次配置：Copy-Item .env.example .env.local，然后填写密钥
npm run dev -- --hostname 0.0.0.0
```

健康检查：`GET http://localhost:3000/health`。
Android 模拟器的 `AI_BASE_URL` 使用 `http://10.0.2.2:3000`；真机使用电脑局域网 IP。
当前代码尚未修改 Android 端的网络接入配置。

## 模型配置

`.env.local` 中已配置：

```dotenv
OPENROUTER_MODEL="google/gemini-3.5-flash-lite"
OPENROUTER_VISION_MODEL="google/gemini-3.5-flash-lite"
OPEN_ROUTER_KEY_INDEX="1"
```

- 问答、周报、快捷记账使用 Flash Lite。
- 付款截图使用 Flash Lite 视觉输入；PDF 先用 unpdf 在本地提取文字，再使用文本模型整理交易，避免原生文件上传的账户余额门槛。视觉模型单独配置，方便日后升级。
- 可通过这两个模型变量更换模型；替代模型需支持 tool calling 和结构化输出，视觉模型还需支持图片。
- 保留 `OPEN_ROUTER_KEY_1` 至 `OPEN_ROUTER_KEY_20`，按索引选择一个密钥，不自动轮换。
- 密钥只在服务端加载；`.env.local` 已被 Git 忽略。不要使用 `NEXT_PUBLIC_` 前缀或放入 Android 工程。

每次请求创建 Deep Agents 实例，通过 LangChain `ChatOpenRouter` 调用模型。
模型端使用简化的原生 JSON Schema 约束输出结构，服务端再用完整 Zod schema 校验日期、金额、分类和数组大小。90 秒超时，不自动重试付费请求。普通请求输出上限 2048 token，PDF 根据提取文字长度设置 2048 至 8000 token。超长或过于复杂的 PDF 应先拆分后上传；响应截断时返回 502。
内置虚拟文件系统只存在于请求内存中，不配置持久化后端。

截至 2026-12-02，OpenRouter 标准价每百万输入/输出 token：
Flash Lite 为 $0.30/$2.50，Flash 为 $1.50/$9.00；实际费用以账户账单为准。
来源：[Flash Lite](https://openrouter.ai/google/gemini-3.5-flash-lite)、
[Flash](https://openrouter.ai/google/gemini-3.5-flash)、
[PDF 输入](https://openrouter.ai/docs/guides/overview/multimodal/pdfs)。

## 五个业务接口

路径直接位于根目录，均为 `POST`，与 API.md 保持一致。

| 路径 | 输入 | 返回与行为 |
| --- | --- | --- |
| `/ask` | JSON：question、month、budget、spent、days_left、by_category、recent | answer、highlight、table、based_on；服务端计算余额，based_on 为本次 recent 条数，月度合计以传入 totals 为准 |
| `/insights` | JSON：week_start、transactions | notes；仅分析 week_start 起七天内的数据，无记录直接返回空数组且不调用 AI |
| `/quick-add` | JSON：text、now（需带时区） | amount、merchant、when、category、note、missing |
| `/parse-statement` | JSON：`text`（手机端解锁脱敏后的交易文字）；也支持 multipart `file`，未加密 TNG PDF | transactions、needs_review；仅提取支出，模糊商家放入 needs_review |
| `/parse-receipt` | multipart：`image`，PNG/JPEG/WebP | date、merchant、amount、category；无法识别必要字段返回 422 |

JSON 请求限制 1 MiB，账单 text 最多 80,000 字符。multipart 单文件限制 4 MiB，检查 MIME 和文件签名；其 PDF 最多 20 页、不支持加密或扫描件。Android 会先在手机上解锁加密账单，然后发送脱敏文字，因此可使用 JSON 路径。
不得额外上传钱包 ID、电话号码或完整通知文本。JSON 拒绝契约之外的字段。
手机端在上传图片/PDF 前应遮盖不需要的个人标识；图片和 PDF 提取出的文字会发送给 OpenRouter 和模型提供方，PDF 文件本身不会上传给它们。服务器会过滤常见钱包/账户/电话标题行和电话格式，但不能保证识别所有个人标识。

快捷记账对于未知金额使用 0、未知商家使用空字符串、未知分类使用 Other，
并在 missing 标记对应字段。无时间信息时使用 now 占位并标记 when；
只有日期或“早上”等模糊时间时使用该日 00:00:00 并标记 when。
客户端应先让用户确认 missing 字段，再保存交易。

示例：

```powershell
$payload = @{
  text = "Lunch RM 12.50 at Test Cafe on 24 November 2026 at 12:00"
  now = "2026-11-24T13:00:00+08:00"
} | ConvertTo-Json
Invoke-RestMethod http://localhost:3000/quick-add -Method Post -ContentType application/json -Body $payload

curl.exe -F "file=@C:\path\statement.pdf" http://localhost:3000/parse-statement
curl.exe -F "image=@C:\path\receipt.png" http://localhost:3000/parse-receipt
```

## 错误响应

统一格式：`{"error":{"code":"INVALID_REQUEST","message":"..."}}`。
所有业务响应使用 `Cache-Control: no-store`，不向客户端返回原始模型错误或密钥。

| HTTP | 含义 |
| --- | --- |
| 400 | JSON、字段、日期或 multipart 不合法 |
| 413 | 请求/上传文件过大 |
| 415 | 不支持的 Content-Type 或文件格式 |
| 422 | 无法读取的文件、缺少必要付款信息、非目标文档 |
| 502 | 模型调用失败，或响应不符合契约 |
| 503 | 服务端模型/密钥未配置 |
| 504 | 模型调用超时或请求已取消 |

OpenRouter 额度不足、认证失败和上游限流统一返回 502，不切换到其他密钥。
当前版本供本地联调；公开部署前需接入用户认证、限流及账户费用控制。

## 验证

`npm ci` 会运行 `scripts/fix-langgraph-esm.mjs`，为当前 LangGraph SDK 内置依赖补回
缺失的 ESM 元数据；不会覆盖已存在的包声明。Next.js 同时将这些声明纳入函数打包，
避免 Vercel 禁用自动模块识别时出现运行错误。

```powershell
npm test
npm run lint
npm run typecheck
npm run build
npm start
```

`npm test` 使用模拟 OpenRouter 响应，不读取真实密钥、不联网、不消耗额度。
测试经过真实 Deep Agents 和 LangChain 转换链，检查 JSON Schema、模型选择、
本地 PDF 提取、图片请求格式、周边界过滤、字段校验、上传限制和错误脱敏。
模拟测试不证明模型的 OCR 或记账分类准确率，真实文件仍需人工确认提取结果。
