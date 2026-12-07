# Mobile Scrapboard IC Checker (Android)

Search a storage IC code and see its scrap grade: **CODED A1–A6** for eMCP / uMCP, **NC16–NC512** for eMMC / UFS.

## Build and run

1. Open this folder in Android Studio (Ladybug 2024.2 or newer) with **File > Open**.
2. Let Gradle sync. Android Studio downloads Gradle 8.11.1, the Android plugin and the libraries.
   If it asks to create the Gradle wrapper, accept.
3. Press **Run** to install on a phone or emulator (Android 8.0 or newer).
4. For a release APK: **Build > Generate Signed App Bundle / APK > APK**.

Run the unit tests with **Run > Run 'All Tests'**, or `./gradlew test` once the wrapper exists.

## How it works

| Screen part | What it shows |
|---|---|
| Search box | Live results as you type. Matches any part of the IC code, ignoring spaces and dashes. A grade works too: `A3` lists every CODED 64GB chip, `NC128` every NC 128GB chip. |
| Filter chips | All / Coded / NC, with counts for the current search. |
| Result card | IC code, ROM badge (`CODED A3` or `NC64`), memory type, manufacturer. |
| Show all | Expands the card: storage, family, RAM, RAM type, package, pin count, interface, NAND type, voltage, temperature, size, verified, description, and a link to the chip's page. |
| ⓘ button | The grade table. |
| ⟳ button | Downloads the whole list again from the website. |

### Grades (`data/RomClassifier.kt`)

| Family | Group | 16GB | 32GB | 64GB | 128GB | 256GB | 512GB |
|---|---|---|---|---|---|---|---|
| eMCP, uMCP | CODED | A1 | A2 | A3 | A4 | A5 | A6 |
| eMMC, UFS | NC | NC16 | NC32 | NC64 | NC128 | NC256 | NC512 |

Chips smaller than 16GB (4GB and 8GB, 21 of the 167) have no grade in this table, so they show their group and size, e.g. `NC 8GB`. To give them a grade, add a line to `CODED_GRADES` or `NC_GRADES`.

### Data

- **Offline first:** `app/src/main/assets/ic_codes.json` holds all 167 codes from getinmobiles.com, pulled on 7 Dec 2026. Search works with no internet.
- **Update button:** reads every page of `https://getinmobiles.com/ic-checker/browse`, then gets each code's full record from `https://getinmobiles.com/ic-checker/search?code=<IC code>`, the same JSON endpoint the website's own search box uses. The result is saved on the phone and used from then on.
- **Code not found:** press Search on the keyboard (or tap *Search the online database*) and the app asks the website for that exact code. A match is added to the saved list.

The website's endpoints are not a published API and can change without notice. Check getinmobiles.com's terms before publishing the app, and consider asking them for permission or a data feed.

## Project layout

```
app/src/main/java/com/scrapboard/icchecker/
  MainActivity.kt
  data/IcChip.kt          chip record + JSON parsing
  data/RomClassifier.kt   CODED / NC grade rules
  data/IcRepository.kt    bundled data, saved cache, website sync and lookup
  ui/IcViewModel.kt       search, filter, sync state
  ui/MainScreen.kt        Compose UI
  ui/Theme.kt
app/src/main/assets/ic_codes.json
app/src/test/.../RomClassifierTest.kt
```
