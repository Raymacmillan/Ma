package dev.ma.app.data

import dev.ma.app.sites.Domains
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Live view of what is blocked, kept in memory so the guard and the shield can check in microseconds. */
class Rules(private val dao: BlockDao, settings: SettingsStore, scope: CoroutineScope, val veil: Veil) {

    val apps: StateFlow<List<BlockedApp>> =
        dao.apps().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val sites: StateFlow<List<BlockedSite>> =
        dao.sites().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val denied: StateFlow<List<DeniedInstall>> =
        dao.denied().stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Apps kept outside, by their exact id. If one is installed anyway it stays closed. */
    val deniedPackages: StateFlow<Map<String, String>> =
        denied.map { list -> list.mapNotNull { d -> d.packageName?.let { it to d.label } }.toMap() }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val blockedPackages: StateFlow<Set<String>> =
        apps.map { list -> list.mapTo(HashSet()) { it.packageName } }
            .stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** The lock on every resting app. */
    val appLocks: StateFlow<Map<String, AppLock>> =
        apps.map { list -> list.associate { it.packageName to it.appLock } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    fun lockOf(pkg: String): AppLock = appLocks.value[pkg] ?: AppLock.REST

    /** When each timed lock ends. Apps locked for good are not in it. */
    val appEnds: StateFlow<Map<String, Long>> =
        apps.map { list -> list.filter { it.endsAt > 0 }.associate { it.packageName to it.endsAt } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    fun endOf(pkg: String): Long = appEnds.value[pkg] ?: 0L

    /**
     * Frees every app whose time is up. While holding firm nothing is freed:
     * the hold ends first, then the timed locks it covered.
     */
    suspend fun freeEnded(now: Long, firmUntil: Long): Int =
        if (now < firmUntil) 0 else dao.deleteEndedApps(now)

    /** Every domain the shield refuses: the user's sites, their companions, and DNS bypass resolvers. */
    val blockedDomains: StateFlow<Set<String>> =
        combine(sites, settings.flow) { list, s ->
            buildSet {
                for (site in list) {
                    add(site.domain)
                    Domains.companions[site.domain]?.let(::addAll)
                }
                if (s.blockDnsBypass && (list.isNotEmpty() || s.adultFilter)) addAll(Domains.dnsBypassResolvers)
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** Veiled rules by kind. Hashes only. */
    val veiled: StateFlow<Map<String, Set<String>>> =
        dao.veiled().map { list -> list.groupBy({ it.kind }, { it.hash }).mapValues { it.value.toHashSet() } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val veiledCount: StateFlow<Int> =
        veiled.map { m -> m.values.sumOf { it.size } }.stateIn(scope, SharingStarted.Eagerly, 0)

    fun appVeiled(pkg: String): Boolean {
        val set = veiled.value[Veil.APP] ?: return false
        return set.isNotEmpty() && veil.hash(Veil.APP, pkg) in set
    }

    /** The veiled rule [host] falls under, as a hash, or null. Walks up: "a.b.example.com", "b.example.com", ... */
    fun siteVeil(host: String): String? {
        val set = veiled.value[Veil.SITE] ?: return null
        if (set.isEmpty()) return null
        var h = host.lowercase().trimEnd('.')
        while (true) {
            val hash = veil.hash(Veil.SITE, h)
            if (hash in set) return hash
            val i = h.indexOf('.')
            if (i < 0) return null
            h = h.substring(i + 1)
        }
    }

    /** True if any short phrase in [text] matches a veiled install name. */
    fun installVeil(text: String): String? {
        val set = veiled.value[Veil.INSTALL] ?: return null
        if (set.isEmpty()) return null
        for (p in Veil.phrases(text)) {
            val hash = veil.hash(Veil.INSTALL, p)
            if (hash in set) return hash
        }
        return null
    }

    suspend fun veilApp(pkg: String) {
        dao.upsertVeiled(Veiled(veil.hash(Veil.APP, pkg), Veil.APP))
        dao.deleteApp(pkg)
    }

    suspend fun veilSite(domain: String) {
        dao.upsertVeiled(Veiled(veil.hash(Veil.SITE, domain), Veil.SITE))
        dao.deleteSite(domain)
    }

    /** Keeps an install out without remembering its name in the clear. */
    suspend fun veilInstall(name: String, pkg: String?): Boolean {
        val phrase = Veil.words(name).take(4).joinToString(" ")
        if (phrase.length < 2) return false
        dao.upsertVeiled(Veiled(veil.hash(Veil.INSTALL, phrase), Veil.INSTALL))
        if (pkg != null) dao.upsertVeiled(Veiled(veil.hash(Veil.APP, pkg), Veil.APP))
        return true
    }

    /**
     * Lifts whatever was veiled under [name]: a domain, an app's package, or an install's
     * name. [packagesNamed] maps the typed name to installed packages with that label.
     */
    suspend fun lift(name: String, packagesNamed: List<String>): Int {
        val hashes = buildList {
            Domains.normalize(name)?.let { add(veil.hash(Veil.SITE, it)); add(veil.hash(Veil.APP, it)) }
            packagesNamed.forEach { add(veil.hash(Veil.APP, it)) }
            val phrase = Veil.words(name).take(4).joinToString(" ")
            if (phrase.isNotEmpty()) add(veil.hash(Veil.INSTALL, phrase))
        }
        return if (hashes.isEmpty()) 0 else dao.deleteVeiled(hashes)
    }

    suspend fun liftAll() = dao.deleteAllVeiled()

    suspend fun blockApp(pkg: String, label: String) = dao.upsertApp(BlockedApp(pkg, label))
    suspend fun unblockApp(pkg: String) = dao.deleteApp(pkg)

    /** Rests every app in [apps] (package to label) under one [lock], keeping when each was first added. */
    /** Locks [apps] with [lock], until [endsAt], or for good when it is 0. */
    suspend fun lockApps(apps: Map<String, String>, lock: AppLock, endsAt: Long = 0) {
        val known = this.apps.value.associateBy { it.packageName }
        dao.upsertApps(apps.map { (pkg, label) ->
            known[pkg]?.copy(lock = lock.name, endsAt = endsAt) ?: BlockedApp(pkg, label, lock = lock.name, endsAt = endsAt)
        })
    }

    suspend fun unblockApps(pkgs: Collection<String>) = dao.deleteApps(pkgs.toList())

    suspend fun veilApps(pkgs: Collection<String>) = pkgs.forEach { veilApp(it) }

    suspend fun blockSite(domain: String, name: String, iconUrl: String?) =
        dao.upsertSite(BlockedSite(domain, name, iconUrl))
    suspend fun unblockSite(domain: String) = dao.deleteSite(domain)

    suspend fun deny(label: String, packageName: String?, iconUrl: String? = null, storeName: String? = null) {
        // A one-letter name, like X, is kept by its full store name instead.
        val key = label.trim().lowercase().takeIf { it.length >= 2 }
            ?: storeName?.trim()?.lowercase()?.takeIf { it.length >= 2 } ?: return
        dao.upsertDenied(DeniedInstall(key, label.trim(), packageName, iconUrl = iconUrl, storeName = storeName))
    }
    suspend fun allow(key: String) = dao.deleteDenied(key)
}
