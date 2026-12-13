package com.goldai.mobile

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundRefreshPolicyTest {
    @Test
    fun pollingIsEnabledWhileActivityIsStarted() {
        assertTrue(ForegroundRefreshPolicy.shouldPoll(isActivityStarted = true))
    }

    @Test
    fun pollingIsDisabledWhenActivityIsStoppedOrBackgrounded() {
        assertFalse(ForegroundRefreshPolicy.shouldPoll(isActivityStarted = false))
    }
}
