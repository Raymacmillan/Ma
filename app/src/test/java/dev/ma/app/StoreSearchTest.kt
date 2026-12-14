package dev.ma.app

import dev.ma.app.apps.StoreApp
import dev.ma.app.apps.StoreSearch
import dev.ma.app.guard.Installers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreSearchTest {
    // The two card shapes the store uses: a large top result, and small cards.
    private val html = """
        <section><div><a href="/store/apps/details?id=com.zhiliaoapp.musically" aria-label="TikTok - Videos, Shop &amp; LIVE"></a>
          <div><img src="https://play-lh.googleusercontent.com/big" alt="Icon image"/>
            <div><div>TikTok - Videos, Shop &amp; LIVE</div><div>TikTok Pte. Ltd.</div></div></div></div></section>
        <div><a href="/store/apps/details?id=com.tiktok.lite.go">
          <img src="https://play-lh.googleusercontent.com/shot" alt="Screenshot image"/>
          <img src="https://play-lh.googleusercontent.com/lite" alt="Thumbnail image"/>
          <div><span>TikTok Lite - Faster TikTok</span><span>TikTok Pte. Ltd.</span><span>4.2</span><span>star</span></div></a></div>
        <a href="/store/apps/details?id=com.zhiliaoapp.musically"></a>
    """.trimIndent()

    @Test fun readsNamesIconsAndIds() {
        val apps = StoreSearch.parse(html)
        assertEquals(listOf("com.zhiliaoapp.musically", "com.tiktok.lite.go"), apps.map { it.packageName })
        assertEquals("TikTok - Videos, Shop & LIVE", apps[0].name)
        assertEquals("TikTok", apps[0].shortName)
        assertEquals("TikTok Pte. Ltd.", apps[0].developer)
        assertEquals("https://play-lh.googleusercontent.com/big", apps[0].iconUrl)
        // The icon, never the screenshot beside it.
        assertEquals("https://play-lh.googleusercontent.com/lite", apps[1].iconUrl)
        assertEquals("TikTok Lite", apps[1].shortName)
    }

    @Test fun shortNamesStopAtTheFirstSeparator() {
        assertEquals("Instagram", StoreApp.shorten("Instagram"))
        assertEquals("Snapchat", StoreApp.shorten("Snapchat: Chat & Video Call"))
        assertEquals("X", StoreApp.shorten("X | Social"))
    }

    @Test fun storeTitlesMatchDespiteSpacingAndFullNames() {
        assertTrue(Installers.names(listOf("tiktok - videos, shop & live"), "Tik Tok"))
        assertTrue(Installers.names(listOf("tiktok lite - faster tiktok"), "tiktok"))
        assertTrue(Installers.names(listOf("tiktok - videos, shop & live"), "x", "TikTok - Videos, Shop & LIVE"))
        assertFalse(Installers.names(listOf("tiktoker studio"), "tiktok"))
        assertFalse(Installers.names(listOf("apps like tiktok"), "tiktok"))
    }
}
