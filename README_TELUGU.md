# SwaraControl (స్వర కంట్రోల్) — వాయిస్ మొబైల్ కంట్రోల్ యాప్

మీ Android మొబైల్‌ను **తెలుగు & English** మాటలతో కంట్రోల్ చేసే పూర్తి Android యాప్ ప్రాజెక్ట్ ఇది.

---

## 1. ఈ యాప్‌లో ఏమేం ఫీచర్లు ఉన్నాయి?

- **ఫ్లోటింగ్ మైక్ బటన్ (`OverlayVoiceService`)**: WhatsApp, YouTube, Settings ఇలా ఏ యాప్‌లో ఉన్నా స్క్రీన్ పై ఒక చిన్న మైక్ బటన్ కనిపిస్తుంది. దానిపై ఒక్కసారి నొక్కి మాట్లాడితే చాలు!
- **సిస్టమ్ నావిగేషన్ (`VoiceAccessibilityService`)**: వెనక్కి (Back), హోమ్ (Home), రీసెంట్స్ (Recents), నోటిఫికేషన్లు, క్విక్ సెట్టింగ్స్, స్క్రీన్ లాక్, స్క్రీన్ షాట్.
- **స్క్రోల్ & స్వైప్**: పైకి / కిందికి స్క్రోల్, ఎడమవైపు / కుడివైపు స్వైప్.
- **స్క్రీన్ పై బటన్ నొక్కడం & టైపింగ్**: ఉదా: `"Send నొక్కు"`, `"click Search"`, `"టైప్ చేయి నమస్కారం"`.
- **యాప్‌లు ఓపెన్ చేయడం**: `"వాట్సాప్ ఓపెన్ చేయి"`, `"యూట్యూబ్ తెరువు"`, `"open Camera"`, `"సెట్టింగ్స్"`.
- **వాల్యూమ్, మీడియా & ఫ్లాష్‌లైట్**: `"వాల్యూమ్ పెంచు"`, `"మ్యూట్"`, `"ఫ్లాష్ ఆన్"`, `"ఫ్లాష్ ఆఫ్"`, `"తరువాతి పాట"`.
- **కాల్స్, గూగుల్ సెర్చ్ & అలారం**: `"కాల్ అమ్మా"`, `"రవి కి కాల్ చేయి"`, `"సెర్చ్ హైదరాబాద్ వాతావరణం"`, `"అలారం 6 30"`.
- **భద్రత (Security Safeguard)**: పాస్‌వర్డ్ బాక్స్‌ల (`isPassword`) లోపల ఉన్న డేటాను చదవదు లేదా ఆటోమేటిక్‌గా టైప్ చేయదు.

---

## 2. ఈ ప్రాజెక్ట్ ఫైళ్ల నిర్మాణం (Folder Structure)

```text
SwaraControl/
├── settings.gradle.kts              # ప్రాజెక్ట్ పేరు మరియు మాడ్యూల్స్
├── build.gradle.kts                 # AGP & Kotlin ప్లగిన్ వెర్షన్లు
├── .github/workflows/build-apk.yml  # GitHub లో ఆటోమేటిక్ APK బిల్డ్ చేయడానికి
└── app/
    ├── build.gradle.kts             # SDK వెర్షన్లు & లైబ్రరీలు
    └── src/main/
        ├── AndroidManifest.xml      # అన్ని పర్మిషన్లు & సర్వీసుల డిక్లరేషన్
        ├── res/
        │   ├── xml/accessibility_service_config.xml  # Accessibility సెట్టింగ్స్
        │   ├── layout/activity_main.xml              # మెయిన్ యాప్ స్క్రీన్ డిజైన్
        │   ├── layout/overlay_mic.xml                # ఫ్లోటింగ్ మైక్ డిజైన్
        │   ├── values/strings.xml, colors.xml, themes.xml
        │   └── drawable/                             # మైక్ ఐకాన్ & బ్యాక్‌గ్రౌండ్‌లు
        └── java/com/swaracontrol/app/
            ├── MainActivity.kt                       # సెటప్ UI, పర్మిషన్లు, టెస్ట్ బార్
            ├── data/AppPreferences.kt                # భాష, TTS, కమాండ్ హిస్టరీ సేవింగ్
            ├── service/
            │   ├── VoiceAccessibilityService.kt      # ఫోన్ కంట్రోల్ చేసే కోర్ సర్వీస్
            │   └── OverlayVoiceService.kt            # ఫ్లోటింగ్ మైక్ & SpeechRecognizer
            └── voice/
                ├── VoiceCommand.kt                   # కమాండ్ టైప్స్
                ├── VoiceCommandParser.kt             # మాటలను కమాండ్‌గా మార్చే లాజిక్
                └── CommandExecutor.kt                # ఆ కమాండ్‌ను అమలు చేసే కోడ్
```

---

## 3. మీరే సొంతంగా ఎలా తయారు చేయాలి? (Step-by-Step Guide)

### స్టెప్ 1: సాఫ్ట్‌వేర్ ఇన్‌స్టాల్ చేయండి
1. మీ కంప్యూటర్‌లో **Android Studio** (తాజా వెర్షన్) డౌన్‌లోడ్ చేసి ఇన్‌స్టాల్ చేయండి: https://developer.android.com/studio
2. మొదటిసారి ఓపెన్ చేసినప్పుడు Standard Setup పూర్తి చేసి **Android SDK 35** ఇన్‌స్టాల్ అయ్యే వరకు ఆగండి.

### స్టెప్ 2: కొత్త ప్రాజెక్ట్ క్రియేట్ చేయండి (లేదా ఈ ఫోల్డర్ ఓపెన్ చేయండి)
- **త్వరిత పద్ధతి:** Android Studio లో **Open** క్లిక్ చేసి ఈ `SwaraControl` ఫోల్డర్‌ను ఎంచుకోండి. Gradle sync పూర్తి అవుతుంది.
- **మొదటి నుంచి నేర్చుకోవాలనుకుంటే:**
  1. `New Project` → **Empty Views Activity** ఎంచుకోండి.
  2. Name: `SwaraControl`
  3. Package name: `com.swaracontrol.app`
  4. Language: `Kotlin`
  5. Minimum SDK: `API 26 (Android 8.0)`
  6. ఆ తర్వాత పై ఫైల్ స్ట్రక్చర్ ప్రకారం ఒక్కో ఫైల్‌ను కాపీ చేయండి.

### స్టెప్ 3: ప్రతి ముఖ్య భాగం ఎలా పనిచేస్తుందో అర్థం చేసుకోండి
1. **`AndroidManifest.xml` (పర్మిషన్లు):**
   - `RECORD_AUDIO`: మీ మాట వినడానికి
   - `SYSTEM_ALERT_WINDOW`: ఇతర యాప్‌ల పై మైక్ బటన్ చూపించడానికి
   - `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MICROPHONE`: బ్యాక్‌గ్రౌండ్‌లో మైక్ ఆన్‌లో ఉండటానికి
   - `CALL_PHONE`, `READ_CONTACTS`: కాల్స్ చేయడానికి (Optional)
   - `<queries>`: Android 11+ లో Speech Recognition & ఫోన్‌లోని యాప్‌లను గుర్తించడానికి.
2. **`VoiceAccessibilityService.kt` (స్క్రీన్ కంట్రోల్):**
   - `performGlobalAction(...)` ద్వారా Back, Home, Recents, Notifications, Screenshot, Lock Screen పనిచేస్తాయి.
   - `dispatchGesture(...)` ద్వారా పైకి/కిందికి/పక్కకు స్వైప్ చేస్తుంది.
   - `rootInActiveWindow` ట్రీని వెతికి స్క్రీన్‌పై కనిపించే బటన్ పేరుతో మ్యాచ్ చేసి `ACTION_CLICK` చేస్తుంది.
3. **`VoiceCommandParser.kt` (కమాండ్ అర్థం చేసుకోవడం):**
   - మీరు చెప్పిన మాటను (`"వాట్సాప్ ఓపెన్ చేయి"`) తీసుకుని `VoiceCommand.OpenApp("వాట్సాప్")` అనే ఆబ్జెక్ట్‌గా మారుస్తుంది.
   - మీరు కొత్త కమాండ్ యాడ్ చేయాలంటే ఈ ఫైల్‌లో ఒక్క `if` లైన్ కలిపితే సరిపోతుంది!
4. **`CommandExecutor.kt` (యాక్షన్ అమలు చేయడం):**
   - ఆ `VoiceCommand` ఆధారంగా `AudioManager` (వాల్యూమ్), `CameraManager` (ఫ్లాష్‌లైట్), `PackageManager` (యాప్ ఓపెన్), లేదా `VoiceAccessibilityService` ను కాల్ చేస్తుంది.
5. **`OverlayVoiceService.kt` (ఫ్లోటింగ్ మైక్):**
   - `WindowManager` ద్వారా స్క్రీన్‌పై డ్రాగ్ చేయగల మైక్ బబుల్‌ను ఉంచుతుంది.
   - ట్యాప్ చేసినప్పుడు `SpeechRecognizer` ను ఆన్ చేసి `te-IN` (తెలుగు) లేదా `en-IN` (ఇంగ్లీష్) లో మాటను టెక్స్ట్‌గా మారుస్తుంది.
   - కమాండ్ పూర్తయ్యాక `TextToSpeech` తో సమాధానం చెప్తుంది.

### స్టెప్ 4: APK ఫైల్ బిల్డ్ చేయండి
#### పద్ధతి A — Android Studio లో
1. పైన మెనూలో **Build → Build Bundle(s) / APK(s) → Build APK(s)** క్లిక్ చేయండి.
2. పూర్తయ్యాక `locate` క్లిక్ చేస్తే `app/build/outputs/apk/debug/app-debug.apk` కనిపిస్తుంది.
3. ఆ APK ను మీ ఫోన్‌కు పంపి ఇన్‌స్టాల్ చేయండి (లేదా USB కేబుల్ పెట్టి **Run ▶** బటన్ నొక్కండి).

#### పద్ధతి B — PC లేకుండా GitHub Actions ద్వారా
1. ఈ `SwaraControl` ఫోల్డర్‌ను GitHub రిపాజిటరీలో అప్‌లోడ్ (push) చేయండి.
2. ఇందులో ఇప్పటికే `.github/workflows/build-apk.yml` ఫైల్ ఉంది.
3. GitHub లో **Actions** ట్యాబ్ ఓపెన్ చేస్తే APK ఆటోమేటిక్‌గా బిల్డ్ అయి **Artifacts** కింద `SwaraControl-debug-apk` డౌన్‌లోడ్‌కు రెడీగా ఉంటుంది!

---

## 4. ఫోన్‌లో ఇన్‌స్టాల్ చేశాక సెటప్ (చాలా ముఖ్యం!)

1. **SwaraControl** యాప్ ఓపెన్ చేయండి.
2. **మైక్రోఫోన్ (Microphone)** → **అనుమతించు** నొక్కి Allow చేయండి.
3. **ఫ్లోటింగ్ బటన్ (Display over other apps)** → **సెట్టింగ్స్** నొక్కి SwaraControl కు అనుమతి ఆన్ చేయండి.
4. **యాక్సెసిబిలిటీ సర్వీస్ (Accessibility)** → **ఆన్ చేయి** నొక్కండి → Installed Apps / Downloaded Apps లో **SwaraControl వాయిస్ కంట్రోల్** ఎంచుకుని ON చేయండి.
   - *Android 13/14/15 లో "Restricted setting" అని వస్తే:* ఫోన్ **Settings → Apps → SwaraControl → పైన 3 చుక్కలు (⋮) → Allow restricted settings** నొక్కండి. ఆ తర్వాత Accessibility ఆన్ అవుతుంది!
5. *(Optional)* వాయిస్ కాల్స్ కావాలంటే **కాల్స్ & కాంటాక్ట్స్** అనుమతి ఇవ్వండి.
6. పైన **ఫ్లోటింగ్ మైక్ ప్రారంభించు (Start)** నొక్కండి.
7. ఇక ఏ యాప్‌లో ఉన్నా ఆ మైక్ బటన్‌ను ట్యాప్ చేసి తెలుగులో మాట్లాడండి! (యాప్ మళ్లీ ఓపెన్ చేయాలంటే మైక్ బటన్‌ను కొద్దిసేపు నొక్కి పట్టుకోండి — Long Press).

---

## 5. వాడగల కమాండ్స్ పట్టిక

| పని | తెలుగు కమాండ్ | ఇంగ్లీష్ / తంగ్లిష్ |
|---|---|---|
| వెనక్కి వెళ్లడం | `వెనక్కి` / `బ్యాక్` | `back` / `venakki` |
| హోమ్ స్క్రీన్ | `హోమ్` | `home` / `go home` |
| రీసెంట్ యాప్స్ | `రీసెంట్స్` | `recents` |
| నోటిఫికేషన్లు | `నోటిఫికేషన్లు` | `notifications` |
| క్విక్ సెట్టింగ్స్ | `క్విక్ సెట్టింగ్స్` | `quick settings` |
| స్క్రీన్ షాట్ | `స్క్రీన్ షాట్` | `screenshot` |
| స్క్రీన్ లాక్ | `స్క్రీన్ లాక్` | `lock screen` |
| కిందికి స్క్రోల్ | `కిందికి` / `స్క్రోల్ డౌన్` | `scroll down` / `kindiki` |
| పైకి స్క్రోల్ | `పైకి` / `స్క్రోల్ అప్` | `scroll up` / `paiki` |
| ఎడమ / కుడి స్వైప్ | `ఎడమవైపు` / `కుడివైపు` | `swipe left` / `swipe right` |
| బటన్ క్లిక్ | `Send నొక్కు` | `click Send` / `tap Search` |
| టెక్స్ట్ టైప్ | `టైప్ చేయి నమస్కారం` | `type hello` |
| యాప్ ఓపెన్ | `వాట్సాప్ ఓపెన్ చేయి` | `open WhatsApp` |
| ఫ్లాష్‌లైట్ | `ఫ్లాష్ ఆన్` / `ఫ్లాష్ ఆఫ్` | `flashlight on` / `flashlight off` |
| వాల్యూమ్ | `వాల్యూమ్ పెంచు` / `వాల్యూమ్ తగ్గించు` | `volume up` / `volume down` |
| మ్యూట్ | `మ్యూట్` / `అన్‌మ్యూట్` | `mute` / `unmute` |
| పాటలు | `పాజ్` / `తరువాతి పాట` | `pause` / `next song` |
| కాల్ | `కాల్ అమ్మా` / `రవి కి కాల్ చేయి` | `call Ravi` / `call 9876543210` |
| గూగుల్ సెర్చ్ | `సెర్చ్ హైదరాబాద్ వాతావరణం` | `search Telugu news` |
| అలారం | `అలారం 6 30` | `alarm 7:15` |

---

## 6. తరచుగా వచ్చే సమస్యలు & పరిష్కారాలు

- **"Speech Recognition అందుబాటులో లేదు"**: Google యాప్ (Speech Services by Google) ఇన్‌స్టాల్/అప్‌డేట్ చేసి ఉండాలి.
- **తెలుగు సరిగ్గా గుర్తించడం లేదు**: Phone Settings → System → Languages → Google Voice Typing లో `Telugu (India)` ప్యాక్ డౌన్‌లోడ్ చేసుకోండి.
- **ఫ్లోటింగ్ మైక్ కొన్నిసార్లు ఆగిపోతోంది**: Phone Settings → Apps → SwaraControl → Battery → **Unrestricted** ఎంచుకోండి.
- **ఇంకా తెలివిగా చేయాలంటే (AI Upgrade)**: భవిష్యత్తులో మీరు `VoiceCommandParser.kt` స్థానంలో **Gemini API** ని కనెక్ట్ చేస్తే, ఏ సహజమైన తెలుగు వాక్యం చెప్పినా AI అర్థం చేసుకుని సరైన బటన్/యాప్‌ను క్లిక్ చేయగలదు!

---

## 7. కొత్త కమాండ్ యాడ్ చేయడం ఎలా? (ఉదాహరణ)

1. `VoiceCommand.kt` లో కొత్త కమాండ్ యాడ్ చేయండి.
2. `VoiceCommandParser.kt` లో ఆ తెలుగు/ఇంగ్లీష్ పదానికి `if (containsAny(...))` లైన్ యాడ్ చేయండి.
3. `CommandExecutor.kt` లో `when (command)` కింద ఏ యాక్షన్ జరగాలో కోడ్ రాయండి.
4. `VoiceCommandParserTest.kt` లో యూనిట్ టెస్ట్ రాసి `gradle testDebugUnitTest` రన్ చేయండి.
