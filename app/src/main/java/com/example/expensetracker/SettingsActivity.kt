package com.example.expensetracker

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.switchmaterial.SwitchMaterial
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            NotificationHelper.scheduleDailyReminder(this)
            NotificationHelper.checkAndNotifyBudget(this)
            AppFeedback.show(this, "Notifications enabled", AppFeedback.Tone.SUCCESS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.settingsRoot).applySystemBarInsets()

        findViewById<View>(R.id.btnSettingsBack).setOnClickListener {
            HapticHelper.tap(it)
            finish()
        }

        val switchThemeMode = findViewById<SwitchMaterial>(R.id.switchThemeMode)
        val switchDailyReminder = findViewById<SwitchMaterial>(R.id.switchDailyReminder)
        val switchHaptic = findViewById<SwitchMaterial>(R.id.switchHaptic)
        val rowMonthlyBudget = findViewById<View>(R.id.rowMonthlyBudget)
        val tvProfileBudgetValue = findViewById<TextView>(R.id.tvProfileBudgetValue)
        val rowExportCsv = findViewById<View>(R.id.rowExportCsv)
        val rowQuickGuide = findViewById<View>(R.id.rowQuickGuide)
        val rowPrivacyPolicy = findViewById<View>(R.id.rowPrivacyPolicy)
        val rowDeleteAccount = findViewById<View>(R.id.rowDeleteAccount)
        val rowResetProfile = findViewById<View>(R.id.rowResetProfile)

        fun styleSwitch(sw: SwitchMaterial, checked: Boolean) {
            val thumbColor = if (checked) {
                android.graphics.Color.WHITE
            } else {
                ContextCompat.getColor(this, R.color.text_secondary)
            }
            val trackColor = ContextCompat.getColor(
                this,
                if (checked) R.color.lime else R.color.bg_chip
            )
            sw.thumbTintList = android.content.res.ColorStateList.valueOf(thumbColor)
            sw.trackTintList = android.content.res.ColorStateList.valueOf(trackColor)
        }

        // Theme switch
        val isDark = UserManager.isDarkMode(this)
        switchThemeMode.isChecked = isDark
        styleSwitch(switchThemeMode, isDark)
        switchThemeMode.setOnCheckedChangeListener { _, checked ->
            HapticHelper.tap(switchThemeMode)
            styleSwitch(switchThemeMode, checked)
            UserManager.setDarkMode(this, checked)
        }

        // Daily reminder switch
        val reminderOn = UserManager.isDailyReminderEnabled(this)
        switchDailyReminder.isChecked = reminderOn
        styleSwitch(switchDailyReminder, reminderOn)
        switchDailyReminder.setOnCheckedChangeListener { _, checked ->
            HapticHelper.tap(switchDailyReminder)
            styleSwitch(switchDailyReminder, checked)
            UserManager.setDailyReminderEnabled(this, checked)
            if (checked) {
                requestNotificationsWithRationale()
                AppFeedback.show(this, "Daily reminder enabled", AppFeedback.Tone.SUCCESS)
            } else {
                NotificationHelper.cancelDailyReminder(this)
                AppFeedback.show(this, "Daily reminder turned off")
            }
        }

        // Haptic feedback switch
        val hapticOn = UserManager.isHapticEnabled(this)
        switchHaptic.isChecked = hapticOn
        styleSwitch(switchHaptic, hapticOn)
        switchHaptic.setOnCheckedChangeListener { _, checked ->
            styleSwitch(switchHaptic, checked)
            UserManager.setHapticEnabled(this, checked)
            if (checked) {
                HapticHelper.tap(switchHaptic)
                AppFeedback.show(this, "Haptic feedback enabled", AppFeedback.Tone.SUCCESS)
            } else {
                AppFeedback.show(this, "Haptic feedback turned off")
            }
        }

        // Monthly budget dialog
        fun updateBudgetLabel() {
            val budget = UserManager.getEffectiveMonthlyBudget(this)
            tvProfileBudgetValue.text = if (UserManager.isAutoBudgetFromIncome(this)) {
                "Auto (${Format.taka(budget)}) ›"
            } else {
                "${Format.taka(budget)} ›"
            }
        }
        updateBudgetLabel()

        rowMonthlyBudget.setOnClickListener {
            HapticHelper.tap(rowMonthlyBudget)
            val currentBudget = UserManager.getEffectiveMonthlyBudget(this)
            AppDialogs.showBudgetDialog(
                context = this,
                currentBudget = if (currentBudget > 0L) currentBudget else UserManager.getMonthlyBudget(this),
                onUseAutoIncome = {
                    updateBudgetLabel()
                    NotificationHelper.checkAndNotifyBudget(this)
                    AppFeedback.show(this, "Budget set to Auto (Monthly Income)", AppFeedback.Tone.SUCCESS)
                }
            ) { newBudget ->
                UserManager.saveMonthlyBudget(this, newBudget)
                updateBudgetLabel()
                CloudSyncManager.saveProfile(UserManager.getUserName(this), newBudget)
                NotificationHelper.checkAndNotifyBudget(this)
                AppFeedback.show(this, "Budget set to ${Format.taka(newBudget)}", AppFeedback.Tone.SUCCESS)
            }
        }

        // Data options
        rowExportCsv.setOnClickListener {
            HapticHelper.tap(rowExportCsv)
            val transactions = TransactionRepository.getAll(this)
            if (transactions.isEmpty()) {
                AppFeedback.show(this, "No transactions to export yet")
                return@setOnClickListener
            }
            AppDialogs.showExportFormatSheet(
                context = this,
                onExportPdf = { exportTransactions(transactions, asPdf = true) },
                onExportCsv = { exportTransactions(transactions, asPdf = false) }
            )
        }

        rowQuickGuide.setOnClickListener {
            HapticHelper.tap(rowQuickGuide)
            AppDialogs.showQuickGuideDialog(this)
        }

        rowPrivacyPolicy.setOnClickListener {
            HapticHelper.tap(rowPrivacyPolicy)
            AppDialogs.showPrivacyPolicyDialog(this)
        }

        // Danger Zone: Delete Account (only visible when signed in with Google)
        val dividerDeleteAccount = findViewById<View>(R.id.dividerDeleteAccount)
        val isSignedIn = AuthManager.currentUser() != null
        rowDeleteAccount.visibility = if (isSignedIn) View.VISIBLE else View.GONE
        dividerDeleteAccount.visibility = if (isSignedIn) View.VISIBLE else View.GONE
        rowDeleteAccount.setOnClickListener {
            HapticHelper.tap(rowDeleteAccount)
            confirmDeleteAccount(rowDeleteAccount)
        }

        // Danger Zone: Reset All Data
        rowResetProfile.setOnClickListener {
            HapticHelper.tap(rowResetProfile)
            confirmReset(rowResetProfile)
        }
    }

    private fun requestNotificationsWithRationale() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(this)
        ) {
            AppDialogs.showPermissionDialog(
                context = this,
                iconRes = R.drawable.ic_bell,
                title = "Allow notifications?",
                message = "Get an alert when you reach 80% of your monthly budget and a gentle daily reminder.",
                onAllow = {
                    requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            )
        } else {
            NotificationHelper.scheduleDailyReminder(this)
        }
    }

    private fun exportTransactions(transactions: List<Transaction>, asPdf: Boolean) {
        try {
            val exportsDir = File(cacheDir, "exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val outFile = if (asPdf) {
                File(exportsDir, "SpendSnap_$stamp.pdf").also { file ->
                    TransactionPdfExporter.exportToFile(
                        transactions = transactions,
                        userName = UserManager.getUserName(this),
                        outFile = file
                    )
                }
            } else {
                File(exportsDir, "SpendSnap_$stamp.csv").also { csvFile ->
                    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                    csvFile.bufferedWriter().use { out ->
                        out.appendLine("ID,Date,Title,Category,Type,Amount (BDT)")
                        for (tx in transactions) {
                            val date = dateFmt.format(Date(tx.timeMillis))
                            val safeTitle = "\"${tx.title.replace("\"", "\"\"")}\""
                            val type = if (tx.isIncome) "Income" else "Expense"
                            out.appendLine("${tx.id},$date,$safeTitle,${tx.category.label},$type,${tx.amount}")
                        }
                    }
                }
            }

            val uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = if (asPdf) "application/pdf" else "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "SpendSnap Statement ($stamp)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserTitle = if (asPdf) "Export SpendSnap PDF" else "Export SpendSnap CSV"
            startActivity(Intent.createChooser(shareIntent, chooserTitle))
        } catch (e: Exception) {
            AppFeedback.show(this, e.localizedMessage ?: "Export failed", AppFeedback.Tone.ERROR)
        }
    }

    private fun confirmDeleteAccount(triggerView: View) {
        AppDialogs.showDeleteAccountDialog(this) {
            HapticHelper.confirm(triggerView)
            val appCtx = applicationContext
            if (AuthManager.currentUser() == null) {
                UserManager.clearAllSessionData(appCtx)
                goToWelcomeScreen()
                return@showDeleteAccountDialog
            }

            AppFeedback.show(this, "Deleting account...")
            CloudSyncManager.deleteAllCloudData { cloudOk, cloudErr ->
                if (!cloudOk) {
                    if (!isFinishing && !isDestroyed) {
                        AppFeedback.show(this, cloudErr ?: "Failed to delete cloud data", AppFeedback.Tone.ERROR)
                    }
                    return@deleteAllCloudData
                }
                AuthManager.deleteAccount(
                    context = appCtx,
                    onSuccess = {
                        UserManager.clearAllSessionData(appCtx)
                        if (!isFinishing && !isDestroyed) goToWelcomeScreen()
                    },
                    onError = { msg ->
                        if (!isFinishing && !isDestroyed) AppFeedback.show(this, msg, AppFeedback.Tone.ERROR)
                    }
                )
            }
        }
    }

    private fun confirmReset(triggerView: View) {
        AppDialogs.showResetDialog(this) {
            HapticHelper.confirm(triggerView)
            val appCtx = applicationContext
            UserManager.clearAllSessionData(appCtx)
            AuthManager.signOut(appCtx) {
                if (!isFinishing && !isDestroyed) goToWelcomeScreen()
            }
        }
    }

    private fun goToWelcomeScreen() {
        val intent = Intent(this, WelcomeActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}
