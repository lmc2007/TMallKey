# Repository Guidelines

## Project Structure

- `fktm-android/` contains the Kotlin and Jetpack Compose app. Find feature packages under `app/src/main/java/com/fktm/app/`, resources in `app/src/main/res/`, and JVM tests in `app/src/test/java/`.
- `lspatch-module/` is a separate Android build. Its entry point is declared in `app/src/main/assets/xposed_init` and implemented in `Hook.kt`.
- `fktm/` contains the Python CLI, offline lock simulator, and water-service tools. Keep research artifacts in `reverse/` separate from production code.
- `.github/scripts/` supports release workflows. Treat `update/stable.json` as the source of truth for release metadata. Pages copies it into `docs/` during deployment.

## Build and Run

Use JDK 21 and Android SDK Platform 36. Run these PowerShell commands from the repository root. On macOS or Linux, replace `gradlew.bat` with `gradlew` and invoke it with Bash.

```powershell
./fktm-android/gradlew.bat -p fktm-android :app:assembleDebug
./fktm-android/gradlew.bat -p fktm-android :app:testDebugUnitTest :app:lintDebug
./lspatch-module/gradlew.bat -p lspatch-module :app:assembleRelease
```

These commands build the debug APK, run JVM tests and Android Lint, and build the standalone module, respectively. To run the app, open `fktm-android/` in Android Studio and select a device or emulator.

## Coding Style

Use four spaces for Kotlin and Python. Use PascalCase for Kotlin classes and Compose functions, lowerCamelCase for other Kotlin functions, and snake_case for Python functions. Follow `.gitattributes` for line endings, especially LF for shell scripts and CRLF for Windows batch files.

## Testing

Mirror production packages in JUnit 4 tests. Name files `<ClassName>Test.kt` and describe behavior in test names, such as `cleanupRemovesOnlyKnownUpdaterFiles`. Add regression cases for changed behavior.

Run `python fktm/cli.py selftest` for offline protocol checks and `python -m unittest discover -s .github/scripts` for release tooling. Use synthetic fixtures. Report emulator and physical-device results separately.

## Commits and Pull Requests

**Every commit subject and PR title must start with a type prefix.** Use `type: summary` or `type(scope): summary`, for example `fix(release): 校验打包工具指纹` or `docs: 更新构建说明`. Keep summaries short and focused. Chinese summaries are common.

In the PR description, explain the change, link relevant issues, list checks run, and include screenshots for visible UI changes.

## Security and Agent Instructions

Keep activation keys, cookies, raw captures, signing credentials, and original third-party APKs out of Git and PR attachments. Route GitHub plugin traffic through the local proxy on port `7897`.
