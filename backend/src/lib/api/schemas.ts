import { z } from "zod";

export const categorySchema = z.enum(["Food", "Transport", "Toll", "Shopping", "Bills", "Other"]);
const money = z.number().finite().min(0).max(1_000_000_000);
const label = z.string().trim().min(1).max(240);
const date = z.iso.date();
export const transactionSchema = z.object({
  date, merchant: label, amount: money, category: categorySchema,
}).strict();

export const askRequestSchema = z.object({
  question: z.string().trim().min(1).max(4000),
  month: z.string().regex(/^\d{4}-(0[1-9]|1[0-2])$/),
  budget: money, spent: money, days_left: z.number().int().min(0).max(31),
  budget_set: z.boolean().optional(),
  by_category: z.array(z.object({ category: categorySchema, spent: money, limit: money, limit_set: z.boolean().optional() }).strict()).max(6)
    .refine(rows => new Set(rows.map(row => row.category)).size === rows.length, "Duplicate category"),
  recent: z.array(transactionSchema).max(500),
}).strict();
export const askResponseSchema = z.object({
  answer: z.string().min(1).max(6000), highlight: z.string().max(300),
  table: z.array(z.object({ label, value: money }).strict()).max(12),
  based_on: z.number().int().nonnegative(),
}).strict();

export const insightsRequestSchema = z.object({
  week_start: date, transactions: z.array(transactionSchema).max(1000),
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
export const statementTextRequestSchema = z.object({ text: z.string().trim().min(1) }).strict();
// Null means the file is unreadable, not a statement, or missing required evidence.
export const statementExtractionSchema = z.object({ result: statementResponseSchema.nullable() }).strict();
export const receiptExtractionSchema = z.object({ result: transactionSchema.nullable() }).strict();

export const quickAddRequestSchema = z.object({
  text: z.string().trim().min(1).max(4000), now: z.iso.datetime({ offset: true }),
}).strict();
export const quickAddResponseSchema = z.object({
  amount: money, merchant: z.string().max(240), when: z.iso.datetime({ offset: true }),
  category: categorySchema, note: z.string().max(2000),
  missing: z.array(z.enum(["amount", "merchant", "when", "category"])).max(4),
}).strict();
