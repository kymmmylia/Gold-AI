package com.goldai.mobile

import android.content.Context

internal object ExecutionCostProfileRepository {
    private const val PREFS = "gold_ai_execution_profile"
    private const val KEY_COST_FILTER = "cost_filter_enabled"
    private const val KEY_SPREAD = "spread_usd_per_ounce"
    private const val KEY_SLIPPAGE = "slippage_per_side_usd"
    private const val KEY_NEWS_FILTER = "news_filter_enabled"

    fun load(context: Context): ExecutionCostProfile {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ExecutionCostProfile(
            costFilterEnabled = prefs.getBoolean(KEY_COST_FILTER, false),
            spreadUsdPerOunce = prefs.getString(KEY_SPREAD, null)?.toDoubleOrNull(),
            slippagePerSideUsd = prefs.getString(KEY_SLIPPAGE, null)?.toDoubleOrNull(),
            newsFilterEnabled = prefs.getBoolean(KEY_NEWS_FILTER, false)
        )
    }

    fun save(context: Context, profile: ExecutionCostProfile) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_COST_FILTER, profile.costFilterEnabled)
            .putBoolean(KEY_NEWS_FILTER, profile.newsFilterEnabled)
        if (profile.spreadUsdPerOunce == null) editor.remove(KEY_SPREAD)
        else editor.putString(KEY_SPREAD, profile.spreadUsdPerOunce.toString())
        if (profile.slippagePerSideUsd == null) editor.remove(KEY_SLIPPAGE)
        else editor.putString(KEY_SLIPPAGE, profile.slippagePerSideUsd.toString())
        editor.apply()
    }
}
