package dev.ma.app.guard

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the guard last made of a store screen, kept in memory only so the Installs tab can
 * say plainly whether Ma is seeing the store. Nothing here is saved or sent anywhere.
 */
object StoreSight {
    data class Sight(val at: Long, val what: String, val acted: Boolean)

    private val _last = MutableStateFlow<Sight?>(null)
    val last: StateFlow<Sight?> = _last

    /** A plain observation never hides something Ma just did, for a minute. */
    fun note(what: String, acted: Boolean = false) {
        val now = System.currentTimeMillis()
        val last = _last.value
        if (last?.what == what) return
        if (!acted && last?.acted == true && now - last.at < 60_000) return
        _last.value = Sight(now, what, acted)
    }
}
