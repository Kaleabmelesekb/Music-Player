package dev.sonara.player.data

import android.content.Context
import android.net.wifi.WifiManager
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.util.Properties
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

/** Shared connections, so seeking inside a remote video does not log in again every time. */
object NetConn {
    private val smbContexts = HashMap<String, CIFSContext>()
    private val sftpSessions = HashMap<String, Session>()

    /**
     * Names are looked up the normal way first. If the phone's network cannot resolve one (some providers block sites at
     * the DNS level), they are looked up over HTTPS through Cloudflare, then Google, instead.
     */
    private val fallbackDns = object : okhttp3.Dns {
        private val boot = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS).build()
        private val resolvers by lazy {
            listOf(
                okhttp3.dnsoverhttps.DnsOverHttps.Builder().client(boot).url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1")).includeIPv6(false).build(),
                okhttp3.dnsoverhttps.DnsOverHttps.Builder().client(boot).url("https://dns.google/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4")).includeIPv6(false).build(),
            )
        }

        override fun lookup(hostname: String): List<InetAddress> {
            try {
                return okhttp3.Dns.SYSTEM.lookup(hostname)
            } catch (first: java.net.UnknownHostException) {
                for (r in resolvers) {
                    try {
                        val found = r.lookup(hostname)
                        if (found.isNotEmpty()) return found
                    } catch (_: Exception) {
                    }
                }
                throw first
            }
        }
    }

    val http: OkHttpClient = OkHttpClient.Builder().dns(fallbackDns)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()

    @Synchronized
    fun smb(src: NetSource): CIFSContext = smbContexts.getOrPut(src.id + src.user + src.pass) {
        val props = Properties()
        props["jcifs.smb.client.minVersion"] = "SMB202"
        props["jcifs.smb.client.maxVersion"] = "SMB311"
        val base = BaseContext(PropertyConfiguration(props))
        if (src.user.isBlank()) {
            base.withCredentials(NtlmPasswordAuthenticator("", "GUEST", ""))
        } else {
            val domain = src.user.substringBefore('\\', "")
            base.withCredentials(NtlmPasswordAuthenticator(domain, src.user.substringAfter('\\'), src.pass))
        }
    }

    @Synchronized
    fun sftp(src: NetSource): Session {
        val key = src.id + src.user + src.pass
        sftpSessions[key]?.takeIf { it.isConnected }?.let { return it }
        val session = JSch().getSession(src.user.ifBlank { "anonymous" }, src.host, if (src.port > 0) src.port else 22)
        session.setPassword(src.pass)
        session.setConfig("StrictHostKeyChecking", "no")
        session.connect(15000)
        sftpSessions[key] = session
        return session
    }

    fun ftp(src: NetSource): FTPClient {
        val c = FTPClient()
        c.connectTimeout = 15000
        c.controlEncoding = "UTF-8"
        c.connect(src.host, if (src.port > 0) src.port else 21)
        if (!c.login(src.user.ifBlank { "anonymous" }, src.pass.ifBlank { "guest@" })) {
            c.disconnect()
            error("Wrong user name or password")
        }
        c.enterLocalPassiveMode()
        c.setFileType(FTP.BINARY_FILE_TYPE)
        return c
    }
}

object NetBrowse {
    private val videoExt = setOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "ts", "mts", "m2ts", "wmv", "flv", "mpg", "mpeg", "3gp", "ogv", "vob", "m3u8")
    private val audioExt = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma", "alac")

    fun isMedia(name: String): Boolean = name.substringAfterLast('.', "").lowercase().let { it in videoExt || it in audioExt }

    /** Where browsing starts for a source. */
    fun startPath(src: NetSource): String = when (src.type) {
        NetType.SMB -> "/" + src.root.trim('/')
        NetType.FTP, NetType.SFTP -> "/" + src.root.trim('/')
        NetType.WEBDAV -> src.host.trimEnd('/') + "/"
        NetType.DLNA -> "0"
    }

    suspend fun list(src: NetSource, path: String): List<NetEntry> = withContext(Dispatchers.IO) {
        val all = when (src.type) {
            NetType.SMB -> smb(src, path)
            NetType.FTP -> ftp(src, path)
            NetType.SFTP -> sftp(src, path)
            NetType.WEBDAV -> webdav(src, path)
            NetType.DLNA -> dlna(src, path)
        }
        all.filter { it.dir || isMedia(it.name) }
            .sortedWith(compareByDescending<NetEntry> { it.dir }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    private fun join(path: String, name: String) = path.trimEnd('/') + "/" + name

    private fun smb(src: NetSource, path: String): List<NetEntry> {
        val base = "smb://${src.host}${if (src.port > 0 && src.port != 445) ":${src.port}" else ""}${path.trimEnd('/')}/"
        val files = SmbFile(base, NetConn.smb(src)).listFiles() ?: return emptyList()
        return files.mapNotNull { f ->
            val name = f.name.trimEnd('/')
            if (name.endsWith("$") || name.startsWith(".")) return@mapNotNull null
            val p = join(path, name)
            NetEntry(name, p, f.isDirectory, if (f.isDirectory) 0 else f.length(), NetStore.url(src.type, src.host, src.port.takeIf { it != 445 } ?: 0, p))
        }
    }

    private fun ftp(src: NetSource, path: String): List<NetEntry> {
        val c = NetConn.ftp(src)
        try {
            return (c.listFiles(path) ?: emptyArray()).filter { it.name != "." && it.name != ".." }.map {
                val p = join(path, it.name)
                NetEntry(it.name, p, it.isDirectory, it.size, NetStore.url(src.type, src.host, src.port.takeIf { n -> n != 21 } ?: 0, p))
            }
        } finally {
            try {
                c.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun sftp(src: NetSource, path: String): List<NetEntry> {
        val ch = NetConn.sftp(src).openChannel("sftp") as ChannelSftp
        ch.connect(10000)
        try {
            return ch.ls(path.ifBlank { "/" }).mapNotNull { any ->
                val e = any as ChannelSftp.LsEntry
                if (e.filename == "." || e.filename == "..") return@mapNotNull null
                val p = join(path, e.filename)
                NetEntry(e.filename, p, e.attrs.isDir, e.attrs.size, NetStore.url(src.type, src.host, src.port.takeIf { n -> n != 22 } ?: 0, p))
            }
        } finally {
            ch.disconnect()
        }
    }

    private fun webdav(src: NetSource, url: String): List<NetEntry> {
        val body = "<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:resourcetype/><d:getcontentlength/></d:prop></d:propfind>"
        val req = Request.Builder().url(url).method("PROPFIND", body.toRequestBody("text/xml".toMediaType())).header("Depth", "1")
            .apply { if (src.user.isNotBlank()) header("Authorization", Credentials.basic(src.user, src.pass)) }.build()
        val xml = NetConn.http.newCall(req).execute().use { r ->
            if (r.code == 401) error("Wrong user name or password")
            if (!r.isSuccessful && r.code != 207) error("The server answered ${r.code}")
            r.body?.string().orEmpty()
        }
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val responses = doc.getElementsByTagNameNS("DAV:", "response")
        val self = url.trimEnd('/')
        val out = ArrayList<NetEntry>()
        for (i in 0 until responses.length) {
            val r = responses.item(i) as Element
            val href = r.getElementsByTagNameNS("DAV:", "href").item(0)?.textContent?.trim() ?: continue
            val resolved = URI(url).resolve(href).toString()
            if (resolved.trimEnd('/') == self) continue
            val dir = r.getElementsByTagNameNS("DAV:", "collection").length > 0
            val size = r.getElementsByTagNameNS("DAV:", "getcontentlength").item(0)?.textContent?.trim()?.toLongOrNull() ?: 0L
            val name = URLDecoder.decode(resolved.trimEnd('/').substringAfterLast('/'), "UTF-8")
            out += NetEntry(name, if (dir) resolved.trimEnd('/') + "/" else resolved, dir, size, resolved)
        }
        return out
    }

    // -- DLNA / UPnP -----------------------------------------------------------------------------------------

    private fun parse(xml: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(xml)))

    private fun Element.text(tag: String) = getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()

    /** Finds media servers on the Wi-Fi by asking the network who is there. */
    suspend fun discover(context: Context): List<NetSource> = withContext(Dispatchers.IO) {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("sonara-ssdp")?.apply { setReferenceCounted(false); acquire() }
        val locations = LinkedHashSet<String>()
        try {
            DatagramSocket().use { s ->
                s.soTimeout = 1000
                val msg = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                    "ST: urn:schemas-upnp-org:service:ContentDirectory:1\r\n\r\n").toByteArray()
                val addr = InetAddress.getByName("239.255.255.250")
                repeat(2) { s.send(DatagramPacket(msg, msg.size, addr, 1900)) }
                val end = System.currentTimeMillis() + 3500
                while (System.currentTimeMillis() < end) {
                    try {
                        val p = DatagramPacket(ByteArray(2048), 2048)
                        s.receive(p)
                        String(p.data, 0, p.length).lines().firstOrNull { it.startsWith("location:", ignoreCase = true) }
                            ?.substringAfter(':')?.trim()?.let { locations += it }
                    } catch (_: SocketTimeoutException) {
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            try {
                lock?.release()
            } catch (_: Throwable) {
            }
        }
        locations.mapNotNull { describe(it) }
    }

    private fun describe(location: String): NetSource? = try {
        val xml = NetConn.http.newCall(Request.Builder().url(location).build()).execute().use { it.body?.string().orEmpty() }
        val doc = parse(xml)
        val root = doc.documentElement
        val services = doc.getElementsByTagName("service")
        var control = ""
        for (i in 0 until services.length) {
            val sv = services.item(i) as Element
            if (sv.text("serviceType").contains("ContentDirectory")) control = sv.text("controlURL")
        }
        if (control.isBlank()) null else {
            val abs = URI(location).resolve(control).toString()
            NetSource("dlna-" + abs.hashCode(), root.text("friendlyName").ifBlank { URI(location).host }, NetType.DLNA, abs, 0, "", "", "")
        }
    } catch (_: Throwable) {
        null
    }

    private fun dlna(src: NetSource, container: String): List<NetEntry> {
        val out = ArrayList<NetEntry>()
        var start = 0
        repeat(6) {
            val body = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
                "<s:Body><u:Browse xmlns:u=\"urn:schemas-upnp-org:service:ContentDirectory:1\"><ObjectID>$container</ObjectID>" +
                "<BrowseFlag>BrowseDirectChildren</BrowseFlag><Filter>*</Filter><StartingIndex>$start</StartingIndex>" +
                "<RequestedCount>500</RequestedCount><SortCriteria></SortCriteria></u:Browse></s:Body></s:Envelope>"
            val req = Request.Builder().url(src.host).post(body.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .header("SOAPACTION", "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\"").build()
            val resp = NetConn.http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) error("The server answered ${r.code}")
                r.body?.string().orEmpty()
            }
            val env = parse(resp).documentElement
            val didl = parse(env.text("Result")).documentElement
            val containers = didl.getElementsByTagName("container")
            for (i in 0 until containers.length) {
                val c = containers.item(i) as Element
                out += NetEntry(c.text("dc:title"), c.getAttribute("id"), true, 0, "")
            }
            val items = didl.getElementsByTagName("item")
            for (i in 0 until items.length) {
                val it = items.item(i) as Element
                val cls = it.text("upnp:class")
                if (!cls.contains("videoItem") && !cls.contains("audioItem")) continue
                val res = it.getElementsByTagName("res")
                var chosen: Element? = null
                for (k in 0 until res.length) {
                    val r = res.item(k) as Element
                    if (chosen == null || r.getAttribute("protocolInfo").contains("video", true)) chosen = r
                }
                val url = chosen?.textContent?.trim().orEmpty()
                if (url.isNotEmpty()) out += NetEntry(it.text("dc:title"), "", false, chosen?.getAttribute("size")?.toLongOrNull() ?: 0, url)
            }
            val returned = env.text("NumberReturned").toIntOrNull() ?: 0
            val total = env.text("TotalMatches").toIntOrNull() ?: 0
            start += returned
            if (returned == 0 || start >= total) return out
        }
        return out
    }
}
