package com.goldai.mobile

/**
 * Controls periodic market-data work according to the Android Activity visibility.
 *
 * Gold AI intentionally performs live polling only while its UI is foregrounded.
 * This policy does not promise background or 24/7 market monitoring.
 */
internal object ForegroundRefreshPolicy {
    fun shouldPoll(isActivityStarted: Boolean): Boolean = isActivityStarted
}
