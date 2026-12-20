package com.monkee.iservplan

import com.monkee.iservplan.ui.screens.IservWebPagePolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class IservWebViewRestorePolicyTest {

    private val base = "https://amgsnet.de"

    @Test
    fun resolveInitialUrl_restoresSameOriginIservPages() {
        assertEquals(
            "https://amgsnet.de/iserv/calendar/",
            IservWebPagePolicy.resolveInitialUrl("https://amgsnet.de/iserv/calendar/", base)
        )
        assertEquals(
            "https://amgsnet.de/iserv/mail/user@amgsnet.de/INBOX",
            IservWebPagePolicy.resolveInitialUrl("https://amgsnet.de/iserv/mail/user@amgsnet.de/INBOX", base)
        )
        assertEquals(
            "https://amgsnet.de/iserv/file/-/Files",
            IservWebPagePolicy.resolveInitialUrl("https://amgsnet.de/iserv/file/-/Files", base)
        )
    }

    @Test
    fun resolveInitialUrl_fallsBackToLoginWhenMissingAuthOrCrossOrigin() {
        assertEquals("$base/iserv/login", IservWebPagePolicy.resolveInitialUrl(null, base))
        assertEquals("$base/iserv/login", IservWebPagePolicy.resolveInitialUrl("", base))
        assertEquals("$base/iserv/login", IservWebPagePolicy.resolveInitialUrl("about:blank", base))
        assertEquals("$base/iserv/login", IservWebPagePolicy.resolveInitialUrl("$base/iserv/login", base))
        assertEquals("$base/iserv/login", IservWebPagePolicy.resolveInitialUrl("$base/iserv/auth/auth", base))
        assertEquals("$base/iserv/login", IservWebPagePolicy.resolveInitialUrl("https://evil.example/iserv/calendar/", base))
        assertEquals("$base/iserv/login", IservWebPagePolicy.resolveInitialUrl("javascript:alert(1)", base))
    }
}
