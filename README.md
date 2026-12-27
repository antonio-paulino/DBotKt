# DBotKT

A high-quality, low-footprint Discord music bot written in Kotlin, built on JDA and
Lavaplayer. It is designed to run across many guilds at once while keeping audio quality
at the maximum Discord allows (48 kHz Opus, high-quality resampling).

## Features

- Discord bot built with **JDA** (with native voice sending via **udpqueue**/**jdave**, incl. DAVE E2E voice)
- Audio playback using **Lavaplayer**, robust YouTube support via **youtube-source**
- **Spotify** tracks, albums, artists and playlists via **LavaSrc** (mirrored for playback)
- Every command works both with a **prefix** and as a **slash command**
- **Optional `yt-dlp` backend** — when enabled it becomes the primary YouTube source, with the native source as fallback
- **Interactive player message** with buttons (pause, skip, stop, queue, volume, shuffle, loop, clear, lyrics)
- **Equalizer** with presets (Flat, Bass Boost, Treble Boost, Pop, Rock, Jazz, Classical, Loudness) via a select menu or `!eq`, using Lavaplayer's native 15-band PCM equalizer (Flat = zero added CPU)
- **Lyrics** via [LRCLIB](https://lrclib.net) with a **pick-from-results** menu — choose the exact version (synced or plain)
- Loop modes (track / queue), seek, shuffle, reverse, swap, remove, skip-to, paginated queue
- Playback controls are restricted to users in the bot's voice channel; members with
  **Manage Server** can control an existing player from another channel
- **Persisted per-server settings** (prefix, volume, equalizer) restored on restart
- Per-user command **cooldown** to throttle spam
- **Health endpoint** (`GET /health`) + Docker `HEALTHCHECK`, and cumulative metrics (tracks played, commands, errors)
- Admin health panels (`stats`, `ping`, `servers`)
- Auto-leave immediately when the voice channel is empty, after 5 minutes of idle queue,
  or when the bot is disconnected by someone
- Tracks that fail or stop sending audio are reported and skipped, even in loop mode
- Graceful shutdown

## Requirements

- Java 25 or higher
- Gradle (wrapper included)
- A Discord bot token
- Spotify API credentials (Client ID & Secret)
- *(optional)* `yt-dlp` binary, 2025.11.12 or newer, and [Deno](https://deno.com) — only if you want to use the yt-dlp backend
- *(optional)* a [yt-cipher](https://github.com/kikkia/yt-cipher/) instance — only if you want remote signature solving

## Configuration

Environment variables:

| Variable | Required | Default | Description |
| --- | --- | --- | --- |
| `DISCORD_TOKEN` | ✅ | — | Discord bot token |
| `SPOTIFY_CLIENT_ID` | ✅ | — | Spotify client ID |
| `SPOTIFY_CLIENT_SECRET` | ✅ | — | Spotify client secret |
| `PREFIXES` | ➖ | `!` | Command prefixes, space-separated (e.g. `! .`) |
| `ADMIN_IDS` | ➖ | — | Comma-separated Discord user IDs allowed to use admin commands (`stats`, `ping`, `servers`) |
| `SPOTIFY_MARKET` | ➖ | `US` | ISO country code used for Spotify lookups |
| `TZ` | ➖ | system / `UTC` | Time zone for log timestamps (e.g. `Europe/Lisbon`) |
| `YTDLP_PATH` | ➖ | — | Path to the `yt-dlp` binary. If set, yt-dlp becomes the primary YouTube backend |
| `YTDLP_AUTO_UPDATE` | ➖ | `false` (`true` in the Docker image) | Update yt-dlp to its latest stable release at startup and once a day. Needs the full path in `YTDLP_PATH` |
| `YT_REFRESH_TOKEN` | ➖ | — | YouTube OAuth2 refresh token (enables OAuth on the native source) |
| `YT_CIPHER` | ➖ | — | URL of a yt-cipher instance for remote signature solving |
| `YT_CIPHER_PASSWORD` | ➖ | — | Password/token for the yt-cipher instance |
| `HEALTH_PORT` | ➖ | `8080` | Port for the `GET /health` endpoint |
| `HEALTH_ENABLED` | ➖ | `true` | Set to `false` to disable the health endpoint and Docker health probe |
| `COMMAND_COOLDOWN_SECONDS` | ➖ | `2` | Per-user, per-command cooldown to throttle spam (`0` disables) |
| `GUILD_SETTINGS_FILE` | ➖ | `data/guild-settings.json` | Where per-guild settings are persisted |

Required variables must be present and not empty, or the bot will not start. It lists every
problem it finds at once.

> **Note:** The bot will not work properly if you do not provide a Spotify client ID and
> secret, as they are required for Spotify track/playlist lookups. The use of yt-cipher
> (`YT_CIPHER`) is optional but recommended for better YouTube support.

## Commands

Every command works with a prefix (`!` by default, configurable through `PREFIXES`) and as a
slash command, for example `!play` and `/play`. `<required>` `[optional]`

| Command | Description |
| --- | --- |
| `play <query>` | Play a YouTube/Spotify link (track, album, artist or playlist), or search YouTube |
| `pause` / `resume` | Pause / resume playback |
| `skip` | Skip the current track; skipping the last one ends playback |
| `skipto <position>` | Skip to a position in the queue |
| `seek <time>` | Jump to a time in the current track, such as `1:30` or `90` |
| `loop [off\|track\|queue]` | Set the loop mode, or switch to the next one |
| `stop` | Stop, clear the queue and leave the channel |
| `nowplaying` (`np`) | Show the current track and bring the player controls back into view |
| `queue [page]` | Show the paginated queue |
| `clearqueue` | Clear the queue |
| `shuffle` / `reverse` | Shuffle / reverse the queue |
| `swap <first> <second>` | Swap two queued tracks |
| `remove <position>` | Remove a track from the queue |
| `volume <0-200>` | Set the volume, remembered per server |
| `eq <preset>` (`equalizer`) | Apply an equalizer preset (e.g. `bass_boost`, `rock`, `flat`), remembered per server |
| `lyrics` | Show lyrics for the current track, with a menu to pick the version |
| `settings` | Show this server's settings (Manage Server or bot admin) |
| `prefix [new prefix\|clear]` | Show, set or clear this server's prefix (Manage Server or bot admin) |
| `help` | Paginated help. Bot admins also see the admin page when using `/help` |
| `stats`, `ping`, `servers` | Bot admins only: health and statistics, latency, connected servers |

The persistent player message also exposes buttons and an equalizer/lyrics selector.

Starting playback requires the user to be connected to a voice channel. Commands and
player controls that change playback require the user to be in the same voice channel
as the bot. Members with **Manage Server** may control an existing player from outside
that channel. Read-only queue and lyrics controls remain available to everyone.

Per-server settings (prefix, volume, equalizer) are persisted to disk
([`GUILD_SETTINGS_FILE`](#configuration)) and restored on restart.

## Health & Monitoring

The bot serves a tiny HTTP health endpoint (no extra dependencies) for uptime monitoring
and container healthchecks:

```bash
curl http://localhost:8080/health
```

It returns **200** with a minimal JSON status when the Discord gateway is connected, and
**503** otherwise. Detailed operational statistics remain available only through the
admin commands. The Docker image declares a `HEALTHCHECK` against this endpoint, so
orchestrators can detect an unhealthy bot. Set `HEALTH_ENABLED=false` to disable it.

## Setup

1. **Clone the repository:**
   ```bash
   git clone https://github.com/antonio-paulino/DBotKt.git
   cd DBotKt
   ```

2. **Configure environment variables** (see [Configuration](#configuration)).

3. **Build the project:**
   ```bash
   ./gradlew build
   ```
   This produces a fat jar `DBotKt.jar` in the project root using Shadow, including merged
   service metadata required by runtime libraries.

4. **Run the bot:**
   ```bash
   java --enable-native-access=ALL-UNNAMED -jar ./DBotKt.jar
   ```

## Docker

### Using the prebuilt image

Update [docker-compose.yml](docker-compose.yml) with your environment variables, then:

```bash
docker compose up -d
```

The provided compose file also starts a [yt-cipher](https://github.com/kikkia/yt-cipher/)
(`ejs-api`) service. The bundled [Dockerfile](Dockerfile) already installs `yt-dlp`, Deno,
`python3` and `ffmpeg`, so setting `YTDLP_PATH=/usr/local/bin/yt-dlp` enables the yt-dlp
backend out of the box.

### Or run with the Docker CLI

```bash
docker run -d \
  --name DBotKT \
  --restart always \
  -e DISCORD_TOKEN=${DISCORD_TOKEN} \
  -e SPOTIFY_CLIENT_ID=${SPOTIFY_CLIENT_ID} \
  -e SPOTIFY_CLIENT_SECRET=${SPOTIFY_CLIENT_SECRET} \
  -e SPOTIFY_MARKET=US \
  -e PREFIXES="! ." \
  -e ADMIN_IDS=${ADMIN_IDS} \
  -e YTDLP_PATH=/usr/local/bin/yt-dlp \
  -e YT_REFRESH_TOKEN=${YT_REFRESH_TOKEN} \
  -e YT_CIPHER=${YT_CIPHER} \
  -e YT_CIPHER_PASSWORD=${YT_CIPHER_PASSWORD} \
  -e HEALTH_ENABLED=true \
  -e HEALTH_PORT=8080 \
  -p 8080:8080 \
  paulinoo/dbotkt:latest
```

### Local testing with only the yt-cipher service

To run the bot locally (e.g. from your IDE) against just the signature service:

```bash
docker compose -f docker-compose.cipher.yml up
```

It exposes the service on `http://localhost:8001`; point the bot at it with
`YT_CIPHER=http://localhost:8001` and `YT_CIPHER_PASSWORD=test`.

## Testing

```bash
./gradlew test
```

The suite mixes deterministic unit tests with real integration tests against the live
LRCLIB API. The integration tests retry and **skip** (rather than fail) when the network
is unavailable, so the build stays green offline.

## Development

Main code is in `src/main/kotlin/pt/paulinoo/dbotkt/`, tests in `src/test/kotlin/`:

| Package | Responsibility |
| --- | --- |
| `app` | Creates and connects every part of the bot; receives Discord events |
| `config` | Reads and validates the environment variables, in one place |
| `settings` | Per-server settings and prefixes |
| `access` | Who may use what |
| `command` | Command framework, and one package per group of commands |
| `interaction` | Buttons and menus |
| `audio` | Players, queues and sources. Knows nothing about how things are shown |
| `lyrics` | LRCLIB client and lyrics view |
| `ui` | Embeds, the player message and formatting |
| `monitoring` | Metrics, statistics and the health endpoint |

To add a command, implement `Command` and add it to its group (or to `BotApplication`). Its
`CommandSpec` is enough to register the slash command, parse prefix arguments, check access and
document it in `help`.

- Dependency versions are in [gradle/libs.versions.toml](gradle/libs.versions.toml).
- Code style is enforced with ktlint: `./gradlew ktlintCheck` (auto-fix with `ktlintFormat`).

## Troubleshooting

- **Bot won't start:** verify the required environment variables are set.
- **No YouTube playback:** try enabling `YT_CIPHER` (remote signatures) or `YTDLP_PATH` (yt-dlp backend).
- **No lyrics found:** LRCLIB matches by title + artist; obscure or mistitled tracks may have no entry. Use the version menu to pick an alternative.

## Credits

- [JDA](https://github.com/discord-jda/JDA)
- [Lavaplayer](https://github.com/lavalink-devs/lavaplayer)
- [LavaSrc](https://github.com/topi314/LavaSrc)
- [LavaLyrics](https://github.com/topi314/LavaSrc) / [LRCLIB](https://lrclib.net)
- [youtube-source](https://github.com/lavalink-devs/youtube-source)
- [udpqueue](https://github.com/MinnDevelopment/udpqueue.rs)
- [jdave](https://github.com/MinnDevelopment/jdave)
- [yt-dlp](https://github.com/yt-dlp/yt-dlp)
- [yt-cipher](https://github.com/kikkia/yt-cipher/)

## License

See [LICENSE](LICENSE) for details.
