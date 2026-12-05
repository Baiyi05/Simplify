package com.simplify.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.simplify.app.data.model.Category
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM categories ORDER BY rowid") fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories ORDER BY rowid") suspend fun categories(): List<CategoryEntity>
    @Upsert suspend fun putCategory(category: CategoryEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun seedCategories(categories: List<CategoryEntity>)
    @Query("DELETE FROM category_limits WHERE category = :id AND limitSen IS NULL") suspend fun deleteEmptyLimits(id: String)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteUnusedCategory(id: String)
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("SELECT * FROM payment_templates ORDER BY intervalMonths DESC, nextDate, title") fun observeTemplates(): Flow<List<PaymentTemplateEntity>>
    @Query("SELECT * FROM payment_templates ORDER BY nextDate") suspend fun templates(): List<PaymentTemplateEntity>
    @Query("SELECT * FROM payment_templates WHERE id = :id") suspend fun template(id: String): PaymentTemplateEntity?
    @Upsert suspend fun putTemplate(template: PaymentTemplateEntity)
    @Query("DELETE FROM payment_templates WHERE id = :id") suspend fun deleteTemplate(id: String)
    @Query("DELETE FROM payment_templates") suspend fun clearTemplates()
    @Query("SELECT * FROM payments WHERE splitGroup = :group") suspend fun splitParts(group: String): List<PaymentEntity>
    @Query("SELECT c.*, (SELECT COUNT(*) FROM ai_chat_turns t WHERE t.conversationId = c.id) AS turnCount, (SELECT question FROM ai_chat_turns t WHERE t.conversationId = c.id ORDER BY t.rowid DESC LIMIT 1) AS lastQuestion FROM ai_conversations c ORDER BY c.updatedAtMillis DESC, c.rowid DESC")
    fun observeConversations(): Flow<List<AiConversationSummary>>
    @Query("SELECT c.*, (SELECT COUNT(*) FROM ai_chat_turns t WHERE t.conversationId = c.id) AS turnCount, (SELECT question FROM ai_chat_turns t WHERE t.conversationId = c.id ORDER BY t.rowid DESC LIMIT 1) AS lastQuestion FROM ai_conversations c ORDER BY c.updatedAtMillis DESC, c.rowid DESC")
    suspend fun conversations(): List<AiConversationSummary>
    @Query("SELECT * FROM ai_conversations WHERE id = :id") suspend fun conversation(id: String): AiConversationEntity?
    @Insert suspend fun insertConversation(conversation: AiConversationEntity)
    @Query("UPDATE ai_conversations SET updatedAtMillis = :time WHERE id = :id") suspend fun touchConversation(id: String, time: Long)
    @Query("UPDATE ai_conversations SET title = :title WHERE id = :id") suspend fun renameConversation(id: String, title: String)
    @Query("DELETE FROM ai_chat_turns WHERE conversationId = :id") suspend fun deleteConversationTurns(id: String)
    @Query("DELETE FROM ai_conversations WHERE id = :id") suspend fun deleteConversation(id: String)
    @Query("DELETE FROM ai_conversations") suspend fun clearConversations()
    @Query("SELECT * FROM ai_chat_turns WHERE conversationId = :id ORDER BY rowid DESC LIMIT :limit")
    fun observeConversationTurns(id: String, limit: Int): Flow<List<AiChatTurnEntity>>
    @Query("SELECT * FROM ai_chat_turns WHERE conversationId = :id ORDER BY rowid DESC LIMIT :limit")
    suspend fun conversationTurns(id: String, limit: Int): List<AiChatTurnEntity>
    @Query("SELECT DISTINCT conversationId FROM ai_chat_turns WHERE question LIKE :pattern ESCAPE '\\' UNION SELECT id FROM ai_conversations WHERE title LIKE :pattern ESCAPE '\\'")
    suspend fun searchConversations(pattern: String): List<String>
    @Query("UPDATE ai_chat_turns SET status = 'stopped' WHERE id = :id AND status = 'pending'") suspend fun interruptChat(id: String)
    @Query("SELECT * FROM budget_reminder_receipts WHERE `key` = :key") suspend fun reminderReceipt(key: String): BudgetReminderReceipt?
    @Insert suspend fun insertReminderReceipt(receipt: BudgetReminderReceipt)
    @Query("DELETE FROM budget_reminder_receipts") suspend fun clearReminderReceipts()
    @Query("SELECT * FROM notification_captures WHERE fingerprint = :fingerprint") suspend fun capture(fingerprint: String): NotificationCaptureEntity?
    @Insert suspend fun insertCapture(capture: NotificationCaptureEntity)
    /** Captured payments of [amountSen] whose notification arrived between [from] and [to], closest to [at] first. */
    @Query("SELECT p.* FROM payments p INNER JOIN notification_captures c ON c.paymentId = p.id WHERE p.amountSen = :amountSen AND c.receivedAt BETWEEN :from AND :to GROUP BY p.id ORDER BY MIN(ABS(c.receivedAt - :at))")
    suspend fun capturedNear(amountSen: Long, from: Long, to: Long, at: Long): List<PaymentEntity>
    @Query("SELECT COUNT(*) FROM notification_captures WHERE paymentId = :paymentId") suspend fun captureCount(paymentId: Long): Int
    @Query("SELECT COUNT(*) AS count, MAX(c.receivedAt) AS lastAt FROM notification_captures c INNER JOIN payments p ON p.id = c.paymentId")
    fun observeCaptureStats(): Flow<CaptureStats>
    @Query("DELETE FROM notification_captures") suspend fun clearCaptures()
    @Query("SELECT * FROM ai_chat_turns ORDER BY rowid DESC LIMIT 200") fun observeChatHistory(): Flow<List<AiChatTurnEntity>>
    @Query("SELECT * FROM ai_chat_turns ORDER BY rowid DESC LIMIT 200") suspend fun chatHistory(): List<AiChatTurnEntity>
    @Query("SELECT * FROM ai_chat_turns WHERE id = :id") suspend fun chatTurn(id: String): AiChatTurnEntity?
    @Insert suspend fun insertChatTurn(turn: AiChatTurnEntity)
    @androidx.room.Update suspend fun updateChat(turn: AiChatTurnEntity): Int
    @Query("UPDATE ai_chat_turns SET status = :status, responseJson = :response WHERE id = :id")
    suspend fun updateChatTurn(id: String, status: String, response: String?): Int
    @Query("SELECT * FROM ai_insights WHERE requestKey = :key") suspend fun insight(key: String): AiInsightEntity?
    @Upsert suspend fun putInsight(insight: AiInsightEntity)
    @Query("DELETE FROM ai_chat_turns") suspend fun clearChatHistory()
    @Query("DELETE FROM ai_insights") suspend fun clearInsights()
    // ---- Payments, newest first ----
    @Query("SELECT * FROM payments ORDER BY time DESC, id DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments ORDER BY time DESC, id DESC")
    suspend fun payments(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE id = :id")
    suspend fun payment(id: Long): PaymentEntity?

    @Query("SELECT * FROM payments WHERE merchantKey = :merchantKey AND category != :category")
    suspend fun sameMerchantNotIn(merchantKey: String, category: Category): List<PaymentEntity>

    @Insert suspend fun insert(p: PaymentEntity): Long
    @Insert suspend fun insertAll(p: List<PaymentEntity>): List<Long>
    @Upsert suspend fun upsert(p: PaymentEntity)
    @Upsert suspend fun upsertAll(p: List<PaymentEntity>)

    @Query("DELETE FROM payments WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM payments WHERE id IN (:ids)") suspend fun deleteAll(ids: List<Long>)
    @Query("SELECT COUNT(*) FROM payments") suspend fun paymentCount(): Int

    // ---- Category rules ----
    @Query("SELECT * FROM category_rules") fun observeRules(): Flow<List<CategoryRuleEntity>>
    @Query("SELECT * FROM category_rules") suspend fun rules(): List<CategoryRuleEntity>
    @Query("SELECT * FROM category_rules WHERE merchantKey = :merchantKey") suspend fun rule(merchantKey: String): CategoryRuleEntity?
    @Upsert suspend fun upsertRule(r: CategoryRuleEntity)
    @Query("DELETE FROM category_rules WHERE merchantKey = :merchantKey") suspend fun deleteRule(merchantKey: String)

    // ---- Budgets per month ----
    @Query("SELECT * FROM month_budgets") fun observeBudgets(): Flow<List<MonthBudgetEntity>>
    @Query("SELECT * FROM category_limits") fun observeLimits(): Flow<List<CategoryLimitEntity>>
    @Query("SELECT * FROM month_budgets") suspend fun budgets(): List<MonthBudgetEntity>
    @Query("SELECT * FROM category_limits") suspend fun limits(): List<CategoryLimitEntity>
    @Query("SELECT * FROM month_budgets WHERE month = :month") suspend fun budget(month: String): MonthBudgetEntity?
    @Query("SELECT * FROM category_limits WHERE month = :month") suspend fun limitsFor(month: String): List<CategoryLimitEntity>
    @Upsert suspend fun upsertBudget(b: MonthBudgetEntity)
    @Upsert suspend fun upsertLimits(l: List<CategoryLimitEntity>)
    @Query("DELETE FROM month_budgets WHERE month = :month") suspend fun deleteBudget(month: String)
    @Query("DELETE FROM category_limits WHERE month = :month") suspend fun deleteLimits(month: String)

    // ---- Settings ----
    @Query("SELECT * FROM account_settings WHERE id = 0") fun observeSettings(): Flow<AccountSettingsEntity?>
    @Query("SELECT * FROM account_settings WHERE id = 0") suspend fun settings(): AccountSettingsEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSettings(s: AccountSettingsEntity)

    // ---- Delete all my data ----
    @Query("DELETE FROM payments") suspend fun clearPayments()
    @Query("DELETE FROM category_rules") suspend fun clearRules()
    @Query("DELETE FROM month_budgets") suspend fun clearBudgets()
    @Query("DELETE FROM category_limits") suspend fun clearLimits()
    @Query("DELETE FROM account_settings") suspend fun clearSettings()

    @Transaction
    suspend fun clearAll() {
        clearCategories(); clearTemplates()
        clearReminderReceipts()
        clearCaptures()
        clearChatHistory(); clearInsights()
        clearConversations()
        clearPayments(); clearRules(); clearBudgets(); clearLimits(); clearSettings()
    }
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM session WHERE id = 0") suspend fun get(): SessionEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(s: SessionEntity)
}
