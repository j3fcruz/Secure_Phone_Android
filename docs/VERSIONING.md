# Versioning of delivered builds
Every delivered zip is a numbered release.
- Zip name: `Secure_Phone_v<versionName>_build<versionCode>.zip` (example: `Secure_Phone_v1.0.1_build2.zip`).
- Each new zip increments `versionCode` by 1 and bumps `versionName` (patch for fixes/small changes, minor for features) in `app/build.gradle.kts`, the single source of truth.
- Each new version adds a matching entry at the top of `Changelog.releases` (feature/settings/AboutModel.kt). `AboutVersionMappingTest` fails the build if it is missing.
- Settings → About shows the version name and build number read from the installed package, so it always matches the zip it was built from.
- Version history (newest first): 1.0.1 (build 2) About screen added; 1.0.0 (build 1) initial.
