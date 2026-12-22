# Tangaroa — Google Play Store Debut Checklist (Free App)

## 1. Generate Your Release Upload Keystore (Run Once on Your PC)
Keep this `.jks` file and passwords backed up safely—Google Play requires the same upload key for all future updates.

```bash
keytool -genkeypair -v \
  -keystore tangaroa-upload.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias tangaroa
```

### Option A: Build Signed `.aab` Locally
Create a gitignored `keystore.properties` in the repo root:
```properties
storeFile=tangaroa-upload.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=tangaroa
keyPassword=YOUR_KEY_PASSWORD
```
Then run:
```bash
gradle bundleRelease
```
Upload `app/build/outputs/bundle/release/app-release.aab` to Google Play Console.

### Option B: Automatic Signed `.aab` via GitHub Actions
In GitHub → **Settings → Secrets and variables → Actions**, add:
- `KEYSTORE_BASE64` — `base64 -w 0 tangaroa-upload.jks`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS` (`tangaroa`)
- `KEY_PASSWORD`

Every push to `main` will then automatically publish a signed **`Tangaroa-release-aab`** artifact ready to upload to Play Console!

---

## 2. Enable Your Free Privacy Policy URL (GitHub Pages)
1. Go to GitHub repo **Settings → Pages**.
2. Set **Source** to `Deploy from a branch`, branch `main`, folder `/docs`, and click **Save**.
3. Your live Privacy Policy URL for Play Console will be:
   `https://denzshinoy.github.io/moana-glass/privacy-policy.html`

---

## 3. Copy-Paste Play Console Store Listing
- **App Name:** `Tangaroa`
- **Short Description (≤80 chars):**
  `Liquid Glass NZ saltwater fishing forecast — tides, swell, SST & bite windows.`
- **Full Description:**
  > Tangaroa is an ultra-minimal, ad-free saltwater fishing forecast app built specifically for Aotearoa New Zealand.
  >
  > Tap any spot on the interactive NZ map to view a 14-day coastal fishing forecast powered by open marine science:
  > • Research-backed 7-factor catchability model (water temperature, wave power H²T, local-normalized tides, offshore/onshore wind, barometer trends, light levels, and Solunar/Maramataka).
  > • NZ species thermal profiles: Snapper, Kahawai, Gurnard, Rig, Kingfish, and Blue Cod.
  > • Coastal spot archetypes: Open Surf Beach, Rocky Headland, River Mouth, and Estuary/Wharf.
  > • Interactive hourly bite timelines showing the exact best 3-hour windows each day.
  > • Liquid Glass AMOLED design with real-time hardware wallpaper blur (Android 12+) and crisp dark-glass fallback on Android 8–11.
  > • 100% free, zero ads, zero accounts, and zero-residue uninstall.
- **Category:** `Weather` (or `Sports`)
- **Pricing:** `Free`

---

## 4. Play Console Data Safety & Content Rating Answers
- **Does your app collect or share any of the required user data types?** → **No**
- **Contains Ads?** → **No**
- **Content Rating (IARC):** General / **Everyone (PEGI 3 / G)**
- **Target Audience:** `13+` (avoids Families Policy review delays)
- **Closed Testing (New Personal Accounts):** Opt in **12 testers** for **14 days** using Google Play Closed Testing before clicking **Apply for Production**.
