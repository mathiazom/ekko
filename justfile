# Developer commands. Run `just` to list them.
# The box has an older just than the Mac (Debian's 1.40), so avoid newer features.
# [group('mac')] recipes need the Mac: its emulator, its feed addresses or its push access.

[private]
default:
    @just --list

# Boot the emulator, then run the server and the bridge until Ctrl-C
[group('mac')]
dev:
    scripts/dev/dev.sh

# Run the local server on 127.0.0.1:8090
[group('mac')]
server:
    scripts/dev/server.sh

# Let the box reach the emulator, and keep the server port forwarded
[group('mac')]
bridge:
    scripts/devbridge/host-bridge.sh

# Start an emulator unless one is running
[group('mac')]
emulator:
    scripts/dev/emulator.sh

# Wipe the local server's data and create the dev logins
[group('mac')]
reset-server:
    scripts/dev/reset-server.sh

# Tag and push a new app version: patch, minor or major
[group('mac')]
release part="patch":
    scripts/release.sh {{ part }}

# Build the debug APK and install it on the emulator
install:
    scripts/dev/install.sh

# Every check for the server and the app
check: check-server check-android

# gofmt, go vet and the Go tests
check-server:
    cd server && test -z "$(gofmt -l .)" && go vet ./... && go test ./...

# ktlint, Android lint and unit tests, plus any extra Gradle tasks
check-android *tasks:
    cd android && ./gradlew spotlessCheck lintDebug testDebugUnitTest {{ tasks }}

# Unit tests matching a Gradle filter, where * is the only wildcard: just test-android '*Lane*'
test-android filter:
    cd android && ./gradlew testDebugUnitTest --tests {{ quote(filter) }}
