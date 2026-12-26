package com.sdvsync.steam

import `in`.dragonbra.javasteam.enums.EResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SteamAuthErrorTest {
    @Test
    fun `known Steam auth results map to specific error kinds`() {
        assertEquals(SteamAuthErrorKind.RATE_LIMITED, classifySteamAuthError(EResult.RateLimitExceeded))
        assertEquals(SteamAuthErrorKind.SERVICE_UNAVAILABLE, classifySteamAuthError(EResult.TryAnotherCM))
        assertEquals(SteamAuthErrorKind.SERVICE_UNAVAILABLE, classifySteamAuthError(EResult.ServiceUnavailable))
        assertEquals(SteamAuthErrorKind.TIMEOUT, classifySteamAuthError(EResult.Timeout))
        assertEquals(SteamAuthErrorKind.ACCOUNT_RESTRICTED, classifySteamAuthError(EResult.AccountDisabled))
        assertEquals(SteamAuthErrorKind.EMAIL_CODE_MISMATCH, classifySteamAuthError(EResult.InvalidLoginAuthCode))
        assertEquals(SteamAuthErrorKind.INVALID_PASSWORD, classifySteamAuthError(EResult.InvalidPassword))
        assertEquals(SteamAuthErrorKind.SESSION_EXPIRED, classifySteamAuthError(EResult.Expired))
        assertEquals(SteamAuthErrorKind.UNKNOWN, classifySteamAuthError(null))
    }
}
