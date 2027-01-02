# Receipts

Status: built for version 3.6, 2027-01-02. The code is in `receipts/`, `ui/form/ReceiptEntry.kt`, `ui/form/Entry.kt`, `ui/form/QuickEntry.kt` and `quick/SharedReceiptActivity.kt`. Rule 53 in [PLAN.md](PLAN.md) says what holds for it.

A receipt, an invoice or the screenshot of a payment fills in the form for a transaction and is attached to it. The app calls all of them receipts, because a bill is something that still has to be paid.

## What the user can do

- **In the form for a new transaction,** tap the receipt next to the microphone: take a photo, or choose a picture or a PDF.
- **In the quick entry,** also over another app, tap the same icon. What was read is a card below the receipt. A correction such as "no, 50k" or "dari bca" changes only what it names. "Split by 4" needs Gemini Nano.
- **From another app,** share a picture or PDF with this one. The form opens with it.
- Check what was filled in and save it. Nothing is recorded before that, and what the user already changed by hand stays.
- If the amount isn't sure, tap one of the other amounts on the receipt.

## How it is read

| Step | By what | Where |
|---|---|---|
| Letters | ML Kit Text Recognition | On the phone |
| The total, the day, the shop, what it was paid with | Fixed rules, `ReceiptReader` | On the phone |
| The same once more, by itself | Gemini Nano, if it is on | On the phone |
| The same once more, after a tap | The AI that the user connected | Gets only the text |

- **The original is read, the smaller one is kept.** An attachment has at most 2,400 pixels, which is too little for the letters of a long receipt. So the photo stays as it is for the moment of reading, in the cache. Of a PDF, the first 4 pages are read.
- **Rows first.** ML Kit finds "TOTAL" and "45.300" as separate pieces. `rowsOf` puts them next to each other again, also if the phone was held askew.
- **The total** is next to or below words such as "Grand Total", "Total Belanja" or "Total". If the cash less the change is the same, it is sure. "Total Item" and "Sub Total" don't count. Without such a word it is the largest amount, and then the app says what else it could be.
- **The day** is the latest one that isn't in the future.
- **The category** is the one the user had for this shop before, or else one that fits the shop or what was bought.
- **The source** is only chosen if one of the user's own is named. The bank on a receipt is often that of the shop.
- **One receipt is one payment.** Splitting it by item would mean correcting every item that was read wrong.

## What an AI may do

- It gets the text, never the picture. Before a connected AI gets it, the numbers of cards, accounts and phones and email addresses are taken out, as far as the app recognizes them.
- An amount only counts if it is on the receipt.
- Gemini Nano can't change a total that the receipt confirms, and not what the user changed in the meantime.
- The text of a receipt was written by someone else. At worst, it can make the AI fill in the form wrong. It can't do anything else.

## Payments that are there already

Many payments are recorded before their receipt, such as from a notification. If one has the same amount, currency and direction, a day before or after at most, the app shows it and offers to attach the receipt there. If the same file is attached somewhere already, it says so. A payment from a notification that still waits to be checked isn't compared. Neither is anything while the app is locked, because the quick entry then shows nothing that was recorded, so the same payment could be added twice.

## What it needs

- **Google Play services,** which download the model once, for all apps. With the model inside, the app would be more than five times as large. Without a connection that first time, the receipt is attached, and the user can try again.
- **No permission.** The camera app takes the photo.
- Google's library reports to Google how it is used: the phone's model, identifiers, times and errors, but not the picture or the text. It starts with the first receipt, not with the app.

## Left out

- Several transactions from one file, such as the statement of a bank
- PDFs with a password
- Handwriting
