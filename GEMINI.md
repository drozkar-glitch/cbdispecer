# CB Dispečer PM (`cbdispecer`) — Občanka a deník projektu

## 1. Co aplikace dělá
**CB Dispečer PM** (`cz.mares.cbdispecer`) je mobilní multiplatformní aplikace (Android + iOS) v Kotlin Multiplatform a Compose Multiplatform (Material 3) sloužící jako dálkový dispečink pro PC server **`PmCbDispecer`** (automatizace Forge of Empires na českých světech `cz1`–`cz8`, tj. Světy `A`–`H` s prioritou `H`):

- **Cechovní bitvy (CB • F9) a správa světů:** Přehled běžících oken světů `A`–`H`, zapnutí/pozastavení F9 autopilota (včetně souběžného hlídání více světů), nouzový STOP, vstup do CB z města, srovnání mapy na LT, přepínání režimu terčů, oblehy a limity oslabení / postihu % / rezervy.
- **Automatický start kola CB a Zkouška (1–50):** Přímá změna úrovně Zkoušky (`1` až `50`) na další den (od půlnoci) u zapnutého světa přes klávesu `T` v mapě CB i naplánování automatického startu nového kola CB před 8:00.
- **Kvantové invaze (KI • F6):** Dálkové zapnutí/pozastavení KI Automatu (Artilerie) a vstup do mapy KI přes doraz RT.
- **Správa PC, Chrome Watchdog a Wake-on-LAN:** Zhasnutí/rozsvícení displeje notebooku, automatický či okamžitý restart okna Chrome při nečinnosti a probuzení spícího PC přes UDP Magic Packet (LAN i VPN profily).
- **Živý náhled obrazovky PC a dálkový klik:** Přenos snímku obrazovky PC s výřezy zoomu (`Celá`, `Střed`, `Levá`, `Pravá`), chráněným vzdáleným kliknutím do PC a výpisem deníku serveru.

## 2. Architektura a technické parametry (Stavitel Aplikací — Varianta 2)
- **Identifikátor projektu:** `cbdispecer` (`rootProject.name = "cbdispecer"`)
- **Balíčky:** `cz.mares.cbdispecer` (`:androidApp` a iOS `PRODUCT_BUNDLE_IDENTIFIER`), `cz.mares.cbdispecer.shared` (`:composeApp`)
- **Verze toolchainu:** Gradle `9.9.3`, AGP `9.5.3`, Kotlin `2.5.0`, Compose Multiplatform `1.13.0`, JDK `21 LTS`, `compileSdk 37.2`, `targetSdk 37`, `minSdk 24`
- **Optimalizace a kompatibilita:** R8 minifikace + shrink resources (`androidApp/proguard-rules.pro`), 16 KB zarovnání nativních knihoven (`useLegacyPackaging = false`), přímý LAN/VPN routing na Androidu (`ACCESS_LOCAL_NETWORK` + chytrý výběr `Network`), Light/Dark `@Preview` pro Google Android CLI.

## 3. Klíčové soubory projektu
- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties` — Kořenová konfigurace KMP Varianty 2 se záložními Maven zrcadly.
- `androidApp/build.gradle.kts`, `androidApp/proguard-rules.pro`, `androidApp/src/main/AndroidManifest.xml` — Konfigurace Android aplikace, R8 pravidla a síťová oprávnění.
- `androidApp/src/main/kotlin/cz/mares/cbdispecer/MainActivity.kt` — Vstupní Android aktivita (`enableEdgeToEdge`, runtime oprávnění místní sítě, sledování popředí/pozadí).
- `androidApp/src/main/kotlin/cz/mares/cbdispecer/AppPreviews.kt` — Bezstavové Light a Dark `@Preview` obálky (`412x915 dp`).
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/App.kt` — Hlavní stavová obrazovka, polling `/api/status` a `/api/screenshot.jpg`, odesílání akcí `/api/action` a přepínání profilů IP/VPN.
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/ModelsAndJson.kt` — Datové modely telemetrie, normalizace URL a vlastní rychlý JSON parser `SimpleJsonReader`.
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/DashboardSections.kt` — Karty výběru světů FoE, sledovaných sektorů v CB a limitů autopilota.
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/CbTrialSection.kt` — Karta automatického startu kola CB a volby Zkoušky `1–50`.
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/KiAndPreviewSection.kt` — Karta Kvantových invazí (F6) a interaktivní živý náhled PC s výřezy, vzdáleným klikem a deníkem.
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/WolBridge.kt` (+ `.android.kt`, `.ios.kt`) — Sestavení a odesílání Wake-on-LAN Magic Packetů a karta údržby obrazovky / Chrome Watchdogu.
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/PlatformBridge.kt` (+ `.android.kt`, `.ios.kt`) — Platformní HTTP klient, preference, dekódování obrázků, stav popředí/pozadí a oprávnění místní sítě.
- `composeApp/src/commonMain/kotlin/cz/mares/cbdispecer/ThemeAndComponents.kt` — Světlé/tmavé barevné schéma, 3D vektorové logo štítu a sdílené Material 3 komponenty.
- `iosApp/project.yml`, `iosApp/iosApp/Info.plist` — Konfigurace iOS cíle pro XcodeGen.

## 4. Poslední hotové změny
- **2026-12-23 (večer):** Živá obousměrná synchronizace zkoušky na další den (`selectedTrial` z paketů Inna) a trvalý počet bojů (`CB dnes` + `Kolo`):
  1. Při zrušení naplánované zkoušky červeným `[X]` přímo ve hře na PC (`selectedTrial == activeTrial`) nebo při změně zkoušky ve hře se v `CbTrialSection.kt` a `App.kt` okamžitě smaže příznak `Zítra XX` a číslo v poli se automaticky srovná na aktuální hodnotu ze hry.
  2. Zobrazení denního počtu bojů odolného vůči restartu Chrome (`CB dnes`) a celkového počtu vyhraných bojů v kole CB (`Kolo: X` z `getPlayerLeaderboard`).
- **2026-12-23 (odpoledne):** Přidána možnost změnit u zapnutého světa Zkoušku (`1–50`) na další den (platnou od půlnoci času serveru):
  1. V `CbTrialSection.kt`, `ModelsAndJson.kt` a `App.kt` doplněno zobrazení stavu zapnutého světa, dnešní aktivní zkoušky (`activeTrial`) i naplánované zkoušky na další den (`nextDayTrialsByWorld`) a tlačítko **`📅 Změnit na další den (T)`** volající akci `set_next_day_trial` na PC serveru `PmCbDispecer`.
- **2026-12-23:** Kompletní revize a optimalizace aplikace:
  1. Automatické pozastavení pollingu `/api/status` i stahování `/api/screenshot.jpg` při odchodu aplikace na pozadí a okamžité obnovení při návratu do popředí (`rememberPlatformAppInForeground`).
  2. Zrychlení detekce spícího/offline PC na Androidu odstraněním duplicitního 6s síťového fallbacku v `PlatformBridge.android.kt` v situaci, kdy domácí Wi‑Fi už je výchozí aktivní sítí bez VPN (při 100% zachování Wi‑Fi + VPN routingu).
  3. Ošetření souběhu (race condition) v `fetchNow()` a `refreshPreviewOnce()` při rychlém přepínání profilů IP/VPN nebo světů a zpřesnění synchronizace limitů (`limitsSyncedWorld`) na skutečnou telemetrii vybraného světa.
  4. Doplnění `NSLocalNetworkUsageDescription` do `iosApp/iosApp/Info.plist` a funkčního otevření systémového nastavení `platformOpenAppSettings()` na iOS.
  5. Odstranění nepoužívané starší komponenty `PreviewAndLogsCard` z `DashboardSections.kt`, podpora diakritiky i ASCII v detekci logu vzdáleného kliku a podpora `https://` adres bez vynuceného portu `:17580` v `normalizeServerUrl`.

## 5. Plán dalších úprav / TODO
- Podle potřeb provozu s PC serverem `PmCbDispecer` (nové akce, telemetrie nebo rozšíření KI / CB automatizace).
