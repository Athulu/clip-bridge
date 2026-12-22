package pl.clipbridge.app.engine

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/** Mały serwer HTTP w telefonie, żeby testy silnika nie zależały od prawdziwych serwisów. */
class TestServer(private val files: (String) -> ByteArray?) : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

    /** Otwiera się, gdy klient dostał początek pliku z adresu `/stall/...`, który nigdy się nie kończy. */
    val stalled = CountDownLatch(1)

    init {
        thread(isDaemon = true) {
            try {
                while (true) {
                    val client = socket.accept()
                    thread(isDaemon = true) { serve(client) }
                }
            } catch (_: IOException) {
                // Zamknięcie serwera.
            }
        }
    }

    fun url(path: String) = "http://127.0.0.1:${socket.localPort}/$path"

    private fun serve(client: Socket) = try {
        client.use {
            val reader = it.getInputStream().bufferedReader()
            val (method, path) = reader.readLine().split(' ')
            do { val header = reader.readLine() } while (header.isNotEmpty())
            val stall = path.startsWith("/stall/")
            val name = path.substringAfterLast('/')
            val body = files(name)
            val output = it.getOutputStream()
            if (body == null) {
                output.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            } else {
                val type = when (name.substringAfterLast('.')) {
                    "mpd" -> "application/dash+xml"
                    "webm" -> "video/webm"
                    "html" -> "text/html"
                    else -> "video/mp4"
                }
                output.write(
                    "HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray(),
                )
                if (method != "HEAD") {
                    if (stall) {
                        output.write(body, 0, body.size / 2)
                        output.flush()
                        stalled.countDown()
                        // Czeka, aż klient zerwie połączenie.
                        reader.read()
                    } else {
                        output.write(body)
                    }
                }
            }
            output.flush()
        }
    } catch (_: IOException) {
        // Klient rozłączył się wcześniej, na przykład po anulowaniu.
    }

    override fun close() = socket.close()
}
