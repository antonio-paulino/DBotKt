package pt.paulinoo.dbotkt.monitoring

import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.entities.MessageEmbed
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.Embeds

/** Builds the health and statistics panel shown to bot admins. */
class StatsService(
    private val music: MusicService,
    private val metrics: BotMetrics,
) {
    fun panel(
        jda: JDA,
        requestedBy: String,
    ): MessageEmbed {
        val healthy = jda.status == JDA.Status.CONNECTED
        val audio = music.stats()
        val totals = metrics.snapshot()
        val system = SystemStats.snapshot()
        val usedHeap = SystemStats.formatBytes(system.usedHeapBytes)
        val maxHeap = SystemStats.formatBytes(system.maxHeapBytes)
        val processLoad = SystemStats.formatLoad(system.processCpuLoad)
        val systemLoad = SystemStats.formatLoad(system.systemCpuLoad)

        return Embeds.builder(
            level = if (healthy) EmbedLevel.SUCCESS else EmbedLevel.WARNING,
            title = "📊 Bot Health & Statistics",
            footer = "Requested by $requestedBy",
        ).apply {
            addField("Status", "${if (healthy) "🟢" else "🟡"} ${jda.status.name}", true)
            addField("Gateway Ping", "${jda.gatewayPing} ms", true)
            addField("Uptime", SystemStats.formatUptime(system.uptimeMillis), true)

            addField("Servers", jda.guildCache.size().toString(), true)
            addField("Members", jda.guildCache.sumOf { it.memberCount.toLong() }.toString(), true)
            addField("Voice Connections", jda.guildCache.count { it.audioManager.isConnected }.toString(), true)

            addField("Players", "${audio.totalPlayers} (${audio.playing} ▶ / ${audio.paused} ⏸)", true)
            addField("Queued Tracks", audio.queuedTracks.toString(), true)
            addField("Queued Duration", SystemStats.formatUptime(audio.queuedDurationMs), true)

            addField("Tracks Played", totals.tracksPlayed.toString(), true)
            addField("Commands Run", totals.commandsExecuted.toString(), true)
            addField("Errors", totals.errors.toString(), true)

            val youtube = totals.youtubePlays.entries.joinToString(" • ") { (backend, plays) -> "${backend.label}: $plays" }
            addField("YouTube Audio", youtube, false)

            addField("Heap Memory", "$usedHeap / $maxHeap", true)
            addField("CPU", "proc $processLoad • sys $systemLoad", true)
            addField("Threads / Cores", "${system.threadCount} / ${system.availableProcessors}", true)

            addField("JVM", system.jvmVersion, true)
            addField("OS", "${system.osName} (${system.osArch})", true)
        }.build()
    }
}
