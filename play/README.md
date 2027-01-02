# The listing on Google Play

Everything to copy into the Play Console. The way there is in [PLAY.md](../PLAY.md).

Texts, answers and pictures are of **version 3.4, the one on `main`.** The pictures were taken with 3.2. Since then, the arrow of the expenses on the card with income and expenses is red, so take the ones with that card again before sending them. Nothing here is about what is only on `development-v4`.

**Start with [CHECKLIST.md](CHECKLIST.md).** It has every step, from the account to the release.

| File | Goes to |
|---|---|
| `en-US/`, `id/` | One folder for each language, see below |
| `icon.png` | The icon, 512 × 512, 32-bit PNG. Google rounds the corners itself |
| [ANSWERS.md](ANSWERS.md) | The declarations, the age rating, and what each permission is for |
| [TESTING.md](TESTING.md) | The invitation for testers, their feedback, and the questions Google asks afterwards |
| `pictures/pictures.html` | What the pictures are made from, see below |

In the folder of a language:

| File | What it is | Limit |
|---|---|---|
| `title.txt` | Name of the app | 30 characters |
| `short.txt` | Short description | 80 |
| `full.txt` | Full description | 4,000 |
| `new.txt` | What's new, for the first release | 500 |
| `banner.png` | The feature graphic | 1024 × 500 |
| `1.png` to `8.png` | Phone, in this order | 2 to 8 pictures, here 1080 × 1920 |
| `tablet-1.png` to `tablet-4.png` | For 7-inch and 10-inch tablets. Not required | Up to 8 pictures, here 1600 × 2560 |

## New pictures

The screens have made-up data. Take new ones when the app looks different. Open `pictures/pictures.html` in a browser window of the size in the table, and take a picture of it:

- `?kind=banner&lang=id`, or `?kind=icon`
- `?kind=shot&lang=id&n=1&screen=…` with a screenshot of 720 × 1520
- `?kind=tablet&lang=id&n=1&screen=…` with one of 1250 × 1905

`n` is the text above the picture, and the texts are in the file.
