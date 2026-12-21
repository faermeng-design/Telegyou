# Security notes

## Android signing key exposure

The repository previously tracked `TMessagesProj/config/release.keystore` and stored its signing passwords in `gradle.properties`. The keystore was used to sign APKs distributed directly to users through Telegram. Treat the signing identity as compromised.

Removing the file from the current branch does **not** remove it from Git history, forks, existing clones, cached archives, or copies already downloaded. A history rewrite can reduce future exposure, but cannot revoke copies already obtained.

## Important: direct APK distribution and update compatibility

Because APKs are distributed directly rather than through Google Play App Signing, Android validates updates against the signing certificate already installed on each device.

- A newly generated keystore **cannot update installations signed with the old certificate**.
- Keep a protected, offline backup of the old keystore for a controlled compatibility transition. Do not put it back in Git.
- The old key is still compromised: anyone holding it may be able to sign an APK that Android accepts as an update if the package name and versioning are compatible.
- For long-term recovery, prepare a new app identity (new Android application ID/package name) and a new signing key. Users will need to install it as a separate app and sign in again. Cloud Telegram chats normally sync after login; device-local data such as secret chats and local-only state may not transfer.
- Do not change the production application ID or publish a differently signed APK under the existing ID until a migration/release plan is ready.

## Build configuration

Debug builds use the Android Gradle Plugin's standard debug signing key. Release and standalone variants require these values outside source control:

- `RELEASE_STORE_FILE`: path to the keystore on the build machine
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

For the old, compromised key, keep the master copy offline in an encrypted password manager or secure vault. If you must use it to publish a compatible update, expose it only to a protected GitHub Actions Environment (for example, `production-release`) with required reviewers and deployment restricted to trusted branches. Prefer environment-scoped secrets over repository-wide secrets. Never commit the keystore or its passwords.

For a controlled compatibility release, store the old keystore bytes as a base64-encoded secret named `RELEASE_KEYSTORE_BASE64` in the protected release environment, alongside the password, alias, and key password. Only expose them to an approved release job. Before a release build, materialize the file on the runner:

```yaml
- name: Prepare release signing key
  env:
    RELEASE_KEYSTORE_BASE64: ${{ secrets.RELEASE_KEYSTORE_BASE64 }}
  run: |
    test -n "$RELEASE_KEYSTORE_BASE64"
    printf '%s' "$RELEASE_KEYSTORE_BASE64" | base64 --decode > "$RUNNER_TEMP/telegyou-release.keystore"
    chmod 600 "$RUNNER_TEMP/telegyou-release.keystore"
    echo "RELEASE_STORE_FILE=$RUNNER_TEMP/telegyou-release.keystore" >> "$GITHUB_ENV"
```

Also expose `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` to the release job from that protected environment. The current automated build workflows produce debug APKs; no production release job is configured yet. Do not add release signing secrets to jobs that do not publish release artifacts.

## Required follow-up actions

1. Add the signing material to a protected secret store and verify it can sign a test build. Do not send the keystore or its passwords in chat.
2. Plan a new package identity and signing key for the long-term replacement app, including user communication and a migration guide.
3. After coordinating with all contributors and automation, rewrite repository history to remove the old keystore blob, then force-push the cleaned history. This does not invalidate previously downloaded copies.
4. Review GitHub forks, release artifacts, workflow artifacts, local clones, and any other copies of the old keystore.
5. Review Firebase/Google Services API-key restrictions and any other credentials in the repository. Android client API keys are not automatically server secrets, but should be restricted to the intended package names, signing certificates, and APIs where supported.

Never publish a release APK from a build that reports patch-module failures.
