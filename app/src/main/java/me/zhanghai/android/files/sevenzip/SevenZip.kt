/*
 * BS: runs 7-Zip's own console program for 7z and zip, because libarchive can't do passwords, and
 * starts over for every file. sevenzip/build-7zz-android.sh builds it from the official source.
 *
 * Passwords are written to its standard input, so they never show up in a command line.
 */

package me.zhanghai.android.files.sevenzip

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.ArrayBlockingQueue
import kotlin.concurrent.thread

enum class SevenZipFormat(val type: String) {
    SEVEN_Z("7z"),
    ZIP("zip")
}

class SevenZip(private val program: File) {
    /**
     * @param passwordCount how often 7-Zip asks for the password, which is twice to set one
     * @param environment additional environment variables
     */
    @Throws(IOException::class)
    fun start(
        command: String,
        arguments: List<String>,
        password: String?,
        passwordCount: Int = 1,
        format: SevenZipFormat = SevenZipFormat.SEVEN_Z,
        environment: Map<String, String> = emptyMap()
    ): SevenZipProcess {
        // -spd: * and ? in names are nothing special
        val switches = listOf("-t${format.type}", "-sccUTF-8", "-spd")
        val process = ProcessBuilder(listOf(program.path, command) + switches + arguments)
            .apply {
                environment()["LC_ALL"] = "C.UTF-8"
                environment() += environment
            }
            .start()
        val input = if (password != null) "$password\n".repeat(passwordCount) else ""
        try {
            process.outputStream.use { it.write(input.toByteArray()) }
        } catch (e: IOException) {
            // It already ended, and its exit code and error output tell why.
        }
        return SevenZipProcess(process)
    }
}

class SevenZipException(message: String) : IOException(message)

class SevenZipPasswordException(message: String) : IOException(message)

class SevenZipProcess(private val process: Process) : Closeable {
    val output = ProcessOutputStream(process.inputStream)

    private val errors = StringBuilder()

    private val errorThread = thread(isDaemon = true, name = "7-Zip errors") {
        try {
            process.errorStream.reader().use { reader ->
                val buffer = CharArray(1024)
                while (true) {
                    val size = reader.read(buffer)
                    if (size == -1) {
                        break
                    }
                    synchronized(errors) {
                        if (errors.length < MAX_ERROR_LENGTH) {
                            errors.append(buffer, 0, size)
                        }
                    }
                }
            }
        } catch (e: IOException) {
            // It was stopped.
        }
    }

    /** Only returns once [output] has been read to its end */
    @Throws(InterruptedIOException::class)
    fun waitFor(): Int =
        try {
            process.waitFor().also { errorThread.join() }
        } catch (e: InterruptedException) {
            throw InterruptedIOException().apply { initCause(e) }
        }

    @Throws(IOException::class)
    fun waitForSuccess() {
        val exitCode = waitFor()
        if (exitCode != 0) {
            throw createException(exitCode)
        }
    }

    fun createException(exitCode: Int): IOException {
        val message = errorMessage.ifEmpty { "7-Zip exit code $exitCode" }
        return if (message.contains("Wrong password")) {
            SevenZipPasswordException(message)
        } else {
            SevenZipException(message)
        }
    }

    private val errorMessage: String
        get() =
            synchronized(errors) { errors.toString() }
                .split('\n')
                .map { it.trim().removePrefix("ERROR: ").removePrefix("WARNING: ") }
                .filterNot {
                    it.isEmpty() || it.startsWith("---") || it.startsWith("Scan WARNINGS")
                        || it.lowercase() in listOf("error:", "errors:", "system error:")
                }
                .map { it.replace(ERROR_NUMBER_REGEX, "") }
                .distinct()
                .take(MAX_ERROR_LINES)
                .joinToString("\n")

    /** Stops 7-Zip if it's still running, and waits until it's gone */
    override fun close() {
        output.close()
        // At the third request it exits right away, instead of cleaning up first.
        for (i in 1..3) {
            process.destroy()
            if (waitForExit(1000)) {
                return
            }
        }
    }

    private fun waitForExit(timeoutMillis: Long): Boolean {
        val endNanos = System.nanoTime() + timeoutMillis * 1_000_000
        var isInterrupted = false
        try {
            while (true) {
                try {
                    process.exitValue()
                    return true
                } catch (e: IllegalThreadStateException) {
                    // It's still running.
                }
                if (System.nanoTime() >= endNanos) {
                    return false
                }
                try {
                    Thread.sleep(10)
                } catch (e: InterruptedException) {
                    isInterrupted = true
                }
            }
        } finally {
            if (isInterrupted) {
                Thread.currentThread().interrupt()
            }
        }
    }

    companion object {
        private const val MAX_ERROR_LENGTH = 16 * 1024
        private const val MAX_ERROR_LINES = 4
        private val ERROR_NUMBER_REGEX = Regex("errno=\\d+ : ")
    }
}

/**
 * Reads what a process writes on a separate thread, because a thread that is waiting for a process
 * can't be interrupted, and canceling a job has to work at any time
 */
class ProcessOutputStream(private val inputStream: InputStream) : InputStream() {
    private class Buffer {
        val bytes = ByteArray(64 * 1024)
        var size = 0
    }

    private val emptyBuffers =
        ArrayBlockingQueue<Buffer>(BUFFER_COUNT).apply { repeat(BUFFER_COUNT) { add(Buffer()) } }
    private val fullBuffers = ArrayBlockingQueue<Buffer>(BUFFER_COUNT)

    private var buffer: Buffer? = null
    private var position = 0

    private val thread = thread(isDaemon = true, name = "7-Zip output") {
        try {
            while (true) {
                val buffer = emptyBuffers.take()
                buffer.size = try {
                    inputStream.read(buffer.bytes)
                } catch (e: IOException) {
                    // It was stopped.
                    -1
                }
                fullBuffers.put(buffer)
                if (buffer.size == -1) {
                    break
                }
            }
        } catch (e: InterruptedException) {
            // It was closed.
        }
    }

    /** Waits until there's something to read, or returns false at the end */
    @Throws(IOException::class)
    fun waitForData(): Boolean {
        val buffer = buffer ?: try {
            fullBuffers.take()
        } catch (e: InterruptedException) {
            throw InterruptedIOException().apply { initCause(e) }
        }.also {
            buffer = it
            position = 0
        }
        return buffer.size != -1
    }

    @Throws(IOException::class)
    override fun read(): Int {
        val bytes = ByteArray(1)
        return if (read(bytes) != -1) bytes[0].toInt() and 0xFF else -1
    }

    @Throws(IOException::class)
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) {
            return 0
        }
        if (!waitForData()) {
            return -1
        }
        val buffer = buffer!!
        val size = len.coerceAtMost(buffer.size - position)
        buffer.bytes.copyInto(b, off, position, position + size)
        position += size
        if (position == buffer.size) {
            this.buffer = null
            emptyBuffers.add(buffer)
        }
        return size
    }

    override fun close() {
        thread.interrupt()
    }

    companion object {
        private const val BUFFER_COUNT = 4
    }
}
