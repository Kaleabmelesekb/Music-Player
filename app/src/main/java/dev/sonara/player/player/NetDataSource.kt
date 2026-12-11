package dev.sonara.player.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import com.jcraft.jsch.ChannelSftp
import dev.sonara.player.data.NetConn
import dev.sonara.player.data.NetSource
import dev.sonara.player.data.NetStore
import jcifs.smb.SmbFile
import okhttp3.Credentials
import java.io.InputStream

/** Lets the player open smb://, ftp:// and sftp:// addresses, and adds the login for WebDAV servers. Anything else goes to the normal sources. */
@UnstableApi
class NetDataSourceFactory(private val context: Context) : DataSource.Factory {
    override fun createDataSource(): DataSource = NetDataSource(DefaultDataSource.Factory(context))
}

@UnstableApi
private class NetDataSource(private val fallback: DataSource.Factory) : BaseDataSource(true) {
    private var inner: DataSource? = null
    private var stream: InputStream? = null
    private var cleanup: (() -> Unit)? = null
    private var current: Uri? = null
    private var remaining = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        current = uri
        val scheme = uri.scheme
        if (scheme != "smb" && scheme != "ftp" && scheme != "sftp") {
            val login = if (scheme == "http" || scheme == "https") NetStore.forUri(PlayerHub.store, uri)?.takeIf { it.user.isNotBlank() } else null
            val d = if (login != null) {
                DefaultHttpDataSource.Factory()
                    .setDefaultRequestProperties(mapOf("Authorization" to Credentials.basic(login.user, login.pass)))
                    .createDataSource()
            } else {
                fallback.createDataSource()
            }
            inner = d
            return d.open(dataSpec)
        }
        transferInitializing(dataSpec)
        val src = NetStore.forUri(PlayerHub.store, uri) ?: throw java.io.IOException("This server is not saved any more")
        val path = uri.path.orEmpty()
        val pos = dataSpec.position
        val length: Long
        when (scheme) {
            "smb" -> {
                val url = "smb://${src.host}${if (uri.port > 0) ":${uri.port}" else ""}$path"
                val f = SmbFile(url, NetConn.smb(src))
                length = f.length()
                val s = f.openInputStream()
                skip(s, pos)
                stream = s
                cleanup = { f.close() }
            }
            "ftp" -> {
                val c = NetConn.ftp(src)
                length = c.listFiles(path)?.firstOrNull()?.size ?: -1L
                c.restartOffset = pos
                stream = c.retrieveFileStream(path) ?: run { c.disconnect(); throw java.io.IOException("File not found") }
                cleanup = { try { c.disconnect() } catch (_: Throwable) { } }
            }
            else -> {
                val ch = NetConn.sftp(src).openChannel("sftp") as ChannelSftp
                ch.connect(10000)
                length = ch.lstat(path).size
                stream = ch.get(path, null, pos)
                cleanup = { ch.disconnect() }
            }
        }
        remaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            length >= 0 -> (length - pos).coerceAtLeast(0)
            else -> C.LENGTH_UNSET.toLong()
        }
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    private fun skip(s: InputStream, n: Long) {
        var left = n
        while (left > 0) {
            val k = s.skip(left)
            if (k <= 0) break
            left -= k
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        inner?.let { return it.read(buffer, offset, length) }
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val want = if (remaining == C.LENGTH_UNSET.toLong()) length else minOf(remaining, length.toLong()).toInt()
        val n = stream?.read(buffer, offset, want) ?: -1
        if (n < 0) return C.RESULT_END_OF_INPUT
        if (remaining != C.LENGTH_UNSET.toLong()) remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = inner?.uri ?: current

    override fun getResponseHeaders(): Map<String, List<String>> = inner?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            inner?.close()
            stream?.close()
        } catch (_: Throwable) {
        } finally {
            inner = null
            stream = null
            try {
                cleanup?.invoke()
            } catch (_: Throwable) {
            }
            cleanup = null
            current = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }
}
