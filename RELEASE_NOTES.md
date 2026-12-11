BS Files beta, based on Amaze File Manager 3.11.5.

- Saving something shared to BS: the save bar now shows the file name in an editable box instead of "Select location to save", and its Save button is the same color as the file list's text. If the folder already has a file with that name, BS says so and keeps the bar up so you can change it. Sharing several files at once still shows "Select location to save"
- Shared text gets a fitting extension instead of always .txt: .html when it starts with <!DOCTYPE html> or <html>, and .json, .xml, .svg, .vcf, .ics, .m3u, .vtt, .srt, .asc, .sh, .py or .js when the text clearly is one of those. Text that another app shares as a specific type (like text/html) now saves too, with that type's extension
- Shared text files no longer start with an empty line when there's no subject, and the subject is only added to .txt files
- Settings > Behavior: new "Hide shares from recents" option, on by default. When another app shares to BS, the save screen stays out of recent apps and closes fully after saving. It doesn't apply when BS was already open
- Tapping Android's "USB drive" notification now lists BS Files as a way to open the drive
