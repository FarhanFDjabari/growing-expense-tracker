# Backup in Google Drive

Status: built, 2026-12-26. Tested against a server that answers as Google documents it, and by hand with a real account on a phone. Changing the account was tried there with version 3.2, 2026-12-29. The code is in `transfer/Drive.kt` and `transfer/CloudBackup.kt`, the screens in `ui/CloudScreens.kt`.

## How it works

- **The data stays in the user's account.** The files go from the phone straight into the user's own Google Drive. This app has no server, so whoever publishes it never sees them.
- **The app sees only its own folder.** It asks for one right, `drive.appdata`: a hidden folder for the data of this app. It can't list or open anything else in the Drive.
- **The same files as the backup on the phone:** SQLite files, one for each day, week, month or year with changes, as the user chooses. The newest is updated with every change. The last 3 are kept, and the fourth deletes the earliest. See [CSV_FORMAT.md](CSV_FORMAT.md) and rules 26 and 38 in [PLAN.md](PLAN.md). The app doesn't encrypt them.
- **Attachments are files of their own** in the same folder, uploaded once each, before the backup that names them. They have the type `application/octet-stream`, which tells them from backups. See [ATTACHMENTS.md](ATTACHMENTS.md).
- **The user chooses the account.** Google Play services remember which account was allowed, and would silently give the same one again, also after the backup was turned off. So connecting always asks (`SELECT_ACCOUNT`), and every later request names that account. If the phone knows it by a slightly different address, the usual account is used, but only after checking that it has the same Drive.
- **The right isn't taken back** when the backup is turned off or the account is changed. Google may delete the hidden folder with it, and so the backups. The user can do that in their Google account.
- **It isn't a sync.** Two phones write files of their own, and nothing is merged. Restoring replaces what is on the phone.
- **Uploads wait for a connection.** After a change, the app asks Android to run a job once there is one, also if the app was closed by then.
- Phones without Google Play services don't see any of it. The backup in a folder works there.

| What happens | What the app does |
|---|---|
| No connection, or Google is busy | Tries again by itself. The user sees that it isn't uploaded yet, but no warning |
| The right was taken away | A notice, and a button to allow it again |
| The Drive is full | A notice |
| Google doesn't know the build | Says so. See below |

Turning the backup off leaves the files in the Drive. Disconnecting the app in the settings of Drive deletes the hidden folder with all backups. Uninstalling the app from the phone doesn't.

Each file also carries the name of the phone, so that backups of several phones can be told apart.

## What a build needs

Google only gives the right to apps it knows, by the package name and the certificate they are signed with. There is no key or secret in the app or the repository. Whoever builds the app under another name or with another key needs a project of their own:

1. Create a project in the [Google Cloud console](https://console.cloud.google.com) and enable the **Google Drive API**.
2. Under **Google Auth platform**, choose **External** as the audience. Under **Branding**, fill in the name and email addresses, the home page, the privacy policy and their domain. Without those, the button to publish can stay disabled. The pages of this app are in [site](site/README.md).
3. Under **Data access**, add the scope `https://www.googleapis.com/auth/drive.appdata` and no other. It is non-sensitive, so Google only verifies the branding, not how the app uses the data.
4. Under **Clients**, create a client of the type **Android** for each package name and certificate. A test build has the package name with `.dev` and the debug certificate of the computer that built it. The package name is `dev.djabari.expensetracker` since version 3.7, and was `dev.djabari.growingexpensetracker` before, with the same certificate.
5. Under **Audience**, publish the app. In testing, Google blocks everyone who isn't in the list of test users there, also the developer, and says that the app "has not completed the Google verification process". Access ends after 7 days then.

This prints the SHA-1 of the certificate an APK is signed with:

```bash
apksigner verify --print-certs app.apk
```
