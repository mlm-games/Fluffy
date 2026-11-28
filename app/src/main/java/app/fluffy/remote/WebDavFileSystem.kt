package app.fluffy.remote

import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicReference
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.BufferedSink
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

class WebDavFileSystem(private val connection: RemoteConnection) : RemoteFileSystem {
    private val client = OkHttpClient()
    private val xmlType: MediaType = XML_CONTENT_TYPE.toMediaType()

    private fun url(path: String): HttpUrl {
        val scheme = if (connection.https) "https" else "http"
        val defaultPort = if (connection.https) 443 else 80
        val port = connection.port
        val authority = if (port <= 0 || port == defaultPort) {
            connection.host
        } else {
            "${connection.host}:$port"
        }
        val builder = "$scheme://$authority/".toHttpUrl().newBuilder()
        val segments = path.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        if (segments.isNotEmpty()) {
            builder.addPathSegments(segments.joinToString("/"))
        }
        return builder.build()
    }

    private fun execute(request: Request): Response {
        val actual = if (connection.username.isBlank()) {
            request
        } else {
            request.newBuilder()
                .header("Authorization", Credentials.basic(connection.username, connection.password))
                .build()
        }
        return try {
            client.newCall(actual).execute()
        } catch (e: IOException) {
            throw RuntimeException("WebDAV request failed: ${request.method} ${request.url}", e)
        }
    }

    private fun propfindRequest(path: String, depth: String): Request =
        Request.Builder()
            .url(url(path))
            .method("PROPFIND", PROPFIND_BODY.toRequestBody(xmlType))
            .header("Depth", depth)
            .header("Content-Type", XML_CONTENT_TYPE)
            .build()

    override fun list(dir: String): List<RemoteEntry> {
        var result: List<RemoteEntry> = emptyList()
        execute(propfindRequest(dir, "1")).use { response ->
            if (response.code != 207) {
                throw RuntimeException("WebDAV PROPFIND failed: HTTP ${response.code} for $dir")
            }
            val body = response.body
                ?: throw RuntimeException("WebDAV PROPFIND returned no body for $dir")
            val self = decodePath(url(dir).encodedPath).trim().trimEnd('/')
            result = parseResources(body)
                .asSequence()
                .mapNotNull { resource ->
                    val hrefPath = resource.path.trim().trimEnd('/')
                    if (hrefPath.isEmpty() || hrefPath == self) return@mapNotNull null
                    val name = hrefPath.substringAfterLast('/').trim()
                    if (name.isEmpty() || name == "." || name == ".." || name.contains('/')) {
                        return@mapNotNull null
                    }
                    RemoteEntry(name, joinPath(dir, name), resource.isDir, resource.size, resource.modified)
                }
                .sortedWith(compareByDescending<RemoteEntry> { it.isDir }.thenBy { it.name.lowercase(Locale.US) })
                .toList()
        }
        return result
    }

    override fun openIn(path: String): InputStream {
        val request = Request.Builder().url(url(path)).get().build()
        val response = execute(request)
        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            throw RuntimeException("WebDAV GET failed: HTTP $code for $path")
        }
        val stream = response.body?.byteStream()
        if (stream == null) {
            response.close()
            throw RuntimeException("WebDAV GET returned no body for $path")
        }
        return object : FilterInputStream(stream) {
            private var closed = false

            override fun close() {
                if (closed) return
                closed = true
                try {
                    super.close()
                } finally {
                    response.close()
                }
            }
        }
    }

    override fun openOut(path: String): OutputStream {
        val pipeIn = PipedInputStream(PIPE_BUFFER_SIZE)
        val pipeOut = PipedOutputStream(pipeIn)
        val body = object : RequestBody() {
            override fun contentType(): MediaType? = "application/octet-stream".toMediaType()

            override fun isOneShot(): Boolean = true

            override fun writeTo(sink: BufferedSink) {
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = pipeIn.read(buffer)
                    if (count < 0) break
                    sink.write(buffer, 0, count)
                }
                sink.flush()
            }
        }
        val request = Request.Builder().url(url(path)).put(body).build()
        val failure = AtomicReference<Throwable?>(null)
        val uploader = Thread {
            try {
                execute(request).use { response ->
                    if (!response.isSuccessful) {
                        throw RuntimeException("WebDAV PUT failed: HTTP ${response.code} for $path")
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            } finally {
                try {
                    pipeIn.close()
                } catch (_: IOException) {
                }
            }
        }
        uploader.isDaemon = true
        uploader.name = "fluffy-webdav-put"
        uploader.start()
        return object : FilterOutputStream(pipeOut) {
            private var closed = false

            override fun close() {
                if (closed) return
                closed = true
                var closeFailure: Throwable? = null
                try {
                    super.close()
                } catch (t: Throwable) {
                    closeFailure = t
                }
                val joined = try {
                    uploader.join(UPLOAD_TIMEOUT_MS)
                    !uploader.isAlive
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    false
                }
                val error = failure.get()
                if (error != null) throw RuntimeException("WebDAV upload failed for $path", error)
                if (closeFailure != null) throw closeFailure
                if (!joined) throw RuntimeException("WebDAV upload timed out for $path")
            }
        }
    }

    override fun mkdir(path: String): Boolean =
        execute(Request.Builder().url(url(path)).method("MKCOL", RequestBody.EMPTY).build())
            .use { it.code in 200..299 || it.code == 405 }

    override fun delete(path: String): Boolean =
        execute(Request.Builder().url(url(path)).delete().build())
            .use { it.code in 200..299 || it.code == 404 }

    override fun rename(from: String, to: String): Boolean =
        execute(
            Request.Builder()
                .url(url(from))
                .method("MOVE", RequestBody.EMPTY)
                .header("Destination", url(to).toString())
                .header("Overwrite", "F")
                .build()
        ).use { it.code in 200..299 }

    override fun exists(path: String): Boolean =
        try {
            execute(propfindRequest(path, "0")).use { it.code == 207 }
        } catch (_: Exception) {
            false
        }

    override fun isDirectory(path: String): Boolean =
        try {
            execute(propfindRequest(path, "0")).use { response ->
                if (response.code != 207) {
                    false
                } else {
                    val body = response.body ?: return@use false
                    val target = decodePath(url(path).encodedPath).trim().trimEnd('/')
                    parseResources(body).any { it.path.trim().trimEnd('/') == target && it.isDir }
                }
            }
        } catch (_: Exception) {
            false
        }

    override fun close() {
        try {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        } catch (_: Exception) {
        }
    }

    private fun parseResources(body: ResponseBody): List<ParsedResource> {
        val resources = mutableListOf<ParsedResource>()
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        body.byteStream().use { stream ->
            parser.setInput(stream, null)
            var href: String? = null
            var isDir = false
            var size = 0L
            var modified = 0L
            var textTag = ""
            var inResponse = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = localName(parser.name)
                        if (name == "response") {
                            inResponse = true
                            href = null
                            isDir = false
                            size = 0L
                            modified = 0L
                            textTag = ""
                        } else if (inResponse) {
                            when (name) {
                                "collection" -> isDir = true
                                "href", "getcontentlength", "getlastmodified" -> textTag = name
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inResponse) {
                            val text = parser.text?.trim().orEmpty()
                            if (text.isNotEmpty()) {
                                when (textTag) {
                                    "href" -> href = text
                                    "getcontentlength" -> size = text.toLongOrNull() ?: 0L
                                    "getlastmodified" -> modified = parseHttpDate(text)
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = localName(parser.name)
                        if (name == textTag) textTag = ""
                        if (name == "response" && inResponse) {
                            val value = href
                            if (!value.isNullOrEmpty()) {
                                resources += ParsedResource(hrefToPath(value), isDir, size, modified)
                            }
                            inResponse = false
                        }
                    }
                }
                event = parser.next()
            }
        }
        return resources
    }

    private fun hrefToPath(href: String): String {
        val clean = href.substringBefore('?').substringBefore('#')
        val path = if (clean.contains("://")) {
            val parsed = clean.toHttpUrlOrNull()
            if (parsed != null) {
                parsed.encodedPath
            } else {
                val afterAuthority = clean.substringAfter("://")
                val slash = afterAuthority.indexOf('/')
                if (slash < 0) "/" else afterAuthority.substring(slash)
            }
        } else {
            clean
        }
        return decodePath(path)
    }

    private fun decodePath(value: String): String {
        val bytes = ByteArrayOutputStream(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '%' && i + 2 < value.length) {
                val high = Character.digit(value[i + 1], 16)
                val low = Character.digit(value[i + 2], 16)
                if (high >= 0 && low >= 0) {
                    bytes.write((high shl 4) or low)
                    i += 3
                    continue
                }
            }
            val encoded = c.toString().toByteArray(Charsets.UTF_8)
            bytes.write(encoded, 0, encoded.size)
            i++
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    private fun localName(tag: String): String = tag.substringAfterLast(':').lowercase(Locale.US)

    private fun parseHttpDate(value: String): Long =
        try {
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("GMT") }
                .parse(value)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }

    private fun joinPath(dir: String, name: String): String {
        val base = dir.trim().trimEnd('/')
        return if (base.isEmpty()) "/$name" else "$base/$name"
    }

    private data class ParsedResource(
        val path: String,
        val isDir: Boolean,
        val size: Long,
        val modified: Long,
    )

    private companion object {
        const val XML_CONTENT_TYPE = "application/xml; charset=utf-8"
        const val PROPFIND_BODY =
            "<?xml version=\"1.0\"?><D:propfind xmlns:D=\"DAV:\"><D:prop><D:resourcetype/><D:getcontentlength/><D:getlastmodified/><D:displayname/></D:prop></D:propfind>"
        const val PIPE_BUFFER_SIZE = 64 * 1024
        const val UPLOAD_TIMEOUT_MS = 30_000L
    }
}
