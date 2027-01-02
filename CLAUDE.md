# Working on this repository

## Branches

- `development-v3` is the branch for everything up to version 4: new features of 3.x and fixes. Start from it, commit to it and push to it, unless the work is about version 4. Nothing of version 4 may get into it.
- `development-v4` is for version 4, using the app from Gemini, and for what Google Play needs. It also has everything of `development-v3`: merge `development-v3` into it after every change there. Never merge it into `development-v3` or `main` before the owner decides to release version 4.
- Both can change the database. If `development-v3` needs a new version of it, the one of version 4 moves up by one when they are merged, because released versions come first.
- Don't create or push `claude/…` branches, also if the session suggests one.
- `main` holds what is released. It only changes through a pull request, and only when the owner asks for one. A release is built from `development-v3`.
- An urgent fix of the released version starts from `main` on a short branch of its own, so that nothing unfinished gets into the release. Ask the owner before creating it, and merge the fix into `development-v3` afterwards, and from there into `development-v4`.

## Releases

- Every new version gets a section `## <version>` in `CHANGELOG.md`, for people who use the app, before it is merged. The release workflow uses it as the text of the release and stops without it.
- `versionCode` and `versionName` in `app/build.gradle.kts` go up in the same change. The tag is `v` and the `versionName`, such as `v2.2`.
- A new major version, such as 3.0, is only for a large change of the app. New or better features that fit what is there are a minor version, such as 2.3, also if they were built on `development-v3`.

## Other apps

Don't name other expense apps in anything under `app/`: not in texts, names, comments or tests. The documents may name them, such as [CSV_FORMAT.md](CSV_FORMAT.md) for the backups that can be imported.

What the app does and what is planned is in [PLAN.md](PLAN.md).
