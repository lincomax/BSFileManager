/*
 * Copyright (c) 2020 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.archive

import java8.nio.file.Path
import java8.nio.file.ProviderMismatchException
import java.io.IOException

fun Path.archiveAddPassword(password: String) {
    this as? ArchivePath ?: throw ProviderMismatchException(toString())
    fileSystem.addPassword(password)
}

val Path.archiveFile: Path
    get() {
        this as? ArchivePath ?: throw ProviderMismatchException(toString())
        return fileSystem.archiveFile
    }

// BS
@Throws(IOException::class)
fun Path.archiveEnsureEntries() {
    this as? ArchivePath ?: throw ProviderMismatchException(toString())
    fileSystem.ensureEntries(this)
}

fun Path.archiveRefresh() {
    this as? ArchivePath ?: throw ProviderMismatchException(toString())
    fileSystem.refresh()
}

fun Path.createArchiveRootPath(): Path =
    ArchiveFileSystemProvider.getOrNewFileSystem(this).rootDirectory

/** BS: sorts files from the same archive into the order that's the quickest to extract them in */
fun List<Path>.sortedByArchivePosition(): List<Path> {
    val fileSystem = (firstOrNull() as? ArchivePath)?.fileSystem
    return if (fileSystem != null && all { it.fileSystem == fileSystem }) {
        fileSystem.sortByPosition(this)
    } else {
        this
    }
}

// BS
val Path.isSevenZipUsed: Boolean
    get() = this is ArchivePath && fileSystem.isSevenZipUsed
