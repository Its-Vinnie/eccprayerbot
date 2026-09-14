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
