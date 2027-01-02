/*
 * BS: the "BS Icons" setting. The icons are SVG files in assets/bs_icons, and types.txt there says
 * which one each file type gets.
 */

package me.zhanghai.android.files.filelist

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import android.widget.ImageView
import androidx.annotation.DimenRes
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGParseException
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.file.icon
import me.zhanghai.android.files.file.iconRes
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat
import java.io.IOException

private const val ICONS_DIRECTORY = "bs_icons"
private const val MAX_BITMAPS_SIZE = 8 * 1024 * 1024

object BsIcons {
    const val FOLDER = "folder"

    val isEnabled: Boolean
        get() = Settings.BS_ICONS.valueCompat

    /** Icon names by extension, which starts with a dot, or by whole file name */
    private val typeToIconName: Map<String, String> by lazy { loadTypes() }

    /** Drawn icons by name and size, so that each is only read and drawn once */
    private val bitmaps = object : LruCache<Pair<String, Int>, Bitmap>(MAX_BITMAPS_SIZE) {
        override fun sizeOf(key: Pair<String, Int>, value: Bitmap): Int = value.byteCount
    }

    private fun loadTypes(): Map<String, String> {
        val types = mutableMapOf<String, String>()
        try {
            application.assets.open("$ICONS_DIRECTORY/types.txt").bufferedReader().useLines {
                for (line in it) {
                    if (line.startsWith("#") || ':' !in line) {
                        continue
                    }
                    val iconName = line.substringBefore(':').trim()
                    for (type in line.substringAfter(':').split(' ')) {
                        if (type.isNotEmpty()) {
                            types[type] = iconName
                        }
                    }
                }
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
        return types
    }

    fun getIconName(fileName: String, mimeType: MimeType, isDirectory: Boolean): String {
        if (isDirectory) {
            return FOLDER
        }
        val name = fileName.lowercase()
        typeToIconName[name]?.takeIf { !name.startsWith(".") }?.let { return it }
        // the longest extension first, for ones like .tar.gz
        var dotIndex = name.indexOf('.', 1)
        while (dotIndex != -1) {
            typeToIconName[name.substring(dotIndex)]?.let { return it }
            dotIndex = name.indexOf('.', dotIndex + 1)
        }
        if (mimeType.value == "inode/symlink") {
            return "inode-symlink"
        }
        return when (mimeType.icon) {
            MimeTypeIcon.APK -> "application-apk"
            MimeTypeIcon.ARCHIVE -> "package-x-generic"
            MimeTypeIcon.AUDIO -> "audio-x-generic"
            MimeTypeIcon.CALENDAR -> "x-office-calendar"
            MimeTypeIcon.CERTIFICATE -> "application-certificate"
            MimeTypeIcon.CODE -> "text-x-script"
            MimeTypeIcon.CONTACT -> "stock_addressbook"
            MimeTypeIcon.DIRECTORY -> FOLDER
            MimeTypeIcon.DOCUMENT, MimeTypeIcon.WORD -> "x-office-document"
            MimeTypeIcon.EBOOK -> "application-epub+zip"
            MimeTypeIcon.EMAIL -> "message-rfc822"
            MimeTypeIcon.FONT -> "font-x-generic"
            MimeTypeIcon.GENERIC -> "unknown"
            MimeTypeIcon.IMAGE -> "image-x-generic"
            MimeTypeIcon.PDF -> "application-pdf"
            MimeTypeIcon.PRESENTATION, MimeTypeIcon.POWERPOINT -> "x-office-presentation"
            MimeTypeIcon.SPREADSHEET, MimeTypeIcon.EXCEL -> "x-office-spreadsheet"
            MimeTypeIcon.TEXT -> "text-x-generic"
            MimeTypeIcon.VIDEO -> "video-x-generic"
        }
    }

    /** The icon drawn [size] pixels wide and high, or null if it can't be */
    fun getBitmap(iconName: String, size: Int): Bitmap? {
        val key = iconName to size
        bitmaps.get(key)?.let { return it }
        val bitmap = try {
            val svg = application.assets.open("$ICONS_DIRECTORY/$iconName.svg")
                .use { SVG.getFromInputStream(it) }
            // fill the bitmap instead of using the size in the file
            svg.setDocumentWidth("100%")
            svg.setDocumentHeight("100%")
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                .also { svg.renderToCanvas(Canvas(it)) }
        } catch (e: IOException) {
            e.printStackTrace()
            return null
        } catch (e: SVGParseException) {
            e.printStackTrace()
            return null
        }
        bitmaps.put(key, bitmap)
        return bitmap
    }
}

/**
 * Shows the icon of a file's type, from BS Icons if they're on. It's drawn as big as thumbnails and
 * scaled down where the view is smaller.
 */
fun ImageView.setFileIcon(file: FileItem, fileName: String = file.name) {
    val bitmap = if (BsIcons.isEnabled) {
        val iconName = BsIcons.getIconName(fileName, file.mimeType, file.attributes.isDirectory)
        getBsIconBitmap(iconName, R.dimen.large_icon_size)
    } else {
        null
    }
    if (bitmap != null) {
        setImageBitmap(bitmap)
    } else {
        setImageResource(file.mimeType.iconRes)
    }
}

/** Shows the large folder of the grid */
fun ImageView.setDirectoryThumbnail() {
    val bitmap = if (BsIcons.isEnabled) {
        getBsIconBitmap(BsIcons.FOLDER, R.dimen.bs_icon_directory_thumbnail_size)
    } else {
        null
    }
    if (bitmap != null) {
        setImageBitmap(bitmap)
    } else {
        setImageResource(R.drawable.file_directory_thumbnail)
    }
}

private fun ImageView.getBsIconBitmap(iconName: String, @DimenRes sizeRes: Int): Bitmap? =
    BsIcons.getBitmap(iconName, resources.getDimensionPixelSize(sizeRes))
