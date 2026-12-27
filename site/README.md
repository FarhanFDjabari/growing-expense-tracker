# Web pages of the app

A home page and a privacy policy, as Google asks for before an app can sign people in to Google Drive. They are plain files without scripts, for `https://djabari-dev.my.id`:

| Folder | Address | Content |
|---|---|---|
| `app-pages` | `/app-pages/` | The layout and font, shared by all apps |
| `expense-tracker` | `/expense-tracker/` | The text, pictures and colors of this app |
| `expense-tracker/privacy` | `/expense-tracker/privacy/` | Its privacy policy |

Upload both folders next to each other. The links between them are relative.

**Another app:** copy `expense-tracker` under a new name. Change the text, `icon.svg`, the pictures and the colors in `app.css`. Leave `app-pages` as it is.

**Its privacy policy has to be written anew.** The headings can stay, but every sentence says what one app really does. Google compares it with what the app asks for.

**When this app changes what it does with data,** change the policy and its date before the release, together with the texts under Settings, About and legal.
