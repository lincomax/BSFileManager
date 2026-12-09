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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amaze.filemanager.filesystem.compressed.sevenz.SevenZFile
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Random

/**
 * Compresses tricky folders with the bundled 7-Zip, extracts them again and compares every file.
 */
@RunWith(AndroidJUnit4::class)
class SevenZipRoundTripTest {
    private lateinit var context: Context
    private lateinit var root: File
    private lateinit var sourceDir: File
    private lateinit var sources: List<File>

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue("7-Zip binary missing", SevenZipCli.isAvailable(context))
        root = File(context.cacheDir, "7z-test").apply { deleteRecursively() }
        sourceDir = File(root, "src").apply { mkdirs() }
        val random = Random(7)

        val folder = File(sourceDir, "Fötos 日本 folder").apply { mkdirs() }
        File(folder, "empty folder").mkdirs()
        File(folder, "nested/deeper/deepest").mkdirs()
        File(folder, "nested/deeper/deepest/note.txt").writeText("deep\n")
        File(folder, "zero bytes.txt").writeBytes(ByteArray(0))
        File(folder, "-starts with dash.txt").writeText("dash")
        File(folder, "@starts with at.txt").writeText("at")
        File(folder, ".hidden").writeText("hidden")
        File(folder, "random 5mb.bin").writeBytes(ByteArray(5 * 1024 * 1024).also { random.nextBytes(it) })
        // Big and compressible, so 7-Zip uses several threads
        File(folder, "text.txt").writeText(buildString { repeat(800_000) { append("line $it of text\n") } })
        val single = File(sourceDir, "single file.txt").apply { writeText("single") }
        sources = listOf(folder, single)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun noPassword() {
        val archive = File(root, "plain.7z")
        assertSuccess(SevenZipCompressor(context, sources, archive, null, true).compress({}, { false }))
        assertNotNull(SevenZipCli.list(context, archive, null) { false })
        assertExtractsIdentical(archive, null)
    }

    @Test
    fun passwordWithHiddenNames() {
        val password = "pässwörd 🔑 1"
        val archive = File(root, "hidden.7z")
        assertSuccess(SevenZipCompressor(context, sources, archive, password, true).compress({}, { false }))

        // File names can't be listed without the password
        assertNull(SevenZipCli.list(context, archive, null) { false })
        assertFalse(SevenZipCli.test(context, archive, "wrong", { false }).isOk)
        assertFalse(SevenZipCli.test(context, archive, null, { false }).isOk)
        assertTrue(SevenZipCli.test(context, archive, password, { false }).isOk)
        assertExtractsIdentical(archive, password)
    }

    @Test
    fun passwordWithVisibleNames() {
        val password = "visible-names"
        val archive = File(root, "visible.7z")
        assertSuccess(SevenZipCompressor(context, sources, archive, password, false).compress({}, { false }))

        val listed = SevenZipCli.list(context, archive, null) { false }
        assertNotNull("names should be listable without the password", listed)
        assertTrue(listed!!.any { it.path == "single file.txt" })
        assertFalse(SevenZipCli.test(context, archive, "wrong", { false }).isOk)
        assertExtractsIdentical(archive, password)
    }

    @Test
    fun builtInReaderOpensPasswordArchive() {
        // BS's own 7z viewer and extractor must be able to open what 7-Zip creates
        val password = "built-in reader"
        val archive = File(root, "reader.7z")
        assertSuccess(SevenZipCompressor(context, sources, archive, password, true).compress({}, { false }))

        var failedWithoutPassword = false
        try {
            SevenZFile(archive).use { it.nextEntry }
        } catch (e: IOException) {
            failedWithoutPassword = true
        }
        assertTrue("opened without a password", failedWithoutPassword)

        var files = 0
        SevenZFile(archive, password.toCharArray()).use { sevenZ ->
            while (true) {
                val entry = sevenZ.nextEntry ?: break
                val source = File(sourceDir, entry.name)
                assertTrue(entry.name, source.exists())
                assertEquals(entry.name, source.isDirectory, entry.isDirectory)
                if (!entry.isDirectory) {
                    val content = ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = sevenZ.read(buffer)
                        if (count < 0) break
                        content.write(buffer, 0, count)
                    }
                    assertArrayEquals(entry.name, source.readBytes(), content.toByteArray())
                    files++
                }
            }
        }
        assertEquals(sourceDir.walkTopDown().count { it.isFile }, files)
    }

    @Test
    fun existingFileIsNotTouched() {
        val archive = File(root, "exists.7z").apply { writeText("keep me") }
        val outcome = SevenZipCompressor(context, sources, archive, null, true).compress({}, { false })
        assertTrue(outcome is SevenZipCompressor.Outcome.Failure)
        assertEquals("keep me", archive.readText())
    }

    @Test
    fun cancelDeletesArchive() {
        val archive = File(root, "cancelled.7z")
        var progressSeen = false
        val outcome =
            SevenZipCompressor(context, sources, archive, "pw", true)
                .compress({ progressSeen = true }, { progressSeen })
        assertTrue("expected Cancelled, got $outcome", outcome is SevenZipCompressor.Outcome.Cancelled)
        assertFalse(archive.exists())
    }

    @Test
    fun progressIsReported() {
        val archive = File(root, "progress.7z")
        val percents = ArrayList<Int>()
        assertSuccess(SevenZipCompressor(context, sources, archive, null, true).compress({ percents += it }, { false }))
        assertTrue("no progress reported", percents.isNotEmpty())
        assertTrue(percents.all { it in 0..100 })
    }

    @Test
    fun parsesListing() {
        val entries =
            SevenZipCli.parseListing(
                """
                Path = dir
                Size = 0
                Attributes = D drwxr-xr-x

                Path = dir/a b.txt
                Size = 12
                Attributes = A -rw-r--r--
                """.trimIndent(),
            )
        assertEquals(
            listOf(SevenZipCli.Entry("dir", true, 0), SevenZipCli.Entry("dir/a b.txt", false, 12)),
            entries,
        )
    }

    private fun assertSuccess(outcome: SevenZipCompressor.Outcome) {
        if (outcome is SevenZipCompressor.Outcome.Failure) throw AssertionError(outcome.message)
        assertTrue("expected Success, got $outcome", outcome is SevenZipCompressor.Outcome.Success)
    }

    private fun assertExtractsIdentical(
        archive: File,
        password: String?,
    ) {
        val outDir = File(root, "out-" + archive.nameWithoutExtension).apply { mkdirs() }
        val result = SevenZipCli.extract(context, archive, outDir, password) { false }
        assertTrue(result.output, result.isOk)
        val expected = sourceDir.walkTopDown().filter { it != sourceDir }.map { it.relativeTo(sourceDir).path }.toSortedSet()
        val actual = outDir.walkTopDown().filter { it != outDir }.map { it.relativeTo(outDir).path }.toSortedSet()
        assertEquals(expected, actual)
        expected.forEach { path ->
            val a = File(sourceDir, path)
            val b = File(outDir, path)
            assertEquals(path, a.isDirectory, b.isDirectory)
            if (a.isFile) assertArrayEquals(path, a.readBytes(), b.readBytes())
        }
    }
}
