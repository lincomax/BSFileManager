/*
 * This file is part of BS Files, a fork of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.filesystem.compressed.sevenzip

import android.content.Context
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter

/**
 * Runs the official 7-Zip console program (7zz), bundled as lib7zz.so.
 *
 * Passwords are written to 7-Zip's standard input, never put on the command line.
 */
object SevenZipCli {
    private const val BINARY = "lib7zz.so"
    private const val MAX_OUTPUT_CHARS = 32 * 1024
    private const val POLL_MS = 100L

    const val EXIT_OK = 0
    const val EXIT_CANCELLED = -1

    /** Result of running 7zz: its exit code and the end of what it printed. */
    class Result(val exitCode: Int, val output: String) {
        val isOk get() = exitCode == EXIT_OK
    }

    /** One item listed in an archive. */
    data class Entry(val path: String, val isDirectory: Boolean, val size: Long)

    @JvmStatic
    fun binary(context: Context): File? =
        File(context.applicationInfo.nativeLibraryDir, BINARY).takeIf { it.isFile && it.canExecute() }

    @JvmStatic
    fun isAvailable(context: Context): Boolean = binary(context) != null

    /**
     * Creates a new 7z [archive] from [names], which are files or folders inside [workDir].
     * The archive must not exist yet.
     */
    fun create(
        context: Context,
        archive: File,
        workDir: File,
        names: List<String>,
        password: String?,
        hideNames: Boolean,
        onPercent: (Int) -> Unit,
        isCancelled: () -> Boolean,
    ): Result {
        val args =
            mutableListOf(
                "a",
                "-t7z",
                // Keep memory use modest on a phone; 7-Zip lowers its thread count to fit
                "-mmemuse=p25",
                // Names are taken literally: no wildcards
                "-spd",
                "-bsp1",
                "-bso1",
                "-bse1",
            )
        val usePassword = !password.isNullOrEmpty()
        if (usePassword) {
            // -p with no value makes 7-Zip ask for the password (twice) on standard input
            args += "-p"
            if (hideNames) args += "-mhe=on"
        }
        args += "--"
        args += archive.absolutePath
        // "./" keeps names starting with - or @ from being read as switches or list files
        names.forEach { args += "./$it" }
        val input = if (usePassword) "$password\n$password\n" else null
        return run(context, workDir, args, input, onPercent, isCancelled)
    }

    /** Tests every file in [archive] (CRC check, and decryption when [password] is set). */
    fun test(
        context: Context,
        archive: File,
        password: String?,
        isCancelled: () -> Boolean,
    ): Result {
        val args = mutableListOf("t", "-bsp0", "-bso1", "-bse1", "--", archive.absolutePath)
        // 7-Zip asks for the password only if the archive needs one
        val input = if (password.isNullOrEmpty()) null else "$password\n"
        return run(context, archive.parentFile!!, args, input, {}, isCancelled)
    }

    /** Extracts [archive] into [outDir] with full paths. */
    fun extract(
        context: Context,
        archive: File,
        outDir: File,
        password: String?,
        isCancelled: () -> Boolean,
    ): Result {
        val args =
            mutableListOf("x", "-bsp0", "-bso1", "-bse1", "-o" + outDir.absolutePath, "--", archive.absolutePath)
        val input = if (password.isNullOrEmpty()) null else "$password\n"
        return run(context, archive.parentFile!!, args, input, {}, isCancelled)
    }

    /** Lists the items in [archive], or returns null if 7-Zip fails. */
    fun list(
        context: Context,
        archive: File,
        password: String?,
        isCancelled: () -> Boolean,
    ): List<Entry>? {
        val args = mutableListOf("l", "-slt", "-ba", "-bso1", "-bse1", "--", archive.absolutePath)
        val input = if (password.isNullOrEmpty()) null else "$password\n"
        val result = run(context, archive.parentFile!!, args, input, {}, isCancelled, keepAllOutput = true)
        if (!result.isOk) return null
        return parseListing(result.output)
    }

    /** Parses the output of `7zz l -slt -ba`. */
    @JvmStatic
    fun parseListing(output: String): List<Entry> {
        val entries = ArrayList<Entry>()
        var path: String? = null
        var size = 0L
        var isDir = false

        fun flush() {
            path?.let { entries += Entry(it, isDir, size) }
            path = null
            size = 0L
            isDir = false
        }

        output.lineSequence().forEach { line ->
            when {
                line.startsWith("Path = ") -> {
                    flush()
                    path = line.removePrefix("Path = ")
                }
                line.startsWith("Size = ") -> size = line.removePrefix("Size = ").trim().toLongOrNull() ?: 0L
                line.startsWith("Attributes = ") -> {
                    val attributes = line.removePrefix("Attributes = ").trim()
                    val posix = attributes.split(' ').getOrNull(1)
                    isDir =
                        if (posix != null && posix.isNotEmpty()) {
                            posix[0] == 'd'
                        } else {
                            attributes.split(' ')[0].contains('D')
                        }
                }
            }
        }
        flush()
        return entries
    }

    private fun run(
        context: Context,
        workDir: File,
        args: List<String>,
        input: String?,
        onPercent: (Int) -> Unit,
        isCancelled: () -> Boolean,
        keepAllOutput: Boolean = false,
    ): Result {
        val binary = binary(context) ?: return Result(EXIT_CANCELLED, "7-Zip is missing from this build")
        val command = listOf(binary.absolutePath, "-sccUTF-8") + args
        val builder = ProcessBuilder(command).directory(workDir).redirectErrorStream(true)
        builder.environment()["LANG"] = "C.UTF-8"
        builder.environment()["LC_ALL"] = "C.UTF-8"
        val process = builder.start()

        try {
            OutputStreamWriter(process.outputStream, Charsets.UTF_8).use { writer ->
                if (input != null) writer.write(input)
            }
        } catch (e: IOException) {
            // 7-Zip already finished or didn't need the input; its exit code tells what happened
        }

        val output = StringBuilder()
        val reader =
            Thread {
                try {
                    readOutput(process, output, onPercent, keepAllOutput)
                } catch (e: IOException) {
                    // The stream closes this way when a cancelled 7-Zip is stopped
                }
            }
        reader.start()

        var cancelled = false
        while (true) {
            val exitCode =
                try {
                    process.exitValue()
                } catch (e: IllegalThreadStateException) {
                    null
                }
            if (exitCode != null) {
                reader.join()
                return Result(if (cancelled) EXIT_CANCELLED else exitCode, synchronized(output) { output.toString() })
            }
            if (!cancelled && isCancelled()) {
                cancelled = true
                process.destroy()
            }
            Thread.sleep(POLL_MS)
        }
    }

    private fun readOutput(
        process: Process,
        output: StringBuilder,
        onPercent: (Int) -> Unit,
        keepAllOutput: Boolean,
    ) {
        InputStreamReader(process.inputStream, Charsets.UTF_8).use { stream ->
            val buffer = CharArray(4096)
            var digits = StringBuilder()
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                for (i in 0 until count) {
                    val c = buffer[i]
                    // Progress looks like " 37% 12 + name", redrawn with backspaces
                    if (c.isDigit()) {
                        digits.append(c)
                    } else {
                        if (c == '%' && digits.isNotEmpty() && digits.length <= 3) {
                            digits.toString().toIntOrNull()?.let(onPercent)
                        }
                        digits = StringBuilder()
                    }
                }
                synchronized(output) {
                    output.append(buffer, 0, count)
                    if (!keepAllOutput && output.length > MAX_OUTPUT_CHARS) {
                        output.delete(0, output.length - MAX_OUTPUT_CHARS)
                    }
                }
            }
        }
    }

    /**
     * Readable error text from 7-Zip's output: its ERROR and WARNING lines, or the last lines
     * if there are none.
     */
    @JvmStatic
    fun errorSummary(output: String): String {
        val lines =
            output.replace("\b", "")
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
        val problems =
            lines.filter {
                it.startsWith("ERROR", ignoreCase = true) ||
                    it.startsWith("WARNING", ignoreCase = true) ||
                    it.contains("Wrong password", ignoreCase = true) ||
                    it.contains("Cannot", ignoreCase = true)
            }
        return (problems.ifEmpty { lines.takeLast(3) }).take(5).joinToString("\n")
    }
}
