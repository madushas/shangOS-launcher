# Releasing

A release is a git tag. Pushing `v0.3.0` makes GitHub Actions build, sign and publish it (`.github/workflows/release.yml`).
The signing key never leaves GitHub: it is stored as secrets of a protected environment, and the workflow refuses to publish
anything signed by a different key.

## One-time setup

1. **Create the signing key**, once, on your own computer. This key *is* the app's identity: Android only installs updates signed by the
   same key, so back it up (offline, twice) and never commit it.
   ```
   keytool -genkeypair -keystore shangos-release.jks -alias shangos -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=shangOS release, O=madushas"
   ```
2. **Record its fingerprint** (the workflow compares against this, and users compare against it):
   ```
   keytool -list -v -keystore shangos-release.jks -alias shangos | grep SHA256:
   ```
3. **In the repository settings**
   - Environments, New environment `release`. Tick *Required reviewers* and add yourself: nothing is signed until you approve each release.
   - In that environment add secrets: `SHANGOS_KEYSTORE_B64` (`base64 -w0 shangos-release.jks`), `SHANGOS_KS_PASS` (the password),
     `SHANGOS_KEY_ALIAS` (`shangos`).
   - Add a repository *variable* (not a secret) `SHANGOS_CERT_SHA256` with the fingerprint from step 2. A build signed with any other key fails.
   - Optionally protect `main` (pull requests, the `build` check required) and add a tag rule so only maintainers can create `v*` tags.
4. Publish the fingerprint where users can find it: the website's download page and the release notes (the workflow adds it to the notes). The installers already check it: `KNOWN_CERT_SHA256` in `shangos.sh`, `docs/setup.sh` and `docs/setup.ps1` is the default pin, `SHANGOS_CERT_SHA256` overrides the expected value (for example while testing a build signed with another key), and `SHANGOS_ALLOW_ANY_CERT=1` skips the check for a development build you trust. A downloaded APK signed by another key is refused and deleted. When the release key changes, update the default in all three installers and the fingerprint on the site together.

## Making a release

1. Update `VERSION` (`versionName` and a higher `versionCode`) and add a `## X.Y.Z` section to `CHANGELOG.md`. The section becomes the release notes. Copy `CHANGELOG.md` to `res/raw/changelog` so the in-app What's new matches (`tools/lint.sh` checks they are byte-for-byte identical).
2. Run the release gates locally far enough to catch drift: `./test/run.sh` (includes
   `BackupFixtureTest`, the committed backup v1 0.9.1/0.9.4 fixtures and property/cap tests),
   `./tools/lint.sh` (includes `./tools/verify-claims.sh`), `./tools/audit.sh` after building all
   three variants, `./tools/privacy-scan.sh`, and `python3 tools/build-site.py --check`.
   Merge to `main` through a pull request; wait for the `build` check.
3. Tag and push:
   ```
   git tag v0.3.0 && git push origin v0.3.0
   ```
   A tag with a hyphen (`v0.3.0-rc1`) is published as a pre-release. The tag must equal `v` plus `versionName`, and the commit must be on `main`.
4. Approve the run in the Actions tab. It runs the checks, builds the `release` and `offline` APKs, signs them, checks the certificate, builds
   again to prove the result is reproducible, writes `SHA256SUMS`, attaches a build-provenance attestation and creates the release.
5. Verify the published APK yourself once: `sha256sum -c SHA256SUMS`, and `apksigner verify --print-certs` shows the expected fingerprint.
6. Update the hero's APK size in `tools/site/home.html` to the published asset's size (`gh release view vX.Y.Z --json assets`)
   and run `python3 tools/build-site.py`. A size that no longer matches what the download button serves is a false claim on the home page.

## Before the first public release

- The website is live at the address the in-app QR code points to (`https://shangos.madusha.dev/setup`). The code is generated from that
  address; if it ever changes, the QR drawable must be regenerated.
- A test install from the release APK works over the previous one (same key), and `shangos.sh wizard` can download and verify it.

## Downgrades and backup compatibility

- **No automatic downgrade.** Installing an older build over a newer one is not supported by the
  app and does not roll settings back. An older build leaves the newer SharedPreferences file
  untouched (`Prefs.migrate` returns when the stored schema is newer), ignores keys/fields it does
  not know, and keeps what it understands; features added in the newer version may look reset
  until the newer build is restored. Do not downgrade to avoid a recovery step without keeping a
  backup first.
- **Backup format v1 is frozen for 1.0.** Backups written by 0.9.1 (schema 3) must still restore in
  1.0.0; `test/fixtures/backup-v1-0.9.1.zip` and `backup-v1-0.9.4.zip` are committed compatibility
  fixtures regenerated only by `tools/make-backup-fixtures.py` and pinned by
  `test/BackupFixtureTest.java`. A backup whose manifest schema is newer than the installing build
  understands is rejected with "This backup was made by a newer version of shangOS." rather than
  partially applied; legacy schema-3 base keys map into the profile namespace on restore.

## If the key is lost or leaked

A lost key means existing installs cannot be updated: users must uninstall and install a new build under a new key. A leaked key means anyone can sign
an APK that Android will accept as an update. Revoke by rotating: create a new key, publish its fingerprint, and ask users to reinstall.
