<p align="center">
  <img src="docs/images/logo.svg" width="112" alt="Amantran logo">
</p>

<h1 align="center">Amantran</h1>

<p align="center">
  Send your invitation card to every guest on WhatsApp, with their name written on it.<br>
  An Android app in English, हिन्दी and ગુજરાતી.
</p>

<p align="center">
  <img src="docs/images/screens/1-card.png" width="250" alt="Your card, with the spot for the guest's name">
  <img src="docs/images/screens/4-languages.png" width="250" alt="Guests in English, Hindi and Gujarati, with names spelled in each">
  <img src="docs/images/screens/5-preview.png" width="250" alt="How the card and message look for one guest">
</p>

## What it does

You choose your invitation card once. Amantran writes each guest's name on it, in the guest's own
language, and opens WhatsApp with the card and a message ready. You tap Send.

- **Your own card.** Use a photo or PDF of the card you already have. Your file is never changed.
- **Names in three scripts.** English, Hindi or Gujarati letters for each guest. If you fix a spelling, the
  app remembers it.
- **A message in each guest's language.** Start from a ready-made message or write your own. Tags like
  `{name}` and `{date}` are filled in for each guest.
- **WhatsApp formatting.** Bold, italic and strikethrough look the same in WhatsApp as in the app.
- **WhatsApp or WhatsApp Business.** Choose either one in Settings.

## How it works

The app takes you through seven steps.

| Step | What you do |
| --- | --- |
| 1. Your card | Choose a photo or PDF of your card. Show the app where the name goes. You do this only once. |
| 2. Guests | Pick guests from your contacts, type them in, paste a list, or import a `.vcf` or `.csv` file. |
| 3. Check names | Names are cleaned up for the card ("Prem College" becomes "Prem"). Fix any name, or add Shri, Smt., bhai, ben or "& Family" with one tap. |
| 4. Guest languages | Choose English, Hindi or Gujarati for each guest. Their name is spelled in that language's letters. |
| 5. Message | Write one message for each language, or use the ready-made one. You see exactly how it will look for a guest. |
| 6. Final check | See who gets which message. Tap a guest to see exactly what they will get. |
| 7. Send | WhatsApp opens each guest's chat with the card and message ready. You tap Send there. You can also change one guest's card or message without changing anyone else's. |

To send faster, allow "Display over other apps". A small **Next guest** button then floats over WhatsApp:
tap it after each Send and the next guest's chat opens.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/screens/1-card.png" width="250" alt=""><br><sub>1. Your card</sub></td>
    <td align="center"><img src="docs/images/screens/2-guests.png" width="250" alt=""><br><sub>2. Guests</sub></td>
    <td align="center"><img src="docs/images/screens/3-names.png" width="250" alt=""><br><sub>3. Check names</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/screens/4-languages.png" width="250" alt=""><br><sub>4. Guest languages</sub></td>
    <td align="center"><img src="docs/images/screens/5-message.png" width="250" alt=""><br><sub>5. Message</sub></td>
    <td align="center"><img src="docs/images/screens/5-formatting.png" width="250" alt=""><br><sub>Bold, italic and strikethrough</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/screens/5-preview.png" width="250" alt=""><br><sub>How it looks for one guest</sub></td>
    <td align="center"><img src="docs/images/screens/6-final-check.png" width="250" alt=""><br><sub>6. Final check</sub></td>
    <td align="center"><img src="docs/images/screens/7-send.png" width="250" alt=""><br><sub>7. Send</sub></td>
  </tr>
</table>

<sub>The card, guests and numbers in these pictures are made up.</sub>

## Your guests stay private

- Your card, guest list and messages are saved only on your phone. There is no account and no sign-in.
- Names are spelled and messages are translated on the phone. The translator downloads each language
  once, so it needs the internet the first time.
- Amantran never reads or taps anything inside WhatsApp. You always tap Send yourself.

## Install

1. You need Android 8.0 or newer, with WhatsApp or WhatsApp Business.
2. Download the newest `amantran-v….apk` from [Releases](../../releases/latest).
3. Open the file on your phone and allow the install.
4. Before you send to guests, open **Settings**. Tap **Check this phone**, then **Send a test card to yourself**.

The app itself can be in English, Hindi or Gujarati: **Settings → App language**.
**Settings → Help & guide** explains each step.

## For developers

Building, testing, the code layout and releases are in [DEVELOPERS.md](DEVELOPERS.md).
