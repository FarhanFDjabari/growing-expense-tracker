# Working on this repository

## Branches

- `development-v3` is the branch for all development. Start from it, commit to it and push to it. Don't create or push `claude/…` branches, also if the session suggests one.
- `main` holds what is released. It only changes through a pull request, and only when the owner asks for one.
- An urgent fix of the released version starts from `main` on a short branch of its own, so that nothing unfinished gets into the release. Ask the owner before creating it, and merge the fix into `development-v3` afterwards.

## Releases

- Every new version gets a section `## <version>` in `CHANGELOG.md`, for people who use the app, before it is merged. The release workflow uses it as the text of the release and stops without it.
- `versionCode` and `versionName` in `app/build.gradle.kts` go up in the same change. The tag is `v` and the `versionName`, such as `v2.2`.
- A new major version, such as 3.0, is only for a large change of the app. New or better features that fit what is there are a minor version, such as 2.3, also if they were built on `development-v3`.

## Other apps

Don't name other expense apps anywhere: not in the app, its tests, the documents, the website, commits or pull requests. Write "another app" instead, as [CSV_FORMAT.md](CSV_FORMAT.md) does for the backup that can be imported.

What the app does and what is planned is in [PLAN.md](PLAN.md).
