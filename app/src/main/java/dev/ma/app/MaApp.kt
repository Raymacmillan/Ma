package dev.ma.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.svg.SvgDecoder
import dev.ma.app.apps.InstalledApps
import dev.ma.app.data.MaDatabase
import dev.ma.app.data.Rules
import dev.ma.app.data.Veil
import dev.ma.app.path.Path
import dev.ma.app.data.SettingsStore
import dev.ma.app.security.PinVault
import dev.ma.app.sites.SiteInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MaApp : Application(), SingletonImageLoader.Factory {
    lateinit var graph: Graph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { graph.inspector.client }))
                add(SvgDecoder.Factory())
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("site_icons"))
                    .maxSizeBytes(16L * 1024 * 1024)
                    .build()
            }
            .build()
}

/** Everything the app shares, built once. Small enough that a DI framework would be noise. */
class Graph(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db: MaDatabase = Room.databaseBuilder(app, MaDatabase::class.java, "ma.db")
        // Version 1 only ever held a few test rules; later versions migrate properly.
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
        .addMigrations(dev.ma.app.data.MIGRATION_2_3, dev.ma.app.data.MIGRATION_3_4, dev.ma.app.data.MIGRATION_4_5, dev.ma.app.data.MIGRATION_5_6)
        .build()
    val settings = SettingsStore(app)
    val rules = Rules(db.dao(), settings, scope, Veil(app.noBackupFilesDir.resolve("veil.key")))
    val path = Path(db.path(), scope)
    val safety = dev.ma.app.path.SafetyStore(app)
    val vault = PinVault(settings)
    val apps = InstalledApps(app)
    val inspector = SiteInspector()
}

val Context.graph: Graph get() = (applicationContext as MaApp).graph
