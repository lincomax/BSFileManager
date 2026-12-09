/*
 * Copyright (C) 2014-2023 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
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

package com.amaze.filemanager.utils

import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract
import androidx.annotation.RequiresApi
import androidx.documentfile.provider.DocumentFile

/** BS Files: finds the plugged-in USB drive and the folder access granted to it before. */
@RequiresApi(Build.VERSION_CODES.N)
object UsbDrive {
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    /** The mounted USB drive volume, or null if none is mounted yet. */
    @JvmStatic
    fun findVolume(context: Context): StorageVolume? {
        val sm = context.getSystemService(StorageManager::class.java) ?: return null
        return sm.storageVolumes.firstOrNull { volume ->
            val mounted =
                volume.state == Environment.MEDIA_MOUNTED ||
                    volume.state == Environment.MEDIA_MOUNTED_READ_ONLY
            // USB drives aren't readable by path; Android mounts them under /mnt/media_rw
            mounted &&
                volume.isRemovable &&
                volume.uuid != null &&
                Utils.getVolumeDirectory(volume).path.startsWith(OTGUtil.PREFIX_MEDIA_REMOVABLE)
        }
    }

    /** Name the drive reports, like "SanDisk 3.2Gen1", or null if it reports none. */
    @JvmStatic
    fun deviceName(context: Context): String? {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return null
        return usbManager.deviceList.values
            .firstOrNull { device ->
                (0 until device.interfaceCount).any {
                    device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE
                }
            }?.productName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /** Access granted to this drive earlier and kept, so the picker can be skipped. */
    @JvmStatic
    fun findSavedRoot(
        context: Context,
        volume: StorageVolume,
    ): Uri? {
        val uuid = volume.uuid ?: return null
        return context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission && it.isWritePermission }
            .map { it.uri }
            .filter { uri ->
                uri.authority == EXTERNAL_STORAGE_AUTHORITY &&
                    runCatching { DocumentsContract.getTreeDocumentId(uri) }
                        .getOrNull()
                        ?.startsWith("$uuid:") == true
            }
            // prefer the drive's root over a folder on it
            .sortedBy { DocumentsContract.getTreeDocumentId(it).length }
            .firstOrNull { uri ->
                runCatching { DocumentFile.fromTreeUri(context, uri)?.canRead() == true }
                    .getOrDefault(false)
            }
    }

    /** Folder picker opened at the drive's root (Android 10+), or the plain picker. */
    @JvmStatic
    fun pickerIntent(volume: StorageVolume?): Intent {
        val intent =
            if (volume != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                volume.createOpenDocumentTreeIntent()
            } else {
                Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            }
        return intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
    }

    /** Keeps the granted access so the same drive opens without the picker next time. */
    @JvmStatic
    fun saveRoot(
        context: Context,
        uri: Uri,
    ) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }
}
