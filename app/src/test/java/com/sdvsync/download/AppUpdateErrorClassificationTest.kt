package com.sdvsync.download

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdateErrorClassificationTest {
    @Test
    fun `classifyAppUpdateException categorizes network, storage, and unknown errors`() {
        assertEquals(AppUpdateErrorKind.NETWORK, classifyAppUpdateException(UnknownHostException("host")))
        assertEquals(AppUpdateErrorKind.NETWORK, classifyAppUpdateException(SocketTimeoutException("timeout")))
        assertEquals(AppUpdateErrorKind.NETWORK, classifyAppUpdateException(ConnectException("refused")))
        assertEquals(AppUpdateErrorKind.NETWORK, classifyAppUpdateException(SSLException("tls")))
        assertEquals(
            AppUpdateErrorKind.STORAGE,
            classifyAppUpdateException(IOException("write failed: ENOSPC (No space left on device)"))
        )
        assertEquals(
            AppUpdateErrorKind.STORAGE,
            classifyAppUpdateException(IOException("No space available"))
        )
        assertEquals(AppUpdateErrorKind.UNKNOWN, classifyAppUpdateException(IllegalStateException("other")))
    }
}
