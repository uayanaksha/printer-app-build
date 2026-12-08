# syntax=docker/dockerfile:1

# Overridable for environments that require fully qualified image names.
ARG GRADLE_IMAGE=gradle:8.9-jdk17
ARG ALPINE_IMAGE=alpine:3.20

# ---------------------------------------------------------------------------
# Android SDK + Gradle toolchain
#
# The base image already ships Gradle 8.9 and JDK 17, which match the versions
# used by .github/workflows/build.yml and are compatible with AGP 8.7.3.
# ---------------------------------------------------------------------------
FROM ${GRADLE_IMAGE} AS sdk

ARG ANDROID_CMDLINE_TOOLS_VERSION=11076708
ARG ANDROID_PLATFORM=android-35
ARG ANDROID_BUILD_TOOLS=35.0.0

ENV ANDROID_HOME=/opt/android-sdk \
    ANDROID_SDK_ROOT=/opt/android-sdk \
    PATH=/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools:${PATH}

# The official Gradle image may switch to a non-root user; the build only needs
# a writable workspace, so keep things simple and build as root.
USER root

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl unzip \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p "${ANDROID_HOME}/cmdline-tools" \
    && curl -fsSL "https://dl.google.com/android/repository/commandlinetools-linux-${ANDROID_CMDLINE_TOOLS_VERSION}_latest.zip" -o /tmp/cmdline-tools.zip \
    && unzip -q /tmp/cmdline-tools.zip -d "${ANDROID_HOME}/cmdline-tools" \
    && mv "${ANDROID_HOME}/cmdline-tools/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest" \
    && rm /tmp/cmdline-tools.zip \
    && yes | sdkmanager --licenses > /dev/null \
    && sdkmanager --install \
        "platform-tools" \
        "platforms;${ANDROID_PLATFORM}" \
        "build-tools;${ANDROID_BUILD_TOOLS}" > /dev/null \
    && sdkmanager --list_installed

WORKDIR /workspace

# ---------------------------------------------------------------------------
# Compile the debug APK and run JVM unit tests (currently NO-SOURCE, but kept
# so the Docker build fails if tests are added later and break).
# ---------------------------------------------------------------------------
FROM sdk AS builder

COPY . .

RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    gradle --no-daemon --console=plain :app:assembleDebug :app:testDebugUnitTest \
    && test -f app/build/outputs/apk/debug/app-debug.apk

# ---------------------------------------------------------------------------
# Emulator smoke-test runner. Contains only an adb client; the emulator itself
# runs in the budtmo/docker-android container defined in docker-compose.yml.
# ---------------------------------------------------------------------------
FROM ${ALPINE_IMAGE} AS smoke

RUN apk add --no-cache android-tools \
    && adb version

COPY scripts/smoke-test.sh /usr/local/bin/smoke-test.sh
RUN chmod 0755 /usr/local/bin/smoke-test.sh

ENTRYPOINT ["/usr/local/bin/smoke-test.sh"]

# ---------------------------------------------------------------------------
# Artifact export stage.
#   docker build --target apk --output type=local,dest=dist .
# ---------------------------------------------------------------------------
FROM scratch AS apk
COPY --from=builder /workspace/app/build/outputs/apk/debug/app-debug.apk /app-debug.apk
