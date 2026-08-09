# Structure Creator (Kotlin / Android)

A native Kotlin rewrite of the original Kivy `structure_creator.py` app.

Same four actions as the original, using Android's Storage Access Framework
instead of raw filesystem paths (required on modern Android):

- **Create Structures** — paste a tree, generate all folders & files
- **Write Files** — paste `filename` + content blocks, write/overwrite them
- **Copy Structure** — pick a folder, copy its tree to the clipboard
- **Copy Structure + Text** — copy the tree **and** every file's full content

## Project layout

```
StructureCreatorApp/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/structurecreator/app/
│       │   ├── MainActivity.kt        ← UI (Compose)
│       │   ├── FolderOps.kt           ← SAF file/folder operations
│       │   └── StructureParser.kt     ← tree/file-block parsing (ported from Python)
│       └── res/
│           ├── drawable/icon.png      ← app icon — replace this file
│           └── values/, xml/
├── build.gradle.kts
├── settings.gradle.kts
└── .github/workflows/build.yml        ← builds the APK automatically
```

## 📌 Where to put your icon

Replace **`app/src/main/res/drawable/icon.png`** with your own image, keeping
the exact same filename (`icon.png`). A placeholder icon is included so the
project builds successfully even before you swap it in. Square PNG, ideally
512×512, works best.

## Why there's no `gradlew` / wrapper jar

The Gradle wrapper jar is a binary file. It's normally downloaded from
Gradle's servers, so it can't be handwritten. Instead, the included GitHub
Actions workflow installs Gradle directly on the runner — you don't need the
wrapper to build via CI. If you later open the project in Android Studio, it
will offer to regenerate the wrapper for you automatically; that's fine.

## Build it — Termux → GitHub → automatic APK

Termux itself can't build Android apps directly (no Android SDK / build
tools installed). The practical path is: push the code from Termux to
GitHub, and let GitHub Actions build the APK for you. Full steps below.

### 1. Get this project onto your phone

Extract this zip on your phone (e.g. with a file manager), or move it into
Termux's storage. Then in Termux:

```bash
pkg update
pkg install git
termux-setup-storage        # lets Termux see your phone's shared storage
cd /sdcard/StructureCreatorApp   # cd to wherever you extracted the zip
```

### 2. Create a GitHub repo

On github.com (in a browser, or the GitHub app), create a new **empty**
repository — no README, no .gitignore, no license (this project already
has those). Note the URL, e.g.:

```
https://github.com/<your-username>/structure-creator.git
```

### 3. Push from Termux

```bash
git init
git add .
git commit -m "Initial commit"
git branch -M main
git remote add origin https://github.com/<your-username>/structure-creator.git
git push -u origin main
```

GitHub will ask for credentials. Password auth is disabled for git pushes,
so use a **Personal Access Token** in place of a password:

- GitHub app/site → Settings → Developer settings → Personal access tokens
  → Generate new token (classic) → check the `repo` scope.
- When Termux prompts for a password, paste the token instead.

To avoid re-entering it every time:

```bash
git config --global credential.helper store
```

### 4. Let GitHub Actions build the APK

As soon as you push, the workflow in `.github/workflows/build.yml` runs
automatically. On GitHub:

1. Open your repo → the **Actions** tab.
2. Watch the "Build APK" run (usually 2–4 minutes).
3. When it finishes, open the run → scroll to **Artifacts** →
   download `app-debug-apk`. It's a zip containing `app-debug.apk`.

### 5. Install it on your phone

Download the artifact zip on your phone, extract `app-debug.apk`, tap it,
and allow "install unknown apps" for your browser/file manager if prompted.
This is a debug build, so no signing setup is needed.

### Making changes later

Edit files in Termux (`nano`, `vim`, or any editor), then:

```bash
git add .
git commit -m "describe your change"
git push
```

Every push triggers a fresh build automatically — grab the new APK from the
Actions tab the same way.
