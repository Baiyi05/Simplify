import { test, afterEach, mock } from "node:test";
import assert from "node:assert/strict";
import { intent, ask, insights, quickAdd, parseStatement, parseReceipt } from "../src/lib/api/handlers.ts";
import { resetKeyPoolForTests, withOpenRouterKey } from "../src/lib/ai/keys.ts";
import { askStream } from "../src/lib/ai/stream.ts";
import { statementPdf } from "./fixtures.mjs";
import { execFileSync } from "node:child_process";

process.env.OPEN_ROUTER_KEY_1 = "test-key-never-sent-to-network";
process.env.OPEN_ROUTER_KEY_INDEX = "1";
process.env.OPENROUTER_MODEL = "google/gemini-3.5-flash-lite";
process.env.OPENROUTER_VISION_MODEL = "google/gemini-3.5-flash-lite";
afterEach(() => { mock.restoreAll(); resetKeyPoolForTests(); for (let i=2;i<=20;i++) delete process.env[`OPEN_ROUTER_KEY_${i}`]; });

test("agent SDK loads with Lambda-style module detection disabled", () => {
  execFileSync(process.execPath, ["--no-experimental-detect-module", "--input-type=module", "-e", "await import('deepagents')"], {
    cwd: new URL("../", import.meta.url), stdio: "pipe", timeout: 30_000, windowsHide: true,
  });
});

const transaction = { date: "2026-11-19", merchant: "Mamak", amount: 6.5, category: "Food" };
const budget = { question: "Can I afford RM 150?", month: "2026-11", budget: 1200, spent: 842.6,
  days_left: 6, by_category: [{ category: "Food", spent: 312.4, limit: 400 }], recent: [transaction] };
const jsonRequest = body => new Request("http://localhost/", {
  method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body),
});
const uploadRequest = (field, bytes, type, filename = "private-name") => {
  const form = new FormData();
  form.set(field, new File([bytes], filename, { type }));
  return new Request("http://localhost/", { method: "POST", body: form });
};
const pdf = statementPdf();
const png = Buffer.from("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aT1cAAAAASUVORK5CYII=", "base64");

function provider(result, inspect = () => {}) {
  let calls = 0;
  mock.method(globalThis, "fetch", async (url, options) => {
    assert.equal(String(url), "https://openrouter.ai/api/v1/chat/completions");
    const body = JSON.parse(options.body);
    inspect(body);
    calls++;
    assert.ok(calls <= 2, "Unexpected agent loop");
    return Response.json({ id: "test", model: body.model, choices: [{
      index: 0, finish_reason: "stop", message: { role: "assistant", content: JSON.stringify(result) },
    }], usage: { prompt_tokens: 10, completion_tokens: 10, total_tokens: 20 } });
  });
  return () => calls;
}

test("quick-add uses account categories and preserves their stable ids", async () => {
  const output = { amount: 12.5, merchant: "Pet shop", when: "2026-12-04T12:00:00+08:00", category: "custom_pets", note: "pet food", missing: [] };
  provider(output, body => {
    const payload = JSON.parse(body.messages.at(-1).content);
    assert.equal(payload.categories[0].name, "Pet care");
  });
  const response = await quickAdd(jsonRequest({ text: "pet food 12.50", now: output.when,
    categories: [{ id: "custom_pets", name: "Pet care", enabled: true }] }));
  assert.equal(response.status, 200);
  assert.equal((await response.json()).category, "custom_pets");
});

test("AI cannot assign an archived or invented category", async () => {
  provider({ amount: 12.5, merchant: "Pet shop", when: "2026-12-04T12:00:00+08:00", category: "custom_pets", note: "food", missing: [] });
  assert.equal((await quickAdd(jsonRequest({ text: "food 12.50", now: "2026-12-04T12:00:00+08:00",
    categories: [{ id: "custom_pets", name: "Pet care", enabled: false }] }))).status, 502);
});

test("receipt uploads accept a bounded category catalogue", async () => {
  provider({ result: { ...transaction, category: "custom_pets" } }, body => {
    assert.match(JSON.stringify(body.messages), /Pet care/);
  });
  const form = new FormData();
  form.set("image", new File([png], "receipt.png", { type: "image/png" }));
  form.set("categories", JSON.stringify([{ id: "custom_pets", name: "Pet care" }]));
  const response = await parseReceipt(new Request("http://localhost/", { method: "POST", body: form }));
  assert.equal(response.status, 200);
  assert.equal((await response.json()).category, "custom_pets");
});

test("custom categories can be analysed, while duplicate ids are rejected", async () => {
  provider({ answer: "Pet care RM 6.50.", highlight: "RM 6.50", table: [], based_on: 1 });
  const categories = [{ id: "custom_pets", name: "Pet care", enabled: false }];
  assert.equal((await ask(jsonRequest({ ...budget, categories, by_category: [], recent: [{ ...transaction, category: "custom_pets" }] }))).status, 200);
  assert.equal((await ask(jsonRequest({ ...budget, categories: [...categories, ...categories] }))).status, 400);
});

test("ask uses native structured output and counts actual supplied records", async () => {
  const calls = provider({ answer: "RM 357.40 remains.", highlight: "RM 357.40", table: [], based_on: 99 }, body => {
    assert.equal(body.model, process.env.OPENROUTER_MODEL);
    assert.equal(body.response_format.type, "json_schema");
    assert.equal(body.provider.require_parameters, true);
    assert.doesNotMatch(JSON.stringify(body.response_format), /"maxItems"|"minimum"|"format"/);
  });
  const response = await ask(jsonRequest(budget));
  assert.equal(response.status, 200);
  assert.equal((await response.json()).based_on, 1);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.equal(calls(), 1);
});

test("insights excludes transactions outside the seven-day window", async () => {
  provider({ notes: [{ category: "Food", text: "Food RM 6.50." }] }, body => {
    const payload = JSON.parse(body.messages.at(-1).content);
    assert.equal(payload.transactions.length, 1);
    assert.equal(payload.transactions[0].date, "2026-11-19");
  });
  const response = await insights(jsonRequest({ week_start: "2026-11-16", transactions: [
    transaction, { ...transaction, date: "2026-11-23" }, { ...transaction, date: "2026-11-15" },
  ] }));
  assert.equal(response.status, 200);
  assert.equal((await response.json()).notes.length, 1);
});

test("empty week does not call the paid model", async () => {
  mock.method(globalThis, "fetch", () => { throw new Error("Must not call AI"); });
  const response = await insights(jsonRequest({ week_start: "2026-11-16", transactions: [] }));
  assert.deepEqual(await response.json(), { notes: [] });
});

test("quick-add preserves timezone and marks unknown fields", async () => {
  const output = { amount: 0, merchant: "Mamak", when: "2026-11-24T00:00:00+08:00", category: "Food", note: "roti", missing: ["amount", "when"] };
  provider(output);
  const response = await quickAdd(jsonRequest({ text: "roti at mamak this morning", now: "2026-11-24T10:00:00+08:00" }));
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), output);
});

test("PDF is extracted locally and only text reaches OpenRouter", async () => {
  provider({ result: { transactions: [transaction], needs_review: [] } }, body => {
    assert.equal(body.model, process.env.OPENROUTER_MODEL);
    assert.equal(body.plugins, undefined);
    assert.match(body.messages.at(-1).content, /2026-11-19 Test Cafe Debit RM 12.50/);
    assert.doesNotMatch(JSON.stringify(body), /file_data|private-name/);
  });
  const response = await parseStatement(uploadRequest("file", pdf, "application/pdf"));
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { transactions: [transaction], needs_review: [] });
});

test("receipt reaches OpenRouter as an image and returns the API contract", async () => {
  provider({ result: transaction }, body => {
    assert.equal(body.model, process.env.OPENROUTER_VISION_MODEL);
    assert.equal(body.messages.at(-1).content[0].image_url.url, `data:image/png;base64,${png.toString("base64")}`);
  });
  const response = await parseReceipt(uploadRequest("image", png, "image/png"));
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), transaction);
});

test("unreadable files return 422", async () => {
  provider({ result: null });
  assert.equal((await parseReceipt(uploadRequest("image", png, "image/png"))).status, 422);
  assert.equal((await parseStatement(uploadRequest("file", pdf, "application/pdf"))).status, 422);
});

test("invalid JSON, dates, categories and extra private fields are rejected before AI", async () => {
  mock.method(globalThis, "fetch", () => { throw new Error("Must not call AI"); });
  const malformed = new Request("http://localhost/", { method: "POST", headers: { "Content-Type": "application/json" }, body: "{" });
  assert.equal((await ask(malformed)).status, 400);
  for (const invalid of [{ ...budget, phone: "private" }, { ...budget, spent: -1 },
    { ...budget, recent: [{ ...transaction, date: "2026-02-30" }] },
    { ...budget, recent: [{ ...transaction, category: "Unknown" }] }]) {
    assert.equal((await ask(jsonRequest(invalid))).status, 400);
  }
  assert.equal((await quickAdd(jsonRequest({ text: "food", now: "2026-11-24T10:00:00" }))).status, 400);
});

test("wrong media types, forged files, empty/missing/duplicate files are rejected", async () => {
  mock.method(globalThis, "fetch", () => { throw new Error("Must not call AI"); });
  assert.equal((await ask(new Request("http://localhost/", { method: "POST", body: "{}" }))).status, 415);
  assert.equal((await parseReceipt(uploadRequest("image", pdf, "image/png"))).status, 415);
  assert.equal((await parseStatement(uploadRequest("file", "not a pdf", "application/pdf"))).status, 415);
  assert.equal((await parseStatement(uploadRequest("file", "", "application/pdf"))).status, 400);
  assert.equal((await parseReceipt(uploadRequest("file", png, "image/png"))).status, 400);
  const form = new FormData();
  form.append("image", new File([png], "a.png", { type: "image/png" }));
  form.append("image", new File([png], "b.png", { type: "image/png" }));
  assert.equal((await parseReceipt(new Request("http://localhost/", { method: "POST", body: form }))).status, 400);
});

test("oversize chunked requests and uploaded files are rejected", async () => {
  const request = new Request("http://localhost/", { method: "POST", headers: { "Content-Type": "application/json" },
    body: new ReadableStream({ start(controller) { controller.enqueue(new Uint8Array(1024 * 1024 + 1)); controller.close(); } }), duplex: "half" });
  assert.equal((await ask(request)).status, 413);
  assert.equal((await parseStatement(uploadRequest("file", Buffer.alloc(4 * 1024 * 1024 + 1), "application/pdf"))).status, 413);
});

test("upstream failures and invalid AI responses are sanitized", async () => {
  mock.method(globalThis, "fetch", async () => Response.json({ error: { message: "secret-key private-finances", code: 401 } }, { status: 401 }));
  const response = await ask(jsonRequest(budget));
  assert.equal(response.status, 503);
  assert.doesNotMatch(await response.text(), /secret-key|private-finances/);
  mock.restoreAll();
  resetKeyPoolForTests();
  provider({ answer: "missing required fields" });
  assert.equal((await ask(jsonRequest(budget))).status, 502);
});

test("missing configuration returns 503", async () => {
  const previous = process.env.OPEN_ROUTER_KEY_1;
  delete process.env.OPEN_ROUTER_KEY_1;
  try { assert.equal((await ask(jsonRequest(budget))).status, 503); }
  finally { process.env.OPEN_ROUTER_KEY_1 = previous; }
});

test("broken or blank PDFs fail locally before calling the model", async () => {
  mock.method(globalThis, "fetch", () => { throw new Error("Must not call AI"); });
  assert.equal((await parseStatement(uploadRequest("file", Buffer.from("%PDF-broken"), "application/pdf"))).status, 422);
  assert.equal((await parseStatement(uploadRequest("file", statementPdf([""]), "application/pdf"))).status, 422);
});

test("PDF identity headers are removed from text sent upstream", async () => {
  provider({ result: { transactions: [transaction], needs_review: [] } }, body => {
    const text = body.messages.at(-1).content;
    assert.doesNotMatch(text, /SECRET-WALLET|0123456789/);
    assert.match(text, /Test Cafe/);
  });
  const bytes = statementPdf(["Touch n Go eWallet Statement", "Wallet ID: SECRET-WALLET", "Phone: 0123456789", "2026-11-19 Test Cafe RM 12.50"]);
  assert.equal((await parseStatement(uploadRequest("file", bytes, "application/pdf"))).status, 200);
});

test("statement accepts the phone's redacted JSON text without uploading a PDF", async () => {
  const text = "Date Description Amount (RM)\n2026-11-19 Test Cafe 12.50";
  provider({ result: { transactions: [transaction], needs_review: [] } }, body => {
    assert.equal(body.messages.at(-1).content, text);
    assert.doesNotMatch(JSON.stringify(body), /file_data/);
  });
  const response = await parseStatement(jsonRequest({ text }));
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { transactions: [transaction], needs_review: [] });
});

test("statement JSON rejects missing, empty, oversized and extra private fields before AI", async () => {
  mock.method(globalThis, "fetch", () => { throw new Error("Must not call AI"); });
  for (const input of [{}, { text: " " }, { text: 12 }, { text: "test", password: "secret" }]) {
    assert.equal((await parseStatement(jsonRequest(input))).status, 400);
  }
  assert.equal((await parseStatement(jsonRequest({ text: "a".repeat(80_001) }))).status, 413);
});

test("statement JSON without recognized transactions returns 422", async () => {
  provider({ result: { transactions: [], needs_review: [] } });
  assert.equal((await parseStatement(jsonRequest({ text: "No transactions here" }))).status, 422);
});

test("unset budget does not create a zero-budget remaining allowance", async () => {
  provider({ answer: "Set a budget to assess affordability.", highlight: "", table: [], based_on: 1 }, body => {
    const data = JSON.parse(body.messages.at(-1).content);
    assert.equal(data.budget_set, false);
    assert.equal(data.remaining_budget, null);
    assert.equal(data.daily_remaining_budget, null);
  });
  const response = await ask(jsonRequest({ ...budget, budget: 0, budget_set: false,
    by_category: [{ category: "Food", spent: 12.5, limit: 0, limit_set: false }] }));
  assert.equal(response.status, 200);
});

const scope = { start: "2026-11-01", end: "2026-11-24", compareStart: null, compareEnd: null,
  category: "Food", merchant: null, days: "all", metric: "spend", selectedOnly: false };
const query = { question: "只算周末", today: "2026-11-24", earliest: "2026-09-01", categories: [], previous: scope };
test("follow-up sends structured filters without chat messages or row identifiers", async () => {
  provider({ ...scope, days: "weekend" }, body => assert.deepEqual(JSON.parse(body.messages.at(-1).content), query));
  assert.equal((await (await intent(jsonRequest(query))).json()).days, "weekend");
  assert.equal((await intent(jsonRequest({ ...query, previous: { ...scope, ids: [42] } }))).status, 400);
});
test("invalid or half-specified date comparisons are rejected", async () => {
  provider({ ...scope, compareEnd: "2026-10-01" });
  assert.equal((await intent(jsonRequest(query))).status, 502);
});
test("aggregate answer uses full local count even without recent rows", async () => {
  provider({ answer: "Result", based_on: 0, highlight: "", table: [] });
  const result = await ask(jsonRequest({ ...budget, recent: [], facts: "Food RM 420", records: 501 }));
  assert.equal((await result.json()).based_on, 501);
});
test("batch preserves order, type, and repeated purchases", async () => {
  const item = { amount: 6.5, merchant: "Breakfast", when: "2026-11-24T10:00:00+08:00", category: "Food", note: "", missing: [], kind: "Expense" };
  const items = [item, item, { ...item, kind: "Income", amount: 100 }, { ...item, kind: "Transfer", amount: 20 }];
  provider({ items });
  const res = await quickAdd(jsonRequest({ batch: true, text: "four items", now: item.when }));
  assert.deepEqual(await res.json(), { items });
});
test("comparison is available even when this week has no rows", async () => {
  const comparison = { current: 0, previous: 50, payments: 0, previousPayments: 2,
    categories: [{ name: "Food", current: 0, previous: 50, delta: -50 }], merchants: [], largest: [], month: "2026-11", monthSpent: 50 };
  const notes = [{ category: "Food", text: "No entries this week" }];
  provider({ notes }, body => assert.deepEqual(JSON.parse(body.messages.at(-1).content).comparison, comparison));
  const res = await insights(jsonRequest({ week_start: "2026-11-16", transactions: [], comparison }));
  assert.deepEqual(await res.json(), { notes });
});

test("intent only proposes an allowlisted change and rejects unknown targets", async () => {
  const action = { type: "categorize", target: "Shopping", name: null, amount: null, due: null, parts: [] };
  provider({ ...scope, selectedOnly: true, action });
  const response = await intent(jsonRequest({ ...query, question: "把刚才那些改成购物" }));
  assert.deepEqual((await response.json()).action, action);
  mock.restoreAll();
  provider({ ...scope, action: { ...action, target: "not_in_catalogue" } });
  assert.equal((await intent(jsonRequest(query))).status, 502);
});

test("intent cannot output SQL or destructive operations", async () => {
  provider({ ...scope, action: { type: "delete", target: null, name: null, amount: null, due: null, parts: [] } });
  assert.equal((await intent(jsonRequest(query))).status, 502);
});
test("combined budget and breakfast retain both actions with isolated extraction text", async () => {
 const actions = [
 {type:"budget", target:"Food", amount:1200, name:null,due:null,parts:[],instruction:"Set food budget RM1200"},
 {type:"add", target:null,amount:null,name:null,due:null,parts:[],instruction:"Breakfast today RM10"}
 ];
 provider({...scope,action:null,actions});
 const res=await intent(jsonRequest({...query,multi_action:true,question:"Help me add a 1200 food budget, and breakfast cost 10rm"}));
 assert.deepEqual((await res.json()).actions,actions);
 mock.restoreAll();
 provider({...scope,action:null,actions});
 const old=await intent(jsonRequest({...query,question:"budget and breakfast"}));
 assert.equal((await old.json()).action.type,"clarify");
});

test("structured request switches from key 1 to key 2 on 429 and cools key 1", async () => {
  process.env.OPEN_ROUTER_KEY_2 = "second-test-key";
  const used = [];
  mock.method(globalThis, "fetch", async (_, options) => {
    used.push(options.headers.Authorization ?? options.headers.authorization);
    if (used.length === 1) return Response.json({error:{code:429,message:"private"}},{status:429,headers:{"Retry-After":"120"}});
    return Response.json({id:"ok",choices:[{index:0,finish_reason:"stop",message:{role:"assistant",content:JSON.stringify({answer:"ok",highlight:"",table:[],based_on:1})}}]});
  });
  assert.equal((await ask(jsonRequest(budget))).status,200);
  assert.equal((await ask(jsonRequest(budget))).status,200);
  assert.deepEqual(used,["Bearer test-key-never-sent-to-network","Bearer second-test-key","Bearer second-test-key"]);
});
test("pool skips missing duplicate keys and remembers Retry-After, exhausted keys return 429", async () => {
  process.env.OPEN_ROUTER_KEY_2=process.env.OPEN_ROUTER_KEY_1;
  process.env.OPEN_ROUTER_KEY_3="third-test-key";
  const used=[];
  const signal=new AbortController().signal;
  const work=async key=>{used.push(key);throw {status:429,headers:{"Retry-After":"120"}}};
  await assert.rejects(()=>withOpenRouterKey(signal,work),e=>e.status===429);
  await assert.rejects(()=>withOpenRouterKey(signal,work),e=>e.status===429);
  assert.equal(used.length,2);
  mock.method(Date,"now",()=>Date.parse("2100-01-01T00:00:00Z"));
  await assert.rejects(()=>withOpenRouterKey(signal,work));
  assert.equal(used.length,4);
});
test("401 and 402 switch key, 400, ordinary 403, network errors and cancelled requests do not",async()=>{
 for(const status of [401,402,400,403,500,undefined]){
   resetKeyPoolForTests();
   process.env.OPEN_ROUTER_KEY_2="second-test-key";
   let calls=0;
   const work=async()=>{if(++calls===1)throw {status};return "ok"};
   if([401,402].includes(status)) assert.equal(await withOpenRouterKey(new AbortController().signal,work),"ok");
   else await assert.rejects(()=>withOpenRouterKey(new AbortController().signal,work));
   assert.equal(calls,[401,402].includes(status)?2:1);
 }
 const abort=new AbortController();abort.abort();
 let calls=0;
 await assert.rejects(()=>withOpenRouterKey(abort.signal,async()=>{calls++}));
 assert.equal(calls,0);
});

const aggregate = {...budget,facts:"Food RM420; dates 2026-11-01 through 2026-11-24",records:501,recent:[]};
function token(text,reason=null){return "data: "+JSON.stringify({choices:[{index:0,delta:{content:text},finish_reason:reason}]})+"\n\n"}
function upstreamSse(parts){
 return new Response(parts.join(""),{headers:{"Content-Type":"text/event-stream"}});
}
test("stream emits real deltas before provider finishes, preserves Unicode and uses full local count",async()=>{
 let release;const gate=new Promise(resolve=>{release=resolve});
 const encoder=new TextEncoder();
 mock.method(globalThis,"fetch",async(_,options)=>{
   assert.equal(JSON.parse(options.body).stream,true);
   return new Response(new ReadableStream({
     async start(c){
       const bytes=encoder.encode(": comment\n\n"+token("餐饮")+"data: ");
       c.enqueue(bytes.slice(0,42));c.enqueue(bytes.slice(42,bytes.length-1));c.enqueue(bytes.slice(bytes.length-1));
       await gate;
       c.enqueue(encoder.encode(JSON.stringify({choices:[{delta:{content:" RM420"},finish_reason:"stop"}]})+"\n\ndata: [DONE]\n\n"));c.close();
     }
   }),{headers:{"Content-Type":"text/event-stream"}});
 });
 const res=await askStream(jsonRequest(aggregate));
 assert.match(res.headers.get("content-type"),/text\/event-stream/);
 const reader=res.body.getReader(),decoder=new TextDecoder();let received="";
 try {
   for(let i=0;i<5&&!received.includes("delta");i++)received+=decoder.decode((await reader.read()).value);
   assert.match(received,/餐饮/);
 } finally {release()}
 while(true){const {done,value}=await reader.read();if(done)break;received+=decoder.decode(value)}
 assert.match(received,/"type":"done"/);
 assert.match(received,/"based_on":501/);
 assert.match(received,/餐饮 RM420/);
});
test("stream retries a failed key before output but never replays after partial output",async()=>{
 process.env.OPEN_ROUTER_KEY_2="second-test-key";let calls=0;
 mock.method(globalThis,"fetch",async()=>{
  if(++calls===1)return Response.json({error:{code:429}},{status:429});
  return upstreamSse([token("Hello"),token("","stop"),"data: [DONE]\n\n"]);
 });
 const res=await askStream(jsonRequest(aggregate));
 assert.match(await res.text(),/"type":"done"/);assert.equal(calls,2);
 resetKeyPoolForTests();mock.restoreAll();calls=0;
 mock.method(globalThis,"fetch",async()=>{
  calls++;
  return upstreamSse([token("Partial"),'data: {"error":{"code":429,"message":"secret-key"}}\n\n']);
 });
 const interrupted=await (await askStream(jsonRequest(aggregate))).text();
 assert.match(interrupted,/"type":"error"/);assert.doesNotMatch(interrupted,/"type":"done"|secret-key/);assert.equal(calls,1);
});
test("truncated streams never produce done and invalid requests never call provider",async()=>{
 mock.method(globalThis,"fetch",async()=>upstreamSse([token("Partial")]));
 const text=await (await askStream(jsonRequest(aggregate))).text();
 assert.match(text,/"type":"error"/);assert.doesNotMatch(text,/"type":"done"/);
 mock.restoreAll();mock.method(globalThis,"fetch",()=>{throw Error("must not run")});
 assert.equal((await askStream(jsonRequest(budget))).status,400);
});
test("legacy intent clients receive a single action in the legacy field", async () => {
  const action = { type: "budget", target: "Food", amount: 1200, name: null, due: null, parts: [] };
  provider({ ...scope, action: null, actions: [action] });
  const response = await intent(jsonRequest(query));
  const result = await response.json();
  assert.deepEqual(result.action, action);
  assert.equal(result.actions, undefined);
});
