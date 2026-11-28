# Build Mcgg Automation by Jiu from the existing GitHub repository

This project keeps the existing repository `jiuu13/Mcgg-Automation-test`. The Android
app display name and artwork have been rebranded to **Mcgg Automation by Jiu**; the
Android application ID remains `com.turboroll.assist`.

## Update the existing repository

1. Download and extract this source archive.
2. Copy the contents of `Mcgg-Automation-test-main` into your existing local clone of
   `Mcgg-Automation-test`, replacing the previous project files. Keep the repository's
   `.git` directory.
3. From the repository root, run:

```bash
git add .
git commit -m "Rebrand app as Mcgg Automation by Jiu"
git push origin main
```

## Download the APK from GitHub Actions

1. Open `https://github.com/jiuu13/Mcgg-Automation-test`.
2. Select the **Actions** tab and open the latest workflow run.
3. When it completes successfully, find the **Artifacts** section.
4. Download `McggAutomationByJiu-debug-apk` and extract `app-debug.apk`.

The workflow uses JDK 17, Android SDK Platform 35 / Build Tools 35.0.0, and Gradle
8.10.2. A green CI build confirms that the source compiles, but does not validate
shop recognition, gold OCR calibration, tap coordinates, or Auto Sell behavior on
a physical device.
