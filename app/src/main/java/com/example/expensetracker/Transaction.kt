package com.example.expensetracker

import androidx.annotation.DrawableRes
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

/** Spending / income categories. Each one has a name and an icon. */
enum class Category(val label: String, @DrawableRes val icon: Int) {
    FOOD("Food", R.drawable.ic_cat_food),
    TRANSPORT("Transport", R.drawable.ic_cat_transport),
    SHOPPING("Shopping", R.drawable.ic_cat_shopping),
    BILLS("Bills", R.drawable.ic_cat_bills),
    LEISURE("Leisure", R.drawable.ic_cat_leisure),
    EDUCATION("Education", R.drawable.ic_cat_education),
    HEALTH("Health", R.drawable.ic_cat_health),
    OTHER("Other", R.drawable.ic_cat_other),
    INCOME("Income", R.drawable.ic_quick_budget),
    SALARY("Salary", R.drawable.ic_cat_salary),
    TUITION("Tuition", R.drawable.ic_cat_education),
    LOAN_RETURN("Loan Back", R.drawable.ic_cat_loan_return),
    FREELANCE("Freelance", R.drawable.ic_cat_freelance),
    BUSINESS("Business", R.drawable.ic_cat_business),
    BONUS("Bonus/Gift", R.drawable.ic_cat_bonus),
    ALLOWANCE("Allowance", R.drawable.ic_cat_allowance)
}

/**
 * One money record. [amount] is in whole Taka (BDT).
 * [timeMillis] is the time in milliseconds (same format as System.currentTimeMillis()).
 */
data class Transaction(
    val id: Long,
    val title: String,
    val category: Category,
    val amount: Long,
    val isIncome: Boolean,
    val timeMillis: Long
)

/** Small helpers that turn data into text for the screen. */
object Format {

    // Bangladesh uses the lakh/crore style grouping (1,50,000), same as the "en_IN" locale.
    private val numberFormat: NumberFormat = NumberFormat.getInstance(Locale("en", "IN"))

    /** 12000 -> "12,000" */
    fun number(value: Long): String = numberFormat.format(value)

    /** 12000 -> "৳ 12,000" */
    fun taka(value: Long): String = "৳ ${number(value)}"

    /** "+ ৳ 12,000" for income, "− ৳ 450" for expense */
    fun signedTaka(tx: Transaction): String {
        val sign = if (tx.isIncome) "+" else "−"
        return "$sign ${taka(tx.amount)}"
    }

    /** "1:20 PM" */
    fun time(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
        val minute = cal.get(Calendar.MINUTE)
        val amPm = if (hour24 < 12) "AM" else "PM"
        return "%d:%02d %s".format(hour12, minute, amPm)
    }

    /** "Today", "Yesterday" or "7 Dec 2026" */
    fun dayLabel(millis: Long): String {
        val today = startOfDay(System.currentTimeMillis())
        val day = startOfDay(millis)
        val diffDays = ((today - day) / DAY_MILLIS).toInt()
        return when (diffDays) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> {
                val cal = Calendar.getInstance().apply { timeInMillis = millis }
                val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun",
                    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                "${cal.get(Calendar.DAY_OF_MONTH)} ${months[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.YEAR)}"
            }
        }
    }

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private const val DAY_MILLIS = 24L * 60 * 60 * 1000
}
