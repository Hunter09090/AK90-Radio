# AK90 Radio
Mobile-first Android voice radio prototype.

## Cloud build from a phone
1. Upload the source archive `AK90-Radio-v0.1.1-MobileBuild-Source.zip` to the repository root using **Add file → Upload files**.
2. Commit the upload to `main`.
3. GitHub Actions automatically unpacks the source and builds the debug APK.
4. Open **Actions**, select the latest **AK90 Radio Android APK** run, and download the `AK90-Radio-debug-apk` artifact.
5. Extract the artifact ZIP and install `app-debug.apk`.

The archive must contain the `AK90-Radio-Phase1/` project folder.
The workflow installs Android platform 35 and Build Tools 35.0.0; it intentionally avoids the obsolete SDK package named `tools`.
A green Actions run confirms compilation only; test on two physical phones before relying on audio communication.
