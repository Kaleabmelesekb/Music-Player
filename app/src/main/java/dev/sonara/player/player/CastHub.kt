package dev.sonara.player.player

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.CastMediaControlIntent
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        .setCastMediaOptions(CastMediaOptions.Builder().setNotificationOptions(null).setMediaSessionEnabled(false).build())
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

data class CastState(
    val available: Boolean = false,
    val connected: Boolean = false,
    val device: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/** Sends the video on screen to a Chromecast or Cast-enabled TV. Local files are served to it from the phone over Wi-Fi. */
object CastHub {
    private lateinit var app: Context
    private var cast: CastContext? = null
    private var router: MediaRouter? = null
    private var pending = false
    private var server: CastServer? = null
    private var lastRemotePos = 0L

    private val _state = MutableStateFlow(CastState())
    val state: StateFlow<CastState> = _state

    @Synchronized
    fun init(context: Context) {
        if (cast != null) return
        app = context.applicationContext
        try {
            val c = CastContext.getSharedInstance(app)
            cast = c
            router = MediaRouter.getInstance(app)
            c.sessionManager.addSessionManagerListener(listener, CastSession::class.java)
            _state.value = _state.value.copy(available = true)
        } catch (_: Throwable) {
            // No Google Play services on this phone: the cast button is simply not shown.
            cast = null
        }
    }

    private val selector get() = cast?.mergedSelector

    /** Watches for Cast devices while a picker is open. Returns a function that stops watching. */
    fun scan(onChange: (List<MediaRouter.RouteInfo>) -> Unit): () -> Unit {
        val r = router ?: return {}
        val sel = selector ?: return {}
        fun now() = r.routes.filter { it.matchesSelector(sel) && !it.isDefault }
        val cb = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = onChange(now())
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = onChange(now())
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = onChange(now())
        }
        r.addCallback(sel, cb, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        onChange(now())
        return { r.removeCallback(cb) }
    }

    /** Connects to [route] and plays the current video there. */
    fun castTo(route: MediaRouter.RouteInfo) {
        pending = true
        if (cast?.sessionManager?.currentCastSession != null) cast?.sessionManager?.endCurrentSession(true)
        router?.selectRoute(route)
    }

    fun stop() {
        pending = false
        cast?.sessionManager?.endCurrentSession(true)
    }

    private fun remote() = cast?.sessionManager?.currentCastSession?.remoteMediaClient

    fun togglePlay() {
        remote()?.togglePlayback()
    }

    fun seekTo(ms: Long) {
        remote()?.seek(MediaSeekOptions.Builder().setPosition(ms.coerceAtLeast(0)).build())
    }

    /** Called on a timer by the screen that shows the remote controls. */
    fun poll() {
        val session = cast?.sessionManager?.currentCastSession
        val r = session?.remoteMediaClient
        if (session == null || r == null || !session.isConnected) return
        lastRemotePos = r.approximateStreamPosition
        _state.value = _state.value.copy(connected = true, device = session.castDevice?.friendlyName.orEmpty(), playing = r.isPlaying, positionMs = lastRemotePos, durationMs = r.streamDuration.coerceAtLeast(0))
    }

    private fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()

    private fun load() {
        val session = cast?.sessionManager?.currentCastSession ?: return
        val r = session.remoteMediaClient ?: return
        val item = PlayerHub.player.currentMediaItem ?: return
        val src = item.localConfiguration?.uri ?: return
        val url = urlFor(src)
        if (url == null) {
            toast("This video comes from a source that can't be cast yet")
            return
        }
        val meta = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, item.mediaMetadata.title?.toString().orEmpty())
        }
        val mime = (if (src.scheme == "content") app.contentResolver.getType(src) else null)?.takeIf { it.startsWith("video/") || it.startsWith("audio/") } ?: "video/mp4"
        val info = MediaInfo.Builder(url).setStreamType(MediaInfo.STREAM_TYPE_BUFFERED).setContentType(mime).setMetadata(meta).build()
        r.load(MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true).setCurrentTime(PlayerHub.player.currentPosition).build())
        PlayerHub.player.pause()
        poll()
    }

    private fun urlFor(uri: Uri): String? = when (uri.scheme) {
        "http", "https" -> uri.toString()
        "content", "file" -> {
            val ip = localIp() ?: return null
            val s = server ?: CastServer(app).also { it.start(30000, false); server = it }
            "http://$ip:${s.listeningPort}/t/${s.register(uri)}"
        }
        else -> null
    }

    private fun localIp(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }?.hostAddress
    } catch (_: Throwable) {
        null
    }

    private val listener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            if (pending) {
                pending = false
                load()
            }
            poll()
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = poll()

        override fun onSessionEnded(session: CastSession, error: Int) {
            // Pick the video back up on the phone where the TV left off.
            if (lastRemotePos > 0 && PlayerHub.ui.value.isVideo) PlayerHub.player.seekTo(lastRemotePos)
            lastRemotePos = 0
            _state.value = _state.value.copy(connected = false, playing = false, device = "")
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            pending = false
            toast("Could not connect to that device")
        }

        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionResumeFailed(session: CastSession, error: Int) {}
        override fun onSessionSuspended(session: CastSession, reason: Int) {}
    }
}

/** A small web server for the TV: it fetches the file from here, with range requests so it can seek. */
private class CastServer(private val context: Context) : NanoHTTPD(0) {
    private val files = ConcurrentHashMap<String, Uri>()

    fun register(uri: Uri): String = files.entries.firstOrNull { it.value == uri }?.key ?: UUID.randomUUID().toString().take(12).also { files[it] = uri }

    override fun serve(session: IHTTPSession): Response {
        val uri = files[session.uri.removePrefix("/t/")] ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        val afd = try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")
        } catch (_: Throwable) {
            null
        } ?: return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found")
        val total = if (afd.length >= 0) afd.length else afd.parcelFileDescriptor.statSize
        val mime = context.contentResolver.getType(uri) ?: "video/mp4"
        var start = 0L
        var end = total - 1
        val range = session.headers["range"]
        if (range != null && range.startsWith("bytes=")) {
            val parts = range.removePrefix("bytes=").split("-")
            parts.getOrNull(0)?.toLongOrNull()?.let { start = it }
            parts.getOrNull(1)?.toLongOrNull()?.let { end = it }
        }
        end = minOf(end, total - 1)
        if (start > end) {
            afd.close()
            return newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, MIME_PLAINTEXT, "").also { it.addHeader("Content-Range", "bytes */$total") }
        }
        val input = FileInputStream(afd.fileDescriptor)
        input.channel.position(afd.startOffset + start)
        val length = end - start + 1
        val body = object : FilterInputStream(input) {
            var left = length
            override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (left <= 0) return -1
                val n = super.read(b, off, minOf(len.toLong(), left).toInt())
                if (n > 0) left -= n
                return n
            }
            override fun close() {
                super.close()
                afd.close()
            }
        }
        val resp = newFixedLengthResponse(if (range != null) Response.Status.PARTIAL_CONTENT else Response.Status.OK, mime, body as InputStream, length)
        resp.addHeader("Accept-Ranges", "bytes")
        resp.addHeader("Access-Control-Allow-Origin", "*")
        if (range != null) resp.addHeader("Content-Range", "bytes $start-$end/$total")
        return resp
    }
}
