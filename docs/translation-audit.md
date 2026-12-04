# Translation audit (v0.9.0)

## Where translation happens

| Part | What it does |
|---|---|
| `platform/OnDeviceTranslator` | Google ML Kit on the phone. Offline after a one-time ~30 MB download per language. No LLM, no prompts, no server. |
| `logic/MessageTranslator` | The pipeline: splits the message into lines and sentences, protects `{tags}`/names/times as tokens, translates, puts them back, checks everything, refuses a bad result. |
| `logic/InvitationPhrases` (new) | Small three-language phrasebook: honorifics, titles, greetings, sign-offs, family signatures, invocations, set clauses, times, plain forms of respectful verbs, Hinglish words. |
| `logic/MessageVersions` | Keeps the host's original and each translation separately; switching back shows the original exactly. |
| `logic/Translit` | Spells names by sound; now also Hindi ↔ Gujarati letters and Hindi/Gujarati → English letters. |
| `logic/Templates` | The hand-written ready-made messages (Detailed, Simple) in all three languages. |
| `ProjectLogic.nameIn` | A guest's name in the message's language: typed spelling → translator's spelling if it's the same name → rules. |
| Entry points | Message step (`AppController.translateMessage`), one guest's edit screen (`translateGuestMessage`). |

## How it was tested

`scripts/translation_corpus.json`: all 6 ready-made messages plus 25 realistic messages — wedding, engagement, baby
shower, housewarming, puja, birthday, condolence, business opening; honorifics, greetings, sign-offs, Sanskrit
invocations, formal and informal phrasing, Hinglish, Hindi inside English and English inside Hindi, every tag
position (start, end, joined to punctuation, joined to a suffix), WhatsApp formatting, emoji, blank lines, numbers,
times, addresses and phone numbers. Every message goes into the other two languages (all six directions) and back
again (round trip), through the real phone translator on an emulator: `python scripts/translation_check.py`.

Automatic checks on every output: tags unchanged, line breaks and blank lines, formatting marks, emoji, numbers,
no words left in the source script, nothing glued to a tag. Everything was also read by hand.

**Result: 107 of 124 translations passed the automatic checks before, 124 of 124 now.** 31 unit tests were added
(16 fail on the old code); the end-to-end app check (17 checks, including the WhatsApp caption in all three
languages) passes.

## Bugs found and fixed

| Input | Old output | New output | Root cause → fix |
|---|---|---|---|
| `नमस्ते {name} जी,` → en | `Hello {name}g,` | `Namaste {name} ji,` | Honorifics after a tag went to the translator alone → tag + honorific travel as one unit, written from the phrasebook. |
| `{name} भाई, ज़रूर आना` → en | `{name} brother, surely come` | `{name} bhai, do come.` | Same. |
| `{name} બેન, જરૂર પધારજો.` → en | `Ben {name}, needed Pandjo` | `{name} ben, …` | Same, plus unknown respectful verb (below). |
| `Smt. {name},` → hi | `श्रीमती। {name},` | `श्रीमती {name},` | Titles before a tag translated with the full stop → bound to the tag. |
| `Respected {name} Masi,` → gu | `{name} માસી નું આદર કરે છે,` | `આદરણીય {name} માસી,` | Greeting + honorific translated as a verb → both from the phrasebook. |
| `सप्रेम,` → en / gu | `सप्रेम,` (untranslated) | `With love,` / `સપ્રેમ,` | Sign-off words the translator doesn't know → sign-off lines from the phrasebook. Same for शुभाकांक्षी, दर्शनाभिलाषी, विनीत, सादर, धन्यवाद, લિ. (was "Ltd."). |
| `समस्त शर्मा परिवार` → en | `All Sharma family` | `The entire Sharma family` | Family signatures translated word by word → recognised as a pattern, family name kept. |
| `॥ श्री गणेशाय नमः ॥` → en | `॥ Mr. Ganesha Namah` | `\|\| Shri Ganeshay Namah \|\|` | Invocations translated → kept, only re-written in the target's letters. |
| `_પ્રિય {name}_,` → en | `_Favorite {name}_,` | `_Dear {name}_,` | Greeting inside formatting translated alone → greetings from the phrasebook there too. |
| `ચિ. પાર્થના શુભ લગ્ન…` → en | `Chinese. Culthana's Happy Marriage Chewy.` | `Chi. Parth … auspicious wedding` | Sentence split after the abbreviation "ચિ." → no split after short titles; a name after a title is kept as a name. |
| `આપ સહપરિવાર પધારશો.` → en | `You will congested.` | `You will come with the family.` | Respectful verbs and "with family" unknown to the translator → said plainly before translating. |
| Gujarati ready-made → en | `…you are a hearty invitation to recover.` | the English ready-made message | Ready-made lines were machine-translated → their own hand-written translations are used. |
| `समय: शाम 6 बजे` → en | `Time: 6 o'clock` | `Time: 6 PM` | Clock times lost their part of the day → times recognised in all three languages and written in the target's form. |
| `…at 11 AM.` (with `{date}`) → hi | `सुबह 11 बजे {date} बजे` | `सुबह 11 बजे {date} को` | Token confused with the time → time is its own unit; grammar fix-ups after. |
| `on {date}` → hi | `{date} पर` | `{date} को` | Word-for-word "on" → a date tag takes को / ના રોજ. |
| `from 4 to 6 PM` → hi | `{date} से 4 से 6 बजे` | `शाम 4 से 6 बजे तक` | Ranges split → a time range is one unit. |
| `our son *Parth* with *Rita* on {date}` → hi | `…प्रसन्न हैं *पार्थ* साथ में *रीता* पर {date}` | `…अपने बेटे *पार्थ* की शादी के लिए {date} को *रीता* के साथ…` | Several tokens in one sentence got duplicated → names go into the sentence as written and are checked afterwards. |
| `आपकी प्रतीक्षा रहेगी` → en | `You will wait` | `We look forward to welcoming you.` | Set clause taken word by word (wrong person) → set invitation clauses from the phrasebook, only as whole clauses. Also यही हमारी विनती है, ज़रूर आइए/જરૂર આવજો, Mr. & Mrs., सपरिवार सादर आमंत्रित. |
| `newly-wed couple` → hi | `नए बुध जोड़े` (new Wednesday) | `नए विवाहित जोड़े` | Hyphenated word misread → said plainly first. |
| `the passing of our father` → hi | `…उत्तीर्ण होने…` (passing an exam) | `…के निधन…` | Same. |
| Hinglish `aap sabko … shaadi mein zaroor aana hai` → hi | `आप सबको हमरी बेटी की शाडी मीन…` | `आप सबको हमारी बेटी की शादी में ज़रूर आना है…` | Hinglish read as English → recognised and read as Hindi. |
| `the शुभ विवाह of our daughter` → gu | `शुभ विवाह` left in Hindi letters | `શુભ વિવાહ` | Other-script words passed through → re-written in the target's letters. |
| Guest name Aakash → hi | `आकश` | `आकाश` | Spelling rules miss long vowels → translator's spelling used when it's the same name; common names added. |

### Fixed outside translation

- **Switch dialog removed.** Empty box → just switches; unchanged ready-made → that language's ready-made; own
  message → stored version or translated straight away. Loading state in the box; a newer tap cancels the older
  translation; failures keep the text and show a short error; **Continue to send waits while translating**.
- **Clear button** with Undo; it also forgets the original, so no old text comes back.

## Not fixed (the phone translator's own limits)

These come from ML Kit's model, not from the app. Structure, tags, names and set phrases are right; the wording of
free sentences is the translator's:

- Idioms: "throwing a party" → "पार्टी फेंक रहे हैं", "Come hungry" → "भूख लगी", "See you there" → "तुम वहाँ मिलते हो".
- Words it doesn't know: "સીમંત" (baby shower) → "Semant", "Ring Road" → "अंगूठी सड़क".
- Some Gujarati sentences are rearranged or repeat a phrase ("…*પાર્થ* ની લગ્નમાં … *રીટા* ની લગ્નમાં").
- Tone of free sentences can be stiff ("Your coming will be a great pleasure for us").

Getting native-quality wording for free-form sentences needs a stronger translator (for example Claude through
Amantran's server), which was offered and declined in favour of staying offline and free.
