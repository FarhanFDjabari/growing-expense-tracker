# Web pages of the app

A home page and a privacy policy, as Google asks for before an app can sign people in to Google Drive. They are plain files without scripts, for `https://www.djabari-dev.my.id`:

| Folder | Address | Content |
|---|---|---|
| `app-pages` | `/app-pages/` | The layout and font, shared by all apps |
| `expense-tracker` | `/expense-tracker/` | The text, pictures and colors of this app |
| `expense-tracker/privacy` | `/expense-tracker/privacy/` | Its privacy policy |
| `expense-tracker/terms` | `/expense-tracker/terms/` | Its terms of service |

Both folders go into `public/` of the website's repository. The website is an Astro project on Vercel, which serves what is in there as it is. The pages stay apart from its own ones on purpose, because those use analytics, and the policy says that these don't.

**Another app:** copy `expense-tracker` under a new name, and put that name into `<base>` at the top of both pages. Change the text, `icon.svg`, the pictures and the colors in `app.css`. Leave `app-pages` as it is.

**Its privacy policy has to be written anew.** The headings can stay, but every sentence says what one app really does. Google compares it with what the app asks for.

**When this app changes what it does with data,** change the policy and its date before the release, together with the texts under Settings, About and legal.
