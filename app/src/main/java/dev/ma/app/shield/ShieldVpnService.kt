package dev.ma.app.shield

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.ma.app.R
import dev.ma.app.data.SettingsStore
import dev.ma.app.graph
import dev.ma.app.sites.Domains
import dev.ma.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.FileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * The site shield. A VPN that carries nothing but DNS: the phone is told to ask a
 * resolver that lives inside this service. Blocked names get "no such domain";
 * every other question is passed to the network's own resolver. No traffic leaves
 * the phone through anyone else, and web pages themselves never touch the tunnel.
 */
class ShieldVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null
    private var wake: Array<FileDescriptor>? = null
    private var scope = newScope()

    @Volatile private var blocked: Set<String> = emptySet()
    @Volatile private var adultFilter = false
    @Volatile private var upstreamCache: Pair<Long, List<InetAddress>> = 0L to emptyList()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        goForeground()
        if (tun == null) establish()
        return START_STICKY
    }

    private fun establish() {
        val g = graph
        scope.launch { g.rules.blockedDomains.collect { blocked = it } }
        scope.launch {
            g.settings.flow.collect {
                if (it.adultFilter != adultFilter) upstreamCache = 0L to emptyList()
                adultFilter = it.adultFilter
            }
        }

        val builder = Builder()
            .setSession("Ma")
            .addAddress(TUN_ADDRESS, 32)
            .addRoute(DNS_ADDRESS, 32)
            .addDnsServer(DNS_ADDRESS)
            .setMtu(1500)
            .setBlocking(true)
            .setConfigureIntent(openAppIntent())
        runCatching { builder.addDisallowedApplication(packageName) }
        if (Build.VERSION.SDK_INT >= 29) builder.setMetered(false)

        val fd = runCatching { builder.establish() }.getOrNull()
        if (fd == null) {
            stopSelf()
            return
        }
        tun = fd
        val pipe = Os.pipe()
        wake = pipe
        _running.value = true
        worker = thread(name = "ma-shield") { loop(fd, pipe[0]) }
    }

    private fun loop(fd: ParcelFileDescriptor, wakeRead: FileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32_767)
        val polls = arrayOf(
            StructPollfd().apply { this.fd = fd.fileDescriptor; events = OsConstants.POLLIN.toShort() },
            StructPollfd().apply { this.fd = wakeRead; events = OsConstants.POLLIN.toShort() },
        )
        while (true) {
            try {
                polls.forEach { it.revents = 0 }
                Os.poll(polls, -1)
                if (polls[1].revents.toInt() != 0) break
                if (polls[0].revents.toInt() and OsConstants.POLLIN == 0) {
                    if (polls[0].revents.toInt() != 0) break
                    continue
                }
                val n = input.read(buf)
                if (n <= 0) continue
                val q = DnsPacket.parse(buf, n) ?: continue
                if (Domains.matches(q.name, blocked) || graph.rules.siteVeil(q.name) != null) {
                    write(output, DnsPacket.wrap(q, DnsPacket.refusal(q)))
                } else {
                    scope.launch {
                        forward(q.dns)?.let { write(output, DnsPacket.wrap(q, it)) }
                    }
                }
            } catch (e: Exception) {
                if (e is IOException || e is android.system.ErrnoException) {
                    if (tun == null) break else continue
                }
                break
            }
        }
    }

    private fun write(out: FileOutputStream, packet: ByteArray) {
        synchronized(out) { runCatching { out.write(packet) } }
    }

    private fun forward(query: ByteArray): ByteArray? {
        for (server in upstreams()) {
            try {
                DatagramSocket().use { s ->
                    protect(s)
                    s.soTimeout = 4_000
                    s.send(DatagramPacket(query, query.size, server, 53))
                    val rb = ByteArray(4_096)
                    val rp = DatagramPacket(rb, rb.size)
                    s.receive(rp)
                    return rb.copyOf(rp.length)
                }
            } catch (_: IOException) {
                continue
            }
        }
        return null
    }

    /** The real network's resolvers. This app is outside its own tunnel, so it sees them directly. */
    private fun upstreams(): List<InetAddress> {
        // With adult sites closed, every question goes to Cloudflare's family resolver,
        // which answers 0.0.0.0 for adult and malware domains.
        if (adultFilter) return FAMILY
        val now = System.currentTimeMillis()
        val (at, cached) = upstreamCache
        if (now - at < 20_000 && cached.isNotEmpty()) return cached
        val cm = getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork
        val servers = network?.let { cm.getLinkProperties(it)?.dnsServers }.orEmpty()
            .filter { it.hostAddress != DNS_ADDRESS }
        val list = servers.ifEmpty { FALLBACK }
        upstreamCache = now to list
        return list
    }

    override fun onRevoke() {
        // Another VPN took over, or the user disconnected us from system settings.
        graph.scope.launch { graph.settings.edit { it[SettingsStore.SHIELD_ON] = false } }
        shutdown()
        stopSelf()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        val fd = tun ?: return
        tun = null
        wake?.let { p -> runCatching { Os.write(p[1], byteArrayOf(1), 0, 1) } }
        worker?.join(1_000)
        worker = null
        wake?.forEach { runCatching { Os.close(it) } }
        wake = null
        runCatching { fd.close() }
        scope.cancel()
        scope = newScope()
        _running.value = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.channel_shield), NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                }
            )
        }
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ma)
            .setContentTitle(getString(R.string.shield_notice_title))
            .setContentText(getString(R.string.shield_notice_text))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, n, type)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_START = "dev.ma.app.shield.START"
        const val ACTION_STOP = "dev.ma.app.shield.STOP"
        private const val TUN_ADDRESS = "10.111.222.1"
        private const val DNS_ADDRESS = "10.111.222.2"
        private const val CHANNEL = "shield"
        private const val NOTIFICATION_ID = 7
        private val FALLBACK = listOf("9.9.9.9", "1.1.1.1").map { InetAddress.getByName(it) }
        private val FAMILY = listOf("1.1.1.3", "1.0.0.3").map { InetAddress.getByName(it) }

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(32))

        /** Null when the user has already granted the VPN permission. */
        fun permissionIntent(context: Context): Intent? = prepare(context)

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, ShieldVpnService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            if (!_running.value) return
            context.startService(Intent(context, ShieldVpnService::class.java).setAction(ACTION_STOP))
        }
    }
}
