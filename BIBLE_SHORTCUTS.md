# Bible Shortcuts and Translations

This document provides a reference for the Bible version abbreviations and book shortcuts supported by the ECC Prayer Bot.

## Supported Bible Versions

You can specify a version by adding its abbreviation (e.g., `John 3:16 KJV`). If no version is specified, the default version (KJV) will be used.

### Standard Versions
- **KJV**: King James Version
- **ASV**: American Standard Version
- **WEB**: World English Bible
- **BBE**: Bible in Basic English
- **WEBBE**: World English Bible British Edition

### Premium Versions
- **NIV**: New International Version
- **NKJV**: New King James Version
- **NLT**: New Living Translation
- **AMP**: Amplified Bible
- **MSG**: The Message
- **TPT**: The Passion Translation

---

## Bible Book Shortcuts

The bot recognizes full book names and common abbreviations. Here are the supported shortcuts:

Shortcuts work in inline queries (`@eccprayerbot 1 cori 13:4-7 TPT`), direct messages,
and `/get` commands. They are case-insensitive and may include periods, as in a
printed Bible: `1 Cor.`, `1 Cori.`, `1 Thess.`, `Phil.`, or `Philem.`. Numbered
books work with or without a space (`1 cori` / `1cori`, `1 thess` / `1thess`).
Use a space between the book shortcut and chapter number.

### Old Testament

| Full Name | Supported Shortcuts / Abbreviations |
| :--- | :--- |
| Genesis | genesis, gen |
| Exodus | exodus, exod, exo, ex |
| Leviticus | leviticus, lev |
| Numbers | numbers, num, nu, nm |
| Deuteronomy | deuteronomy, deut, deu, dt |
| Joshua | joshua, josh |
| Judges | judges, judg |
| Ruth | ruth |
| 1 Samuel | 1 samuel, 1sam |
| 2 Samuel | 2 samuel, 2sam |
| 1 Kings | 1 kings, 1kgs |
| 2 Kings | 2 kings, 2kgs |
| 1 Chronicles | 1 chronicles, 1 chr, 1 ch, 1 chron |
| 2 Chronicles | 2 chronicles, 2 chr, 2 ch, 2 chron |
| Ezra | ezra |
| Nehemiah | nehemiah, neh |
| Esther | esther, esth |
| Job | job |
| Psalms | psalms, ps, psa, psalm |
| Proverbs | proverbs, prov |
| Ecclesiastes | ecclesiastes, eccl |
| Song of Solomon | song of solomon, song of songs, song, songs, sos, sng |
| Isaiah | isaiah, isa |
| Jeremiah | jeremiah, jer |
| Lamentations | lamentations, lam |
| Ezekiel | ezekiel, ezek |
| Daniel | daniel, dan |
| Hosea | hosea, hos |
| Joel | joel |
| Amos | amos |
| Obadiah | obadiah, obad |
| Jonah | jonah |
| Micah | micah, mic |
| Nahum | nahum, nah |
| Habakkuk | habakkuk, hab |
| Zephaniah | zephaniah, zeph |
| Haggai | haggai, hag |
| Zechariah | zechariah, zech |
| Malachi | malachi, mal |

### New Testament

| Full Name | Supported Shortcuts / Abbreviations |
| :--- | :--- |
| Matthew | matthew, matt, mt |
| Mark | mark, mk |
| Luke | luke, lk |
| John | john, jn |
| Acts | acts |
| Romans | romans, rom |
| 1 Corinthians | 1 corinthians, 1 cor, 1 cori, 1 co |
| 2 Corinthians | 2 corinthians, 2 cor, 2 cori, 2 co |
| Galatians | galatians, gal |
| Ephesians | ephesians, eph |
| Philippians | philippians, phil |
| Colossians | colossians, col |
| 1 Thessalonians | 1 thessalonians, 1 thess, 1 thes, 1 th |
| 2 Thessalonians | 2 thessalonians, 2 thess, 2 thes, 2 th |
| 1 Timothy | 1 timothy, 1tim |
| 2 Timothy | 2 timothy, 2tim |
| Titus | titus |
| Philemon | philemon, philem, phlm, phm |
| Hebrews | hebrews, heb |
| James | james, jas |
| 1 Peter | 1 peter, 1pet |
| 2 Peter | 2 peter, 2pet |
| 1 John | 1 john, 1john |
| 2 John | 2 john, 2john |
| 3 John | 3 john, 3john |
| Jude | jude |
| Revelation | revelation, rev |

---

## Usage Examples

### Bring back today's scriptures

Send `/today` in a group or in your private chat with the bot. The bot displays
up to eight saved scriptures per page. Tap a scripture to post it again at the
bottom of that same chat. Use **Next** and **Previous** for longer lists.
`/today@eccprayerbot` and `/today scripture` also work.

To browse with previews, tap **Browse inline · larger previews** on the `/today`
message. Telegram opens the inline picker in that chat, showing saved references
and up to 600 characters of preview text. Scroll for more results and tap a result
to insert the saved passage. Telegram controls the visible card height and may
show fewer preview lines on some devices; the bot cannot force an expanded card.

Long saved passages have **Previous / Next** buttons on the inserted message.
These pages read the saved chunks without fetching from a Bible provider. The
original reference buttons still resend all chunks directly to the chat.

Open the picker from `/today` each day. Typing `@eccprayerbot today` without
opening a chat's list shows instructions, since an inline query does not identify
its destination chat. Each opened list stays tied to its source chat and day.
Group membership is checked before previews or additional saved pages are returned;
private history is only available to that private chat's owner. Make the bot a group
administrator for reliable [Telegram membership checks](https://core.telegram.org/bots/api#getchatmember).
If access cannot be checked, inline history fails closed and the regular `/today`
buttons remain available. Inline history results are personal and uncached.

- Successful `/get`, `/find`, mention requests, the displayed `/search` result,
  and scriptures sent through the REST forwarding endpoint are saved automatically.
- Recognisable scripture passages shared as ordinary messages are saved silently,
  including pasted Bible-app text, forwarded text, inline messages, and text captions.
- Each group and private chat has its own list. A selection from another chat
  cannot retrieve that chat's scriptures.
- Repeated requests for the same reference and translation occupy one entry.
  Different translations remain separate.
- The bot resends the saved text, including every delivered chunk of a long
  passage. It does not call a Bible provider when replaying history, and the
  original Telegram message can be deleted without losing the saved copy.
- The list resets at midnight in `Africa/Johannesburg`. Old buttons cannot
  replay yesterday's scriptures.

### Automatic saving from Bible apps and inline messages

The bot must be a member of the chat. To receive ordinary group posts, either
make it a group administrator, or use **@BotFather → `/setprivacy` → select the
bot → Disable**, then remove and re-add it to each existing group. Private chats
do not need this setting. See [Telegram's privacy-mode documentation](https://core.telegram.org/bots/features#privacy-mode).

After deployment, posting either of these examples automatically adds the message
to that chat's `/today` list, without a command or a confirmation message:

```text
John 3:16 NIV
[The passage copied from your Bible app]
```

```text
[The passage copied from your Bible app]
1 Thess. 5:16-18 (TPT)
```

Detection supports English book names and the bot's abbreviations, references at
the top or bottom, common translation labels, verse ranges, and Bible-app Unicode
spacing/direction markers. A reference alone, a link alone, or ordinary conversation
is not enough. Detection uses the reference and message layout; it does not fetch
the verse or verify the shared wording against a Bible provider. A missing translation
is left unspecified, rather than labelled KJV.

Inline messages sent via the bot are also saved automatically when delivered as
chat messages. Telegram includes the destination chat on these messages, even though
it does not include it in inline-query or chosen-result updates. The bot therefore
saves the posted message, never an unposted picker preview.

If a passage has no recognisable reference, reply **`/save`** to mark that message
as scripture manually. It can be a message from any person or source, shared in
this same chat today. `/save` remains a fallback when a message was not delivered
to the bot automatically.

These entries are labelled **shared** and preserve the received text, line breaks,
and supported Telegram formatting. Repeated copies are deduplicated; different
wording is kept separately, without overwriting a provider-fetched passage. A saved
caption contains only its text, not the attached media. Images without a text
caption, screenshots, voice messages, and reference-free quotes are not automatically
recognised. No OCR or external scripture lookup runs during detection or replay.

For a paginated inline chapter, only the delivered message is saved, not unseen
pages. Use `/get` to automatically save the complete chapter.

History starts after this feature is deployed; it cannot scan older chat messages.

### History storage configuration

History uses the configured Supabase/PostgreSQL connection when
`SUPABASE_ANALYTICS_ENABLED=true`; Flyway creates `daily_scriptures` during startup.
Otherwise it uses the configured `MONGODB_URI` and a `daily_scriptures` collection.
The saved passages survive bot restarts. At least one of these databases must
be available; the bot reports unavailable history instead of claiming an empty list.

Set `SCRIPTURE_HISTORY_TIME_ZONE` to an IANA time zone to change the daily boundary.
Expired entries are removed on the next save/list operation; MongoDB also has a
TTL index. The day filter takes effect immediately at midnight regardless of cleanup.

### Fetch examples

- `John 3:16` (Default version)
- `Genesis 1:1 NIV`
- `1 samuel 2:1 NKJV`
- `psalms 23:1 AMP`
- `@eccprayerbot 1 cori 13:4-7 TPT`
- `@eccprayerbot 1 Thess. 5:16-18 TPT`
- `/get 2 Cor. 5:17 NIV`
- `Philem. 1:4,6 TPT`

TPT passages display bold verse numbers with a blank line between verses, matching
the other translations. Combined verse labels supplied by the translation (such
as `1-2`) stay together.
