# syntax=docker/dockerfile:1

# ---- Build stage: compile the fat jar with the full JDK ----
# Runs on the build machine's own architecture: the jar is portable, and Gradle is very slow under
# emulation. TARGETARCH only selects which native audio libraries are bundled.
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk AS build
# Provided automatically by buildx; used to keep one Gradle cache per target arch so
# concurrent multi-platform builds don't fight over the same cache lock.
ARG TARGETARCH
WORKDIR /src

COPY . .

# Cache the Gradle home and project cache across builds so only changed sources recompile.
RUN --mount=type=cache,target=/root/.gradle,id=gradle-home-$TARGETARCH \
    --mount=type=cache,target=/src/.gradle,id=gradle-project-$TARGETARCH \
    chmod +x gradlew && ./gradlew --no-daemon -PtargetArch=$TARGETARCH clean shadowJar

# yt-dlp needs a JavaScript runtime to solve YouTube's challenges.
FROM denoland/deno:bin-2.9.10 AS deno

# ---- Runtime stage: small JRE image with only what playback needs ----
FROM eclipse-temurin:25-jre
ARG YTDLP_VERSION=2026.12.12
# Used when YTDLP_PATH is set: YouTube changes faster than this image is rebuilt.
ENV YTDLP_AUTO_UPDATE=true
WORKDIR /app

# ffmpeg + python3 are required by yt-dlp; curl only to fetch the yt-dlp binary.
RUN apt-get update && \
    apt-get install -y --no-install-recommends \
        ffmpeg \
        python3 \
        ca-certificates \
        curl && \
    curl -fsSL "https://github.com/yt-dlp/yt-dlp/releases/download/${YTDLP_VERSION}/yt-dlp" -o /tmp/yt-dlp && \
    curl -fsSL "https://github.com/yt-dlp/yt-dlp/releases/download/${YTDLP_VERSION}/SHA2-256SUMS" -o /tmp/yt-dlp.sha256 && \
    cd /tmp && grep ' yt-dlp$' yt-dlp.sha256 | sha256sum --check --ignore-missing - && \
    mv /tmp/yt-dlp /usr/local/bin/yt-dlp && \
    chmod a+rx /usr/local/bin/yt-dlp && \
    apt-get clean && \
    rm -rf /var/lib/apt/lists/* /tmp/* /var/tmp/*

COPY --from=deno /deno /usr/local/bin/deno
COPY --from=build /src/DBotKt.jar .

# The bot exposes GET /health on HEALTH_PORT (default 8080); it returns 503 when the
# Discord gateway is down, so the healthcheck fails fast on an unhealthy bot.
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD if [ "${HEALTH_ENABLED:-true}" = "false" ]; then exit 0; else curl -fsS "http://localhost:${HEALTH_PORT:-8080}/health" || exit 1; fi

CMD ["java", "--enable-native-access=ALL-UNNAMED", "-jar", "DBotKt.jar"]
