# 1. Emulator / device par build & run (development)

cd app && android run

# 2. Format, Lint & Unit Tests

./gradlew ktlintFormat && ./gradlew ktlintCheck lintDebug testDebugUnitTest

# 3. Signed Release APK build (app/build/outputs/apk/release/app-release-v\*.apk)

./gradlew assembleRelease

# 4. New version tag + Changelog + GitHub Release

./scripts/release.sh 2.4.0 "Release summary"
