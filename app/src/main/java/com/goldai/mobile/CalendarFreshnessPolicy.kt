package com.goldai.mobile

internal object CalendarFreshnessPolicy {
    const val REFRESH_INTERVAL_MILLIS = 15L * 60L * 1_000L
    const val SIGNAL_REEVALUATION_INTERVAL_MILLIS = 30L * 1_000L

    fun ageMillis(fetchedAtEpochMillis: Long?, nowEpochMillis: Long): Long? {
        val fetchedAt = fetchedAtEpochMillis ?: return null
        return (nowEpochMillis - fetchedAt).takeIf { it >= 0L }
    }

    fun isFresh(fetchedAtEpochMillis: Long?, nowEpochMillis: Long): Boolean =
        ageMillis(fetchedAtEpochMillis, nowEpochMillis)
            ?.let { it <= ExecutionRiskEngine.MAX_CALENDAR_AGE_MILLIS } == true

    fun shouldRefresh(fetchedAtEpochMillis: Long?, nowEpochMillis: Long): Boolean =
        ageMillis(fetchedAtEpochMillis, nowEpochMillis)
            ?.let { it >= REFRESH_INTERVAL_MILLIS } ?: true
}
