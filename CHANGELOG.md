# BS Files changelog

All releases are betas based on Amaze File Manager 3.11.5. Each entry is compiled from that release's commits, leaving out anything a later commit in the same release undid or replaced.

## v3.11.5.13 (2026-12-13)

- The file list no longer blanks for a moment and fades back in when it reloads. Opening a folder and the reload after a file action now draw the list straight away

## v3.11.5.12 (2026-12-13)

- Side menu: the pencil buttons on bookmarks and servers are gone. Long-press a bookmark or server to edit it
- Side menu: "Quick access" is now "History"
- Side menu: Wi-Fi P2P and Analyze Storage are gone, since they only worked with the Amaze File Utilities app
- BS no longer shows up as a music player, video player, image viewer or PDF/DOCX viewer in other apps' "Open with" lists, and the "Disable player intent filters" setting is gone
- After file actions like delete, rename, new file or folder, copy, move, extract, compress and hide, the list updates without the loading spinner or the rows dropping in, and stays where you were scrolled. After creating, pasting, extracting or compressing, it scrolls to the new files (to whichever sorts first when there are several)
- Settings > Interface: new "Animate file list" option, off by default, for the drop-in animation when a folder opens
- .apkm files can be extracted, like .apks
- Hiding a folder only hides it from BS's list. BS no longer adds or removes a .nomedia file in it
- App manager: "Play store" in an app's ⋮ menu is now "App Store"
- + button: "Cloud Connection" is now "Cloud"

## v3.11.5.11 (2026-12-11)

- File list: rows are more compact, with icons and names further left, less space between the name and the line under it, and the ⋮ buttons lined up with the one in the top bar. The top bar is slightly shorter, and the path bar is shorter and no longer shows the folder and file count
- The line under each name now shows the item count for folders (like "3 items") or the size for files on the left, the permissions (if turned on) in a column that lines up on every row, and the date on the right. Folders that can't be counted, like network folders, show "Folder". Archive contents use the same layout
- Dates are shown as numbers with the full year (like 12/25/2026 | 8:11 PM), in the phone's date order
- Settings > Appearance: new "File list text size" option, from Extra small to Extra large. Default keeps the usual size
- Compress: keyboard autocorrect now works in the archive name box
- Tapping Android's "USB drive" notification now lists BS Files as a way to open the drive

## v3.11.5.10 (2026-12-10)

- Saving something shared to BS: the save bar now shows the file name in an editable box instead of "Select location to save", and its Save button is the same color as the file list's text. If the folder already has a file with that name, BS says so and keeps the bar up so you can change it. Sharing several files at once still shows "Select location to save"
- Shared text gets a fitting extension instead of always .txt: .html when it starts with <!DOCTYPE html> or <html>, and .json, .xml, .svg, .vcf, .ics, .m3u, .vtt, .srt, .asc, .sh, .py or .js when the text clearly is one of those. Text that another app shares as a specific type (like text/html) now saves too, with that type's extension
- Shared text files no longer start with an empty line when there's no subject, and the subject is only added to .txt files
- Settings > Behavior: new "Hide shares from recents" option, on by default. When another app shares to BS, the save screen stays out of recent apps and closes fully after saving. It doesn't apply when BS was already open

## v3.11.5.9 (2026-12-10)

- Plugging in a USB drive now offers to open it in BS Files. It opens the drive straight away: the first time, Android's folder picker opens right at the drive (tap "Use this folder" and "Allow"), and after that the same drive opens with no picker. Tapping the drive in the side menu works the same way
- The side menu shows a USB drive as "USB" instead of "OTG", and as the drive's own name (like "SanDisk 3.2Gen1") once it's open
- BS Black: the path bar no longer turns gray after ejecting a USB drive

## v3.11.5.8 (2026-12-08)

- Files shared to BS as plain text (like MacroDroid .macro files) now save as the actual file with its name and contents, instead of an empty timestamped .txt
- Text editor: files of about 51–57 KB no longer open cut short (where saving deleted the end). Files over the limit now open read-only as intended
- Copying or moving a folder into one whose name starts the same way (like Music into Music2) now works instead of failing and leaving an empty folder
- Zip compression: if it fails partway, the incomplete zip is deleted and an error is shown, instead of silently keeping a broken zip
- Settings > Behavior: new "Disable text editor intent filter" option. It hides BS Text Editor from other apps' Open with lists, separately from the player option, and BS Text Editor still shows in BS's own Open with list
- Compress: new 7z option, made by the official 7-Zip 26.06 program built into the app. Optional password (typed twice) with AES-256, and "Hide file names" so the file list can't be seen without the password. Every new 7z archive is tested with 7-Zip right after it's made, and its file list is checked against the files you selected; if anything is off, the archive is deleted and you see why. The files you compress are only read, never changed, and an existing file is never overwritten. 7z archives can only be saved to internal storage for now

## v3.11.5.7 (2026-12-07)

- The "Grant permission" screen for managing all files now says BS File Manager
- Notifications, permission prompts, SSH warnings, encryption options and the text editor and database reader screens now say BS instead of Amaze
- Removed the email report option from the error screen, along with the leftover feedback email code
- Error screen: Telegram report button removed; the GitHub button now opens this app's GitHub issues
- FTP server's security certificate now names BS File Manager (for newly created certificates)
- Amaze File Utilities prompt reworded
- Removed the leftover Amaze donation code and its Google Play billing library
- Selecting items no longer darkens the top bar, and the selection bar at the bottom now matches the top bar's color
- Settings > Interface: new "Drag scroll handle" option, off by default. When off, the scroll handle only shows your position and touches on it go to the list
- With BS Black, Primary Color (Left Tab), Primary Color (Right Tab), Accent Color and Colored Navigation bar are greyed out, since BS Black sets them. Icon Color still works
- Copy/move paste bar is now the same gray as the toolbar instead of the accent color
- Changing Icon Color while using BS Black no longer replaces your saved bar and accent colors with BS Black's

## v3.11.5.6 (2026-12-07)

- Delete dialog: the checkbox is now "Move to Recycle Bin" and is checked by default. Checked moves items to the Recycle Bin ("Move to Recycle Bin"); unchecked deletes them permanently ("Delete Items Permanently"). The title and text change with the checkbox. Network files and the "Delete permanently" setting still always delete permanently.
- Side menu header now starts below the status bar, with a smaller logo and the "BS File / Manager" title centered beside it with a shadow
- Tapping a side menu item no longer flashes it blue
- Quick access description reads "Files recently accessed in BS"
- Scroll handle is much easier to grab (wider touch area) and only drags when you touch the handle itself; touches elsewhere on the right edge go to the list
- New app icon made for the launcher's circle: the BS badge on a gray folder
- The Recycle Bin now lives in the hidden folder .~RecycleBS instead of .AmazeData; anything already in the old Recycle Bin won't show in the new one
- Settings > Appearance: new "Extract Legacy Icon" entry at the bottom saves the full folder icon as a PNG wherever you choose, to set as the app icon in your launcher

## v3.11.5.5 (2026-12-06)

- App icon shows the whole folder instead of being cropped to a circle
- BS Black: status bar matches the header exactly
- BS Black: + button uses the header color
- BS Black: light gray scroll handle that only appears while scrolling
- Selection toolbar (long press) is docked at the bottom
- Side menu: new BS File Manager header, no highlight on the folder you're browsing, stays open when you leave and come back to the app
- Side menu: "Analyze Storage" and "Recycle Bin"
- Current path is left-aligned and a size smaller
- Settings: Send Feedback and the About page are gone; the version entry links to the GitHub repo
- Settings: backup is now "Import/Export Settings" and saves as BS_Files_Backup_YYYY-MM-DD.json

## v3.11.5.4 (2026-12-06)

- New BS Black theme, first in the theme list and the default for new installs: #333333 toolbar and status bar, black path bar, list and navigation bar, #2D2D2D drawer, light gray secondary text, darker dividers, #222222 dialogs and blue toggles and accent
- List dividers leave the same small gap on the left as on the right
- The loading circle no longer flashes on every folder change; it only shows when a folder takes a while to load
- The side menu no longer slides closed while scrolling it; it needs a clear sideways swipe

## v3.11.5.3 (2026-12-06)

- New app icon that fills the whole launcher circle
- Recent apps shows the app icon instead of a blue circle
- Show headings is off by default

## v3.11.5.2 (2026-12-06)

- Removed the ACRA crash reporting library, so installers no longer flag a tracker

## v3.11.5.1 (2026-12-06)

- First BS Files release, based on Amaze File Manager 3.11.5
- Renamed the app to BS Files
- New package name com.bs.files, so it installs alongside Amaze
- New BS folder icon
- Home screen shortcuts open BS Files
