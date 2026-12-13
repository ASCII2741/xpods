# Release checklist

Things only the maintainer can do before publishing a release.

1. **Privacy effective date.** Set `xpods_privacy_effective_date` in
   `android/app/src/main/res/values/xpods_brand.xml` and the `Effective date:` line in `PRIVACY.md`
   to the same date whenever the policy changes. If the string is empty the app leaves the
   effective-date line out. The Contact line in `PRIVACY.md` already names the issues URL (the value
   of `xpods_issues_url`).
2. **Contact email (optional).** `xpods_contact_email` stays empty: the app then hides Email
   support and names the issues URL as the contact. If you add an address, put it in the Contact line of
   `PRIVACY.md` too.
3. **Screenshots.** The old screenshots were removed. Take new ones with the current design and link
   them from `README.md`.
4. **GitHub Actions.** Keep Actions disabled for the repository (Settings > Actions > General > Disable
   actions), also on a newly created repository before its first push. `ci-android.yml` only runs when
   started by hand and never publishes a release.

## Publishing a release

1. Bump `android/version.properties`, then run `./gradlew printAppVersion` from `android/` to get the
   version name and code.
2. Set the root module to the same version: `version` and `versionCode` in
   `root-module-manual/module.prop`, and `version`, `versionCode` and `zipUrl` in
   `extras/update_nonpatch.json`.
3. Set the privacy effective date (step 1 above) if the policy changed.
4. Build with `./gradlew collectReleaseArtifacts` and check the APK signature before uploading:
   `apksigner verify --print-certs release/Xpods-FOSS-vX.Y.Z-<code>-release.apk` must pass and show a
   signer DN with `CN=ASCII2741`.
5. Upload only the `-release` APK and the `-release` root-module zip. Never upload debug builds.
6. Tag `vX.Y.Z` on `main` and write the release notes by hand.
