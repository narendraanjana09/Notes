# Notes (Compose Multiplatform)

Kotlin 2.4 · Compose Multiplatform 1.13 · Room KMP · DataStore · Ktor · Android + iOS.

* `shared/` – all UI, data, auth and migration code (commonMain) + platform bits (androidMain / iosMain)
* `androidApp/` – thin Android host (`MainActivity`)
* `iosApp/` – SwiftUI host (`iosApp.xcodeproj`); its build phase runs `:shared:embedAndSignAppleFrameworkForXcode`. Open it in Xcode and run on a simulator.

Build: `./gradlew :androidApp:assembleDebug` (JDK 17).

## Legacy migration
On first launch the app reads the old `notes_db` (Room) and `Notes` SharedPreferences, imports every note into `notes_v2.db`
(idempotent via `legacyKey`), verifies, sets the DataStore flag `legacy_local_migrated`, then deletes the old DB and prefs.
After the first sign-in it imports the old Firebase RTDB data (`NotesApp/data/<uid>`), verifies, and deletes `data/<uid>` and `users/<uid>` from RTDB.

## Google sign-in checklist (needs you)
1. Firebase console → project `shiksha-aid` → Authentication → Sign-in method: enable **Google** and **Apple** (Email/Password is not needed).
2. Project settings → your Android app `com.nsa.notes`: add the **SHA-1 and SHA-256** of your debug keystore (`./gradlew signingReport`) and release keystore.
3. Google Cloud console → Credentials: ensure an **Android OAuth client** exists for `com.nsa.notes` + SHA-1, and a **Web client**; its ID goes in `auth/FirebaseConfig.kt` (`GOOGLE_WEB_CLIENT_ID`).
4. Realtime Database rules must allow an authenticated user to read/write `NotesApp/data/{uid}` and `NotesApp/users/{uid}` (needed for cloud migration/delete) **and `NotesApp/v2/{uid}`** (Auto Sync), e.g. `"v2": {"$uid": {".read": "auth.uid === $uid", ".write": "auth.uid === $uid"}}`.
5. API key restrictions (Cloud console): allow Identity Toolkit API + Secure Token API + Realtime Database for the key in `FirebaseConfig.kt`.
6. Test device needs Google Play services + a Google account.
7. iOS: add `GoogleService-Info.plist`, add the `GoogleSignIn-iOS` SPM package, register the `REVERSED_CLIENT_ID` URL scheme, and set `IosGoogleSignIn.provider` from Swift to return the ID token.

## Import & export (Profile > Data > Import & export data)
* **Export backup**: a zip (`notes.json` + `images/` + readable `text/` copies) with every note, folder, colour, pin/lock flag, drawing, picture, Recently deleted entries and display settings.
* **Import backup**: restores such a zip; matching notes are merged by creation time (newest edit wins), missing folders are created, pictures are restored.
* **Download all my data**: a read-only zip (`data.json`, `notes/*.txt`, `images/`, `README.txt`). It cannot be imported back.
* A single note can be exported from the editor menu (Export note); the file is a normal backup zip.
* Backups are uncompressed (stored) zips so the same code runs on Android and iOS.

## Recently deleted
Notes stay in Folders > Recently deleted for 30 days. Anything older is removed at app start and whenever that screen opens.

## Reminders
Notifications (Profile > Notifications) ask for permission on first use (Android 13+ / iOS). Two reminders a day: one at a random time 8:00-10:30 and one 18:30-21:00, with a friendly prompt to write a note or task. Android uses exact-ish alarms re-armed after each one and after reboot; iOS schedules the next 14 days of local notifications on every launch.

## Auto Sync
Profile > Auto Sync (needs sign-in). Notes, folders and deletions sync to `NotesApp/v2/<uid>` (last-write-wins by `updatedAt`). Text, checklists and drawings sync; inserted images stay on the device.

## Known gaps
* Google sign-in and Firebase calls are coded but untested on a real account.
* iOS: the app builds and launches on the simulator; the share-sheet export, file importer, photo picker and notifications are written but still need an on-device pass. Google sign-in needs the Swift provider (checklist step 7). Intel-simulator (iosX64) unsupported.
* Imported zips must be uncompressed (the ones the app writes are); re-zipped archives with compression are rejected with a message.
