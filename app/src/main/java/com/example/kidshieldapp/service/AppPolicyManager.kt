package com.example.kidshieldapp.service

import android.content.Context
import android.content.SharedPreferences
import com.example.kidshieldapp.ml.AgeGroup
import com.example.kidshieldapp.ml.AppAccessPolicy
import com.example.kidshieldapp.ml.AppCategory
import com.example.kidshieldapp.ml.AppCategoryClassifier
import com.example.kidshieldapp.ml.ParentControlTimer
import com.example.kidshieldapp.ml.PolicyResult

/**
 * Modes that a parent can assign to any monitored application.
 */
enum class AppAccessMode(val label: String) {
    /** Follows the diagram age-group policy matrix. */
    AGE_POLICY("Age-Based"),

    /** Parent forced: always allowed regardless of age. */
    ALWAYS_ALLOW("Allowed"),

    /** Parent forced: always blocked regardless of age. */
    ALWAYS_BLOCK("Blocked"),

    /** Allowed with a custom parent timer duration. */
    TIMER("Timer")
}

/**
 * Manages parent-configured access rules for individual applications.
 *
 * Persisted in [SharedPreferences].
 * If no custom rule is set, it defaults to [AppAccessMode.AGE_POLICY],
 * which strictly enforces the user's diagram:
 * - 0–4: Block All Protected Apps
 * - 5–8: Social Media -> Block, E-Commerce -> Block, Video -> Timer
 * - 9–12: Social Media -> Block, E-Commerce -> Block, Video -> Timer
 * - 18+: Allow
 */
object AppPolicyManager {

    private const val PREFS_NAME = "kidshield_app_policies"
    private const val KEY_PREFIX_MODE = "mode_"
    private const val KEY_PREFIX_TIMER = "timer_"

    fun getAppMode(context: Context, packageName: String): AppAccessMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val modeStr = prefs.getString(KEY_PREFIX_MODE + packageName, AppAccessMode.AGE_POLICY.name)
        return try {
            AppAccessMode.valueOf(modeStr ?: AppAccessMode.AGE_POLICY.name)
        } catch (e: Exception) {
            AppAccessMode.AGE_POLICY
        }
    }

    fun setAppMode(context: Context, packageName: String, mode: AppAccessMode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PREFIX_MODE + packageName, mode.name).apply()
    }

    fun getAppCustomTimerMinutes(context: Context, packageName: String): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_PREFIX_TIMER + packageName, ParentControlTimer.getSavedDuration(context))
    }

    fun setAppCustomTimerMinutes(context: Context, packageName: String, minutes: Int) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_PREFIX_TIMER + packageName, minutes).apply()
    }

    /**
     * Evaluates access for [packageName] given the predicted [ageGroup].
     */
    fun evaluateAccess(
        context: Context,
        packageName: String,
        ageGroup: AgeGroup
    ): PolicyResult {
        val mode = getAppMode(context, packageName)

        return when (mode) {
            AppAccessMode.ALWAYS_ALLOW -> PolicyResult.Allow
            AppAccessMode.ALWAYS_BLOCK -> PolicyResult.Block
            AppAccessMode.TIMER -> {
                val duration = getAppCustomTimerMinutes(context, packageName)
                PolicyResult.AllowWithTimer(duration)
            }
            AppAccessMode.AGE_POLICY -> {
                val category = AppCategoryClassifier.classifyApp(packageName)
                val defaultTimer = ParentControlTimer.getSavedDuration(context)
                AppAccessPolicy.isAppAllowed(ageGroup, category, defaultTimer)
            }
        }
    }
}
