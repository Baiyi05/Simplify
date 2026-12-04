# Simplify AI API (v0)
All five endpoints accept an optional account category catalogue. JSON requests use
`categories: [{"id":"custom_<uuid>","name":"Pet care","enabled":true}]`; receipt/PDF
multipart requests use an optional `categories` JSON text field alongside the file.
Maximum 100 unique IDs (1–80 letters/digits/underscore/hyphen), names 1–40 characters.
Category values in transactions and AI results are stable IDs, not display names.
Without a catalogue, the six built-in IDs remain the default. Disabled categories
may appear in historical analysis but cannot be assigned by AI to new transactions.
The client sends expense transactions only for spending/budget analysis; income and
internal transfers are kept locally and excluded from spending totals.

Base URL: BuildConfig.AI_BASE_URL. All JSON. The app stores everything in SQLite (Room);
the backend is stateless — every request carries the data it needs.
Never send wallet ID, phone number or full notification text.

POST /ask (Ask AI)
req: {"question":"Can I afford a RM 150 concert ticket?","month":"2026-11","budget":1200,"spent":842.60,"days_left":6,
      "by_category":[{"category":"Food","spent":312.40,"limit":400}],
      "recent":[{"date":"2026-11-24","merchant":"Mamak Ali Corner","amount":6.50,"category":"Food"}]}
res: {"answer":"Tight, but yes. ...","highlight":"about RM 17","table":[{"label":"Food & mamak","value":312.40}],"based_on":46}

POST /insights (Last week)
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
req: {"text":"teh tarik + roti canai 6.50 at mamak this morning","now":"2026-11-24T10:00:00+08:00"}
res: {"amount":6.50,"merchant":"Mamak","when":"2026-11-24T08:42:00+08:00","category":"Food","note":"teh tarik + roti canai","missing":[]}

Errors: HTTP 4xx/5xx → the "Couldn't reach Simplify AI" / "Couldn't read file" screens.
Categories: Food, Transport, Toll, Shopping, Bills, Other.

Optional budget flags: /ask accepts budget_set (defaults to true for older clients).
Each by_category row may include limit_set (also defaults to true).
false means no budget/limit has been configured; its numeric zero is only a placeholder,
and must not be interpreted as overspending or a spending allowance of zero.
