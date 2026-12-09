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

/**
 * Creates a 7z archive with 7-Zip, then checks it: 7-Zip tests every file (with the password, if
 * there is one), and the archive's file list must match the files that were selected. If anything
 * fails or is cancelled, the archive is deleted. The selected files are only read, never changed.
 */
class SevenZipCompressor(
    private val context: Context,
    private val sources: List<File>,
    private val archive: File,
    private val password: String?,
    private val hideNames: Boolean,
) {
    sealed class Outcome {
        object Success : Outcome()

        object Cancelled : Outcome()

        class Failure(val message: String) : Outcome()
    }

    fun compress(
        onPercent: (Int) -> Unit,
        isCancelled: () -> Boolean,
    ): Outcome {
        if (!SevenZipCli.isAvailable(context)) {
            return Outcome.Failure("7-Zip is missing from this build")
        }
        if (sources.isEmpty()) return Outcome.Failure("Nothing to compress")
        val workDir = sources[0].absoluteFile.parentFile ?: return Outcome.Failure("No parent folder")
        if (sources.any { it.absoluteFile.parentFile != workDir }) {
            return Outcome.Failure("Selected items must be in the same folder")
        }
        if (archive.exists()) {
            // Never add to or replace an existing file
            return Outcome.Failure("${archive.name} already exists")
        }
        val expected = expectedEntries(workDir)

        val created =
            SevenZipCli.create(
                context,
                archive,
                workDir,
                sources.map { it.name },
                password,
                hideNames,
                onPercent,
                isCancelled,
            )
        if (created.exitCode == SevenZipCli.EXIT_CANCELLED) return deleteAnd(Outcome.Cancelled)
        if (!created.isOk) {
            return deleteAnd(Outcome.Failure(SevenZipCli.errorSummary(created.output)))
        }

        val tested = SevenZipCli.test(context, archive, password, isCancelled)
        if (tested.exitCode == SevenZipCli.EXIT_CANCELLED) return deleteAnd(Outcome.Cancelled)
        if (!tested.isOk) {
            return deleteAnd(Outcome.Failure("Check failed: " + SevenZipCli.errorSummary(tested.output)))
        }

        val listed =
            SevenZipCli.list(context, archive, password, isCancelled)
                ?: return deleteAnd(
                    if (isCancelled()) Outcome.Cancelled else Outcome.Failure("Check failed: can't list the archive"),
                )
        val problem = compare(expected, listed)
        if (problem != null) return deleteAnd(Outcome.Failure("Check failed: $problem"))

        return Outcome.Success
    }

    private fun expectedEntries(workDir: File): Map<String, SevenZipCli.Entry> {
        val entries = LinkedHashMap<String, SevenZipCli.Entry>()
        sources.forEach { source ->
            source.walkTopDown().forEach { file ->
                val path = file.relativeTo(workDir).invariantSeparatorsPath
                val isDir = file.isDirectory
                entries[path] = SevenZipCli.Entry(path, isDir, if (isDir) 0L else file.length())
            }
        }
        return entries
    }

    private fun compare(
        expected: Map<String, SevenZipCli.Entry>,
        listed: List<SevenZipCli.Entry>,
    ): String? {
        val actual = listed.associateBy { it.path }
        expected.values.firstOrNull { it.path !in actual }?.let { return "${it.path} is missing" }
        actual.values.firstOrNull { it.path !in expected }?.let { return "unexpected ${it.path}" }
        expected.values.forEach { item ->
            val got = actual.getValue(item.path)
            if (got.isDirectory != item.isDirectory) return "${item.path} has the wrong type"
            if (!item.isDirectory && got.size != item.size) return "${item.path} changed size"
        }
        return null
    }

    private fun deleteAnd(outcome: Outcome): Outcome {
        if (archive.exists()) archive.delete()
        return outcome
    }
}
