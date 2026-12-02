/** API v0 types derive from the same schemas used by the server. */
import type { z } from "zod";
import type * as schemas from "@/lib/api/schemas";

export type Category = z.infer<typeof schemas.categorySchema>;
export type Transaction = z.infer<typeof schemas.transactionSchema>;
export type AskRequest = z.infer<typeof schemas.askRequestSchema>;
export type AskResponse = z.infer<typeof schemas.askResponseSchema>;
export type InsightsRequest = z.infer<typeof schemas.insightsRequestSchema>;
export type InsightsResponse = z.infer<typeof schemas.insightsResponseSchema>;
export type ParseStatementResponse = z.infer<typeof schemas.statementResponseSchema>;
export type ParseReceiptResponse = Transaction;
export type QuickAddRequest = z.infer<typeof schemas.quickAddRequestSchema>;
export type QuickAddResponse = z.infer<typeof schemas.quickAddResponseSchema>;
