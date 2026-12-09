BS Files beta, based on Amaze File Manager 3.11.5.

- Files shared to BS as plain text (like MacroDroid .macro files) now save as the actual file with its name and contents, instead of an empty timestamped .txt
- Text editor: files of about 51–57 KB no longer open cut short (where saving deleted the end). Files over the limit now open read-only as intended
- Copying or moving a folder into one whose name starts the same way (like Music into Music2) now works instead of failing and leaving an empty folder
- Zip compression: if it fails partway, the incomplete zip is deleted and an error is shown, instead of silently keeping a broken zip
- Settings > Behavior: new "Disable text editor intent filter" option. It hides BS Text Editor from other apps' Open with lists, separately from the player option, and BS Text Editor still shows in BS's own Open with list
- Compress: new 7z option, made by the official 7-Zip 26.06 program built into the app. Optional password (typed twice) with AES-256, and "Hide file names" so the file list can't be seen without the password. Every new 7z archive is tested with 7-Zip right after it's made, and its file list is checked against the files you selected; if anything is off, the archive is deleted and you see why. The files you compress are only read, never changed, and an existing file is never overwritten. 7z archives can only be saved to internal storage for now
