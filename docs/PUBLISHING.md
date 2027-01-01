# Signing and publishing

## Build a signed release

Install the toolchain and build the native bridge as described in the [README](../README.md#build-from-source). Create a private release key in Android Studio or with JDK `keytool`. Back up the keystore and its passwords separately from the source tree. Use the same key for future updates.

Create an ignored local `keystore.properties` at the repository root. Use your own local paths and credentials.

```properties
storeFile=/absolute/path/to/tomicam-release.p12
storePassword=REPLACE_LOCALLY
keyAlias=tomicam-release
keyPassword=REPLACE_LOCALLY
```

```sh
./scripts/build-bridge.sh
./gradlew testDebugUnitTest assembleRelease
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk
```

The release is unsigned if you omit `keystore.properties`. The release APK and debug APK normally have different signatures. Android requires the original signature for an in-place update.

## Publish to GitHub

If you extracted the source ZIP, initialize it before adding a remote.
The prepared local repository already has a `main` branch.

```sh
git init -b main
git add .
git commit -m "Publish SideCam"
```

1. Create an empty GitHub repository and copy its remote URL. Then run these commands from the prepared source repository.

   ```sh
   git remote add origin YOUR_GITHUB_REPOSITORY_URL
   git push -u origin main
   ```

2. In GitHub, open **Releases → Draft a new release**. Use tag `v0.1.8` and attach `SideCam-0.1.8.apk` and its `.sha256` file. Use the verified signed APK, or sign one with a key you will retain for future releases. Include the supported TV/camera combination and existing debug-install caveat in the release notes.
3. Check the README renders all five screenshots and the assets download. Keep the release signing key, passwords, build output directories, and any private device diagnostics outside the public repository.

GitHub’s [instructions for pushing an existing repository](https://docs.github.com/en/get-started/git-basics/adding-locally-hosted-code-to-github) and [managing a release](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository) cover the corresponding GitHub steps.
