# Backup in Google Drive

Status: built, 2026-12-26. Tested against a server that answers as Google documents it, not yet with a real account. The code is in `transfer/Drive.kt` and `transfer/CloudBackup.kt`, the screens in `ui/CloudScreens.kt`.

## How it works

- **The data stays in the user's account.** The files go from the phone straight into the user's own Google Drive. This app has no server, so whoever publishes it never sees them.
- **The app sees only its own folder.** It asks for one right, `drive.appdata`: a hidden folder for the data of this app. It can't list or open anything else in the Drive.
- **The same files as the backup on the phone:** one CSV per day, for the last 7 days with changes. See [CSV_FORMAT.md](CSV_FORMAT.md) and rules 26 and 38 in [PLAN.md](PLAN.md). The app doesn't encrypt them.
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
2. Under **Google Auth platform**, fill in the branding, and choose **External** as the audience.
3. Under **Data access**, add the scope `https://www.googleapis.com/auth/drive.appdata`. It is a non-sensitive scope, so Google doesn't have to review the app.
4. Under **Clients**, create a client of the type **Android** for each package name and certificate. A test build has the package name with `.dev` and the debug certificate of the computer that built it.
5. Under **Audience**, publish the app. In testing, only listed people can use it, and the right ends after 7 days.

This prints the SHA-1 of the certificate an APK is signed with:

```bash
apksigner verify --print-certs app.apk
```
