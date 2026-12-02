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
        clearPayments(); clearRules(); clearBudgets(); clearLimits(); clearSettings()
    }
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM session WHERE id = 0") suspend fun get(): SessionEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(s: SessionEntity)
}
