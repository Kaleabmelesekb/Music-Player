package dev.sonara.player.data

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

enum class NetType(val label: String, val defaultPort: Int) {
    SMB("Windows share (SMB)", 445),
    FTP("FTP", 21),
    SFTP("SFTP", 22),
    WEBDAV("WebDAV", 0),
    DLNA("Media server (DLNA)", 0),
}

/**
 * A place videos can be fetched from. For SMB, FTP and SFTP [host] is a name or address and [root] a starting folder
 * (for SMB the share). For WebDAV [host] is the full address, and for DLNA it is the server's control address.
 */
data class NetSource(
    val id: String,
    val name: String,
    val type: NetType,
    val host: String,
    val port: Int,
    val user: String,
    val pass: String,
    val root: String,
) {
    val subtitle: String
        get() = when (type) {
            NetType.WEBDAV, NetType.DLNA -> host.substringAfter("://").substringBefore('/')
            else -> host + if (port > 0 && port != type.defaultPort) ":$port" else ""
        }
}

/** One row in a remote folder. [path] is where a folder leads; [url] is what the player opens for a file. */
data class NetEntry(val name: String, val path: String, val dir: Boolean, val size: Long, val url: String)

object NetStore {
    private const val KEY = "net_sources"

    fun load(store: Store): List<NetSource> = try {
        val arr = JSONArray(store.getString(KEY, "[]"))
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val type = runCatching { NetType.valueOf(o.getString("type")) }.getOrNull() ?: return@mapNotNull null
            NetSource(o.getString("id"), o.getString("name"), type, o.getString("host"), o.optInt("port"), o.optString("user"), o.optString("pass"), o.optString("root"))
        }
    } catch (_: Throwable) {
        emptyList()
    }

    fun save(store: Store, list: List<NetSource>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("type", it.type.name).put("host", it.host)
                .put("port", it.port).put("user", it.user).put("pass", it.pass).put("root", it.root))
        }
        store.putString(KEY, arr.toString())
    }

    /** The saved source a playback address belongs to, so its login can be used. */
    fun forUri(store: Store, uri: Uri): NetSource? {
        val type = when (uri.scheme) {
            "smb" -> NetType.SMB
            "ftp" -> NetType.FTP
            "sftp" -> NetType.SFTP
            "http", "https" -> NetType.WEBDAV
            else -> return null
        }
        val host = uri.host ?: return null
        return load(store).firstOrNull { s ->
            s.type == type && when (type) {
                NetType.WEBDAV -> Uri.parse(s.host).let { it.host == host && it.port == uri.port }
                else -> s.host.equals(host, ignoreCase = true) && (s.port <= 0 || uri.port < 0 || s.port == uri.port)
            }
        }
    }

    fun url(type: NetType, host: String, port: Int, path: String): String =
        Uri.Builder().scheme(type.name.lowercase()).encodedAuthority(if (port > 0) "$host:$port" else host)
            .path(if (path.startsWith("/")) path else "/$path").build().toString()
}
