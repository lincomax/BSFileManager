# BS File Manager changelog

Based on Material Files. Each entry is compiled from that release's commits, leaving out anything a later commit in the same release undid or replaced.

## v1.7.5.5 (not yet built)

- At the top of a list, new files and folders that go above the first one show right away, without scrolling up
- After extracting, compressing, pasting or making a new file or folder, the list scrolls to what was added. If you scroll before it's done, it stays where you are
- New setting "BS Icons" in Settings > Interface, off by default: colored icons for files and folders, matched to over 1,200 file types. Turn on "Large icons" too to see them as big as thumbnails
- About now credits the icons' artists

## v1.7.5.4 (2026-12-30)

- 7z and zip archives in the phone's storage are now made, opened and extracted by the official 7-Zip. Extracting many files is a lot faster. Every new archive is unpacked as a test and checked for missing files before it's kept. If anything goes wrong, you get an error instead of a broken archive
- Password-protected 7z: when compressing, pick .7z and type a password. "Hide file names" is on by default
- Password-protected 7z archives also open and extract, whether their file names are hidden or not. This only works in the phone's storage, so copy ones from a server over first
- Password dialogs for archives say when a password was wrong
- When creating an archive, the keyboard's next key goes to the password instead of creating it right away
- Thin lines between files and folders are now on by default. Turn off "Row separators" in Settings to hide them
- Copying, moving, compressing and extracting show a popup with the progress if they take a while. "Hide" moves it to the notifications, and tapping the notification brings it back
- A short message says whether it worked. If the progress was in the notifications, one stays there with the result
- Checking "Only for this folder" keeps the sort menu open
- New setting "Hide text editor from other apps" in Settings > Behavior. The text editor still opens files from BS File Manager
- Pinned files and folders have a small ^ in the corner of their icon instead of a circled arrow
- About moved from the sidebar to the bottom of Settings

## v1.7.5.3 (2026-12-27)

- Folders in lists show how many items they hold, including hidden ones when "Show hidden" is on. Folders in network storage and archives, and those Android keeps closed, just say "Folder"
- Folders show their modified date too, and dates in lists are now in full with the time, on the right
- Counts and dates of folders update by themselves when you come back to the app
- The top bar and path bar are a little shorter, which leaves more room for the list, and the path is in smaller, regular text
- The three dots in file rows line up with the ones in the top bar, and tapping right above or below them opens the menu instead of the file
- File rows are more compact, with smaller text, so more of them fit on the screen
- Long file names wrap, so you can see all of them. Turn off "Wrap long file names" in Settings to keep them on one line
- New "Row separators" setting for thin lines between files and folders

## v1.7.5.2 (2026-12-25)

- Settings > Behavior > Standard folders: long-press a folder to type a custom path for it. Leave it empty to go back to the default
- Recycle Bin: fixed the error that kept anything inside a folder from being moved there
- About screen: shows the name BS File Manager, links to its own GitHub page and no longer has the Author card. Material Files is still credited under Licenses

## v1.7.5.1 (2026-12-24)

- The main screen is now three windows: Local, Recycle Bin and Network. Swipe between them in either direction, or tap their icons in the top bar. They wrap around, so you never hit an end
- Recycle Bin: Delete now moves things there by default. Uncheck "Move to Recycle Bin" in the delete dialog to delete for good. Files in network storage and archives are always deleted for good
- Recycle Bin window: restore items, delete them for good or empty the bin. Search and sort work there too
- Settings > Behavior: new "Auto-delete from Recycle Bin" option, from 3 to 30 days, off by default
- Network window: lists your saved SMB, FTPS, SFTP and WebDAV servers, with search, sort and a + button to add one
- Pin to top: keeps files and folders above everything else in their folder. It's in the file ⋮ menu, and in the selection bar's ⋮ menu for several at once
- Selecting files shows the action bar at the bottom of the screen
- Copying or cutting shows a Paste button above the + button instead of a bar
- Settings > Interface: new "Large icons" option, off by default, makes icons in lists as big as thumbnails
- Settings > Interface: new "Top bar menu" and "File menu" options to reorder or hide their items
- The file ⋮ menu always opens in the middle of the screen
- Press back twice to exit
- Dialogs keep more of their space when the keyboard is open
- "Internal shared storage" is now "Internal Storage", and "Show hidden files" is now "Show hidden"
- New FTP servers have to use encryption (FTPS)
- Saved server passwords are left out of Android backups
- Firebase analytics and crash reporting are removed
- New app icon. The app has its own ID, so it installs alongside Material Files
