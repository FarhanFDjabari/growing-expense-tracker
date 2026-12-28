# Security policy

## Supported versions

Only the newest [release](https://github.com/FarhanFDjabari/growing-expense-tracker/releases) gets security fixes. Older versions don't, so please update first.

## Reporting a weakness

Please don't open a public issue for it. Everyone could read how to use the weakness before there is a fix.

- Use **Report a vulnerability** under the Security tab of this repository. Only the maintainer sees it.
- Or write to farhanf@djabari-dev.my.id.

It helps to say:

- the version of the app, and the phone and Android version
- what someone could do with it
- the steps to reproduce it, or a file that shows it

Please use made-up data. Leave out your own transactions, backups and API keys.

This is a personal project, so there is no fixed time for an answer and no reward. After a fix is released, the weakness is described in the [changelog](CHANGELOG.md), with your name if you like.

## What counts

A weakness is, for example, a way for

- another app to read or change what is recorded, or to get the API key or access to Google Drive
- a file, a notification, an exchange rate or an answer of an AI to do more than it should, or to make the app unusable
- data to leave the phone without the user having chosen that

These are known and not weaknesses:

- Exports and backups aren't encrypted. The app says so.
- The app lock is off until the user turns it on, hides data and encrypts nothing. While it is locked, the quick entry still records. A way to **see** recorded data past the lock is a weakness.
- Anything that needs a rooted phone, or a changed copy of the app.
- Weaknesses in Android, Google's services or an AI service. Please report those to them.

How the app protects its data is in the [README](README.md#security). For other bugs and ideas, please [open an issue](https://github.com/FarhanFDjabari/growing-expense-tracker/issues).
