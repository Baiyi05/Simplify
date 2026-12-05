# Simplify AI API (v0)
The five original endpoints accept an optional account category catalogue. The intent endpoint requires the catalogue. JSON requests use
`categories: [{"id":"custom_<uuid>","name":"Pet care","enabled":true}]`; receipt/PDF
multipart requests use an optional `categories` JSON text field alongside the file.
Maximum 100 unique IDs (1–80 letters/digits/underscore/hyphen), names 1–40 characters.
Category values in transactions and AI results are stable IDs, not display names.
Without a catalogue, the six built-in IDs remain the default. Disabled categories
may appear in historical analysis but cannot be assigned by AI to new transactions.
Spending excludes income and internal transfers. Net queries can include aggregate
income. Transaction IDs, action confirmation, undo state and chat history stay on the device.

Base URL: BuildConfig.AI_BASE_URL. All JSON. The app stores everything in SQLite (Room);
the backend is stateless — every request carries the data it needs.
Never send wallet ID, phone number or full notification text.

POST /intent (query planning and change proposals)
Send question, today, earliest, categories and optional previous scope. The inclusive
scope has start/end, compareStart/compareEnd, category, merchant, days
(all/weekend/weekday), metric (spend/income/net/saving/months/visits/dayTypes/overview)
and selectedOnly. The phone supplies prior IDs locally and validates the result.
An optional action may propose add, categorize, rule, category, budget, bill or split.
Unknown or ambiguous edits require clarification. There is no remote write endpoint.
The user must confirm the preview. The app rechecks affected records transactionally
and refuses stale confirmations and destructive undo after later edits.

POST /ask-stream (new Android narrative)
Accepts the /ask request with facts and records required. Returns text/event-stream
with data JSON events: start; delta with text; done with response (AskResponse).
A sanitized error event terminates failed output. No action execution is streamed.
Heartbeat comments are allowed. Clients must require done and verify the final text.
Cancellation aborts the upstream call. Partial output is never replayed on another Key.

POST /ask (Ask AI)
New Android versions send facts and records with recent=[] after querying the full
account on the phone. Facts can contain totals, grouping labels, comparison deltas,
largest expenses and possible outliers. The model supplies narrative only. The phone
renders amounts and linked rows. The original request remains valid.
req: {"question":"Can I afford a RM 150 concert ticket?","month":"2026-11","budget":1200,"spent":842.60,"days_left":6,
      "by_category":[{"category":"Food","spent":312.40,"limit":400}],
      "recent":[{"date":"2026-11-24","merchant":"Mamak Ali Corner","amount":6.50,"category":"Food"}]}
res: {"answer":"Tight, but yes. ...","highlight":"about RM 17","table":[{"label":"Food & mamak","value":312.40}],"based_on":46}

POST /insights (Last week)
Optional comparison contains current/previous totals and counts, category/merchant
changes, largest and unusual payments, month, monthSpent and optional budget.
Totals include all matching rows. The transaction sample is capped at 100.
Unusual flags require five prior payments, at least 3x the prior median and RM20
above it. They are prompts to review recorded spending.
req: {"week_start":"2026-11-16","transactions":[...same shape as recent...]}
res: {"notes":[{"category":"Toll","text":"Toll on 20 Nov: RM 28.80"}]}

POST /parse-statement — two request options, same response:
  a) JSON (what the app sends): Content-Type: application/json
     req: {"text":"Date Status Transaction Type Description Amount (RM) Balance (RM)
18/10/2026 Success Payment Grab 16.50 120.00
..."}
     TNG statement PDFs are password-protected, so the app opens the PDF on the phone, keeps only
     the transaction lines, removes name, wallet ID and phone number ("[removed]"), and sends that
     text. The PDF and its password never leave the phone. Max 80,000 characters.
     400 INVALID_REQUEST if "text" is missing or empty; 413 if too long; 422 UNREADABLE_FILE if no
     transactions can be found in the text.
  b) multipart "file", an unlocked TNG PDF (curl / testing). A locked PDF returns 422.
res: {"transactions":[{"date":"2026-11-19","merchant":"7-Eleven Jalan SS15","amount":8.90,"category":"Food"}],
      "needs_review":[{"date":"2026-11-20","merchant":"DUITNOW QR 88213","amount":35.00,"reason":"merchant_unclear"}]}

POST /parse-receipt (multipart "image", payment screenshot)
res: {"date":"...","merchant":"...","amount":0,"category":"..."}

POST /quick-add ("Say it like a text")
With batch=true returns {items:[...]} containing 1–20 drafts, each with the fields
below and kind (Expense/Income/Transfer). Missing amounts block confirmation.
Omit batch for the original single-item contract.
req: {"text":"teh tarik + roti canai 6.50 at mamak this morning","now":"2026-11-24T10:00:00+08:00"}
res: {"amount":6.50,"merchant":"Mamak","when":"2026-11-24T08:42:00+08:00","category":"Food","note":"teh tarik + roti canai","missing":[]}

Errors: HTTP 4xx/5xx → the "Couldn't reach Simplify AI" / "Couldn't read file" screens.
Categories: Food, Transport, Toll, Shopping, Bills, Other.

Optional budget flags: /ask accepts budget_set (defaults to true for older clients).
Each by_category row may include limit_set (also defaults to true).
false means no budget/limit has been configured; its numeric zero is only a placeholder,
and must not be interpreted as overspending or a spending allowance of zero.
