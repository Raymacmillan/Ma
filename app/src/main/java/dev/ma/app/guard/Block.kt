package dev.ma.app.guard

/** Why the overlay is up. [allowanceKey] names what a PIN would open for a while. */
sealed interface Block {
    val allowanceKey: String

    data class App(
        val pkg: String,
        val label: String,
        val lock: dev.ma.app.data.AppLock = dev.ma.app.data.AppLock.REST,
        /** When a timed lock ends, or 0. */
        val endsAt: Long = 0,
    ) : Block {
        override val allowanceKey get() = "app:$pkg"
    }

    data class Site(val host: String, val rule: String, val browser: String) : Block {
        override val allowanceKey get() = "site:$rule"
    }

    data class Install(val label: String, val installer: String) : Block {
        override val allowanceKey get() = INSTALLS
    }

    /**
     * Something explicit, blocked without a name. [where] is the app in front: the
     * veiled app itself, a browser or a store. There is no way through from the overlay.
     */
    data class Veiled(val hash: String, val where: String) : Block {
        override val allowanceKey get() = "veil:$hash"
    }

    companion object {
        const val INSTALLS = "installs"
    }
}
