package com.ahmed.safi.data

import java.time.LocalDate
import java.time.YearMonth

data class StatementPeriod(
    val statementMonth: String, // yyyy-MM of the statement issue date
    val startDate: LocalDate,
    val endDate: LocalDate,
    val dueDate: LocalDate
)

object StatementCycle {
    private fun safeDate(ym: YearMonth, day: Int): LocalDate =
        ym.atDay(day.coerceIn(1, ym.lengthOfMonth()))

    /**
     * Returns the current active statement period for a credit card account.
     * Example: if statementDay=20 and dueDay=15:
     * - On Dec 27 -> current cycle is Dec 21..Jan 20, due Feb 15.
     * - On Dec 10 -> current cycle is Nov 21..Dec 20, due Jan 15.
     */
    fun currentPeriod(
        today: LocalDate,
        statementDay: Int = 20,
        dueDay: Int = 15
    ): StatementPeriod {
        val thisYm = YearMonth.from(today)
        val thisIssue = safeDate(thisYm, statementDay)
        val endDate = if (!today.isAfter(thisIssue)) {
            thisIssue
        } else {
            safeDate(thisYm.plusMonths(1), statementDay)
        }
        val prevIssue = safeDate(YearMonth.from(endDate).minusMonths(1), statementDay)
        val startDate = prevIssue.plusDays(1)
        val dueYm = if (dueDay <= statementDay) {
            YearMonth.from(endDate).plusMonths(1)
        } else {
            YearMonth.from(endDate)
        }
        val dueDate = safeDate(dueYm, dueDay)
        return StatementPeriod(
            statementMonth = YearMonth.from(endDate).toString(),
            startDate = startDate,
            endDate = endDate,
            dueDate = dueDate
        )
    }
}
