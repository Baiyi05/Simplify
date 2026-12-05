import { z } from "zod";

export const categorySchema = z.string().regex(/^[A-Za-z0-9_-]{1,80}$/);
export const categoriesSchema = z.array(z.object({ id: categorySchema, name: z.string().trim().min(1).max(40), enabled: z.boolean().optional() }).strict()).max(100)
  .refine(rows => new Set(rows.map(row => row.id)).size === rows.length, "Duplicate category id");
export const defaultCategoryIds = ["Food", "Transport", "Toll", "Shopping", "Bills", "Other"];
export function allowedCategories(options?: z.infer<typeof categoriesSchema>, includeDisabled = false) {
  const ids = options?.length ? options.filter(row => includeDisabled || row.enabled !== false).map(row => row.id) : defaultCategoryIds;
  return z.enum([...new Set([...ids, "Other"])] as [string, ...string[]]);
}
const money = z.number().finite().min(0).max(1_000_000_000);
const label = z.string().trim().min(1).max(240);
const date = z.iso.date();
export const transactionSchema = z.object({
  date, merchant: label, amount: money, category: categorySchema,
}).strict();

export const scopeSchema = z.object({
  start: date, end: date, compareStart: date.nullable(), compareEnd: date.nullable(),
  category: categorySchema.nullable(), merchant: label.nullable(),
  days: z.enum(["all", "weekend", "weekday"]),
  metric: z.enum(["spend", "income", "net", "saving", "months", "visits", "dayTypes", "overview"]),
  selectedOnly: z.boolean(),
}).strict();
export const actionSchema = z.object({
  instruction: z.string().min(1).max(4000).optional(),
  type: z.enum(["categorize", "rule", "category", "budget", "bill", "split", "add", "clarify"]),
  target: categorySchema.nullable(), name: label.nullable(), amount: money.nullable(), due: date.nullable(),
  parts: z.array(z.object({ category: categorySchema, amount: money }).strict()).max(20),
}).strict();
export const intentRequestSchema = z.object({
  multi_action: z.boolean().optional(), question: z.string().trim().min(1).max(4000), today: date, earliest: date,
  categories: categoriesSchema, previous: scopeSchema.partial({ compareStart: true, compareEnd: true, category: true, merchant: true }).optional(),
}).strict();
const change = z.object({ name: label, current: money, previous: money, delta: z.number().finite() }).strict();
const comparison = z.object({
  current: money, previous: money, payments: z.int().nonnegative(), previousPayments: z.int().nonnegative(),
  categories: z.array(change).max(100), merchants: z.array(change).max(10),
  unusual: z.array(transactionSchema).max(3).optional(), largest: z.array(transactionSchema).max(3), month: z.string().max(7), monthSpent: money, budget: money.optional(),
}).strict();

export const askRequestSchema = z.object({
  question: z.string().trim().min(1).max(4000),
  month: z.string().regex(/^\d{4}-(0[1-9]|1[0-2])$/),
  budget: money, spent: money, days_left: z.number().int().min(0).max(31),
  budget_set: z.boolean().optional(),
  categories: categoriesSchema.optional(),
  by_category: z.array(z.object({ category: categorySchema, spent: money, limit: money, limit_set: z.boolean().optional() }).strict()).max(100)
    .refine(rows => new Set(rows.map(row => row.category)).size === rows.length, "Duplicate category"),
  facts: z.string().max(16000).optional(), records: z.int().nonnegative().optional(),
  recent: z.array(transactionSchema).max(500),
}).strict();
export const askResponseSchema = z.object({
  answer: z.string().min(1).max(6000), highlight: z.string().max(300),
  table: z.array(z.object({ label, value: money }).strict()).max(12),
  based_on: z.number().int().nonnegative(),
}).strict();

export const insightsRequestSchema = z.object({
  comparison: comparison.optional(), week_start: date, transactions: z.array(transactionSchema).max(1000), categories: categoriesSchema.optional(),
}).strict();
export const insightsResponseSchema = z.object({
  notes: z.array(z.object({ category: categorySchema, text: z.string().min(1).max(1000) }).strict()).max(12),
}).strict();

export const statementResponseSchema = z.object({
  transactions: z.array(transactionSchema).max(1000),
  needs_review: z.array(z.object({
    date, merchant: label, amount: money, reason: z.string().min(1).max(200),
  }).strict()).max(1000),
}).strict();
export const statementTextRequestSchema = z.object({ text: z.string().trim().min(1), categories: categoriesSchema.optional() }).strict();
// Null means the file is unreadable, not a statement, or missing required evidence.
export const statementExtractionSchema = z.object({ result: statementResponseSchema.nullable() }).strict();
export const receiptExtractionSchema = z.object({ result: transactionSchema.nullable() }).strict();

export const quickAddRequestSchema = z.object({
  batch: z.boolean().optional(), text: z.string().trim().min(1).max(4000), now: z.iso.datetime({ offset: true }),
  categories: categoriesSchema.optional(),
}).strict();
export const quickAddResponseSchema = z.object({
  amount: money, merchant: z.string().max(240), when: z.iso.datetime({ offset: true }),
  category: categorySchema, note: z.string().max(2000),
  missing: z.array(z.enum(["amount", "merchant", "when", "category"])).max(4),
}).strict();
