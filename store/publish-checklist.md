# AisleSense — Google Play Store Publishing Checklist

## 1. Publish Privacy Policy (GitHub Pages)
- [ ] Open https://github.com/yehleh/aislesense/settings/pages
- [ ] Under **Build and deployment → Source**, choose **Deploy from a branch** → Branch: `main`, Folder: `/docs` → **Save**
- [ ] Wait ~1 minute and verify `https://yehleh.github.io/aislesense/privacy-policy.html` loads

## 2. Take Phone Screenshots (Pixel 6)
- [ ] Capture 2–6 screenshots (recommended: main List with store filter chips, single-store view showing "Also at…", Stores tab, Items catalog, Scan review screen)

## 3. Set Up Google Play Console
- [ ] Register a developer account at https://play.google.com/console ($25 one-time fee + ID verification; skip if already registered)
- [ ] Click **Create app** → Name: `AisleSense`, App, Free
- [ ] Complete **App content**:
  - [ ] **Privacy policy:** `https://yehleh.github.io/aislesense/privacy-policy.html`
  - [ ] **App access:** All functionality available without login
  - [ ] **Ads:** No
  - [ ] **Content rating:** Complete the IARC questionnaire
  - [ ] **Target audience:** Select 13+ or 18+ (avoids extra Families Policy requirements)
  - [ ] **Data safety:** Fill in using the summary in `store/play-store-listing.md`
- [ ] Complete **Main store listing**:
  - [ ] **Short & full descriptions:** Copy from `store/play-store-listing.md`
  - [ ] **App icon (512×512):** Upload `store/icon-512.png`
  - [ ] **Feature graphic (1024×500):** Upload `store/feature-graphic-1024x500.png`
  - [ ] **Phone screenshots:** Upload screenshots from step 2

## 4. Upload to Closed Testing
- [ ] Go to **Test and release → Testing → Closed testing** → create a release
- [ ] Upload `app/build/outputs/bundle/release/app-release.aab` (keep Google Play App Signing enabled)
- [ ] Submit the release for review

## 5. Wire Play Integrity in Firebase *(right after uploading the `.aab`)*
- [ ] In Play Console: **Test and release → Setup → App signing** → copy the **SHA-256 certificate fingerprint** under *App signing key certificate*
- [ ] In Firebase Console (https://console.firebase.google.com/project/aislesense/settings/general): click **Add fingerprint** on `com.yehleh.aislesense` and paste that SHA-256
- [ ] In Firebase Console (https://console.firebase.google.com/project/aislesense/appcheck/apps): click **+ Play Integrity** on `com.yehleh.aislesense` and save
- [ ] Test scanning on the Play-installed build, then go to **App Check → APIs → Firebase AI Logic** and click **Enforce**

## 6. Complete Closed Testing → Go Live
- [ ] Add at least **12 testers** to the Closed Testing track and keep them opted in for **14 consecutive days** *(required for personal developer accounts)*
- [ ] Click **Apply for production** in Play Console, then promote the release to **Production**

## 7. Local Housekeeping
- [ ] Back up `~/.android/aislesense-upload.jks` and the `RELEASE_*` values from `local.properties` to a password manager
- [ ] Rename the local project folder when ready:
  ```sh
  mv /Users/yehudalehrfield/git/yehleh/aislewise /Users/yehudalehrfield/git/yehleh/aislesense
  ```
