# Attachments

Status: built, 2026-12-31, for version 3.4. Photos and PDFs that belong to a transaction, such as the slip to a salary. The code is in `data/Attachment.kt`, `transfer/Attachments.kt`, `transfer/AutoBackup.kt`, `ui/AttachmentIntake.kt`, `ui/AttachmentPicker.kt`, `ui/AttachmentViewer.kt` and `ui/form/Attachments.kt`. Rules 50 and 51 in [PLAN.md](PLAN.md) say what holds for them.

## What the user can do

- Up to 10 for each transaction, at the end of its form: a photo from the camera app, pictures, or PDFs. This isn't a field that a layout can leave out, because then nobody would find it.
- See one large, with two fingers to enlarge it, share it, or delete it. Like everything in a form, that counts once the form is saved.
- A paperclip marks transactions that have some.

A receipt can also fill in the form and is then attached to it, see [RECEIPTS.md](RECEIPTS.md).

The camera app and Android's own pickers hand over only what the user chose, so the app has no permission for the camera, photos or files.

## How they are stored

| What | Where |
|---|---|
| The name, the type, the SHA-256 of the content and the size | In the database, with the transaction |
| The file | `files/attachments/`, named by its SHA-256. No other app can read it |

- **The content is the name.** The same file is stored once, a copy that was damaged on the way is noticed, and a file only has to be sent somewhere once.
- **A picture becomes a JPEG** of at most 2,400 pixels on its longer side, turned the right way, without what the camera wrote into it. The original isn't changed.
- **A PDF stays as it is,** up to 10 MB. One with a password, as many salary slips have, can be attached, but not shown here. It opens in another app.
- A file goes when no transaction has it any more. What was chosen in a form that was never saved goes with a later start, a day after.
- A file counts as there only if its size is right, and it is written to the disk before anything relies on it. So a phone that loses its power can't leave an empty one that looks fine.
- A hash from an import is checked before it becomes part of a path.

## Backups

One backup file with everything in it would grow by every photo and be written again with every change. So:

- **Next to the backups, each once.** In a folder they are in `expense-tracker-attachments`, with names for people that end in the first 16 digits of the hash. In Google Drive they are in the same hidden folder as the backups.
- **Attachments first, then the backup that names them.** One that can't be saved doesn't keep the records from being saved. The app says that something is wrong and tries again.
- **Deleted when none of the 3 kept backups names it.** As with backups, only files this installation made.
- If the user deletes some from the folder, they are saved again with the next change.

**Restoring** from Google Drive finds them by itself. A backup in a folder is chosen as a single file, and Android doesn't let the app see what is next to it. So if files are missing, the app asks for the folder.

**Android's own backup** leaves them out, because it keeps 25 MB at most and nothing at all of an app that has more. Moving to a new phone directly takes them along.

## Left out

- Other kinds of files, and pictures in their original size
- Attachments in CSV and Excel files
