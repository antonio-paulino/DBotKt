package pt.paulinoo.dbotkt.testing

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager
import com.sedmelluq.discord.lavaplayer.player.event.AudioEvent
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventListener
import com.sedmelluq.discord.lavaplayer.player.event.TrackEndEvent
import com.sedmelluq.discord.lavaplayer.player.event.TrackExceptionEvent
import com.sedmelluq.discord.lavaplayer.player.event.TrackStartEvent
import com.sedmelluq.discord.lavaplayer.player.event.TrackStuckEvent
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo
import com.sedmelluq.discord.lavaplayer.track.TrackMarker
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import net.dv8tion.jda.api.managers.AudioManager
import java.lang.reflect.Proxy
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Future

/** Implements an interface by answering each method through [answer], given its name and arguments. */
inline fun <reified T : Any> stub(crossinline answer: (String, List<Any?>) -> Any? = { _, _ -> null }): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args?.first()
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "stub ${T::class.simpleName}"
            else -> answer(method.name, args?.toList().orEmpty())
        }
    } as T

class FakeTrack(
    private val name: String,
    private val length: Long = 180_000,
    private val stream: Boolean = false,
) : AudioTrack by stub() {
    private var data: Any? = null
    private var playedPosition = 0L

    override fun getInfo() = AudioTrackInfo(name, "author", length, name, stream, "https://example.com/$name")

    override fun getDuration() = length

    override fun getPosition() = playedPosition

    override fun setPosition(position: Long) {
        playedPosition = position
    }

    override fun isSeekable() = !stream

    var marker: TrackMarker? = null
        private set

    override fun setMarker(marker: TrackMarker?) {
        this.marker = marker
    }

    override fun getUserData(): Any? = data

    override fun setUserData(userData: Any?) {
        data = userData
    }

    override fun makeClone(): AudioTrack = FakeTrack(name, length, stream)

    override fun toString() = name
}

/** Like Lavaplayer's own player, it holds a private lock while it reports the end of a track. */
class FakeAudioPlayer : AudioPlayer by stub() {
    private val switchLock = Any()
    private val listeners = mutableListOf<AudioEventListener>()

    @Volatile
    private var active: AudioTrack? = null
    private var paused = false
    private var level = 100

    val started = java.util.Collections.synchronizedList(mutableListOf<AudioTrack>())

    override fun getPlayingTrack(): AudioTrack? = active

    override fun playTrack(track: AudioTrack?) {
        startTrack(track, false)
    }

    override fun startTrack(
        track: AudioTrack?,
        noInterrupt: Boolean,
    ): Boolean {
        synchronized(switchLock) {
            val previous = active
            if (noInterrupt && previous != null) return false
            active = track
            if (previous != null) dispatch(TrackEndEvent(this, previous, AudioTrackEndReason.REPLACED))
        }
        if (track == null) return false
        started += track
        dispatch(TrackStartEvent(this, track))
        return true
    }

    override fun stopTrack() = end(AudioTrackEndReason.STOPPED)

    override fun destroy() = stopTrack()

    override fun isPaused() = paused

    override fun setPaused(value: Boolean) {
        paused = value
    }

    override fun getVolume() = level

    override fun setVolume(volume: Int) {
        level = volume
    }

    override fun addListener(listener: AudioEventListener) {
        listeners += listener
    }

    fun end(reason: AudioTrackEndReason): Unit =
        synchronized(switchLock) {
            val track = active ?: return
            active = null
            dispatch(TrackEndEvent(this, track, reason))
        }

    fun breakCurrentTrack() =
        dispatch(TrackExceptionEvent(this, active, FriendlyException("broken", FriendlyException.Severity.COMMON, null)))

    fun reportStuck() = dispatch(TrackStuckEvent(this, active, 30_000, null))

    private fun dispatch(event: AudioEvent) = listeners.forEach { it.onEvent(event) }
}

/** Hands out one [player] and answers every lookup through [onLoad]. */
class FakePlayerManager(
    var onLoad: (String, AudioLoadResultHandler) -> Unit = { _, handler -> handler.noMatches() },
) : AudioPlayerManager by stub() {
    val player = FakeAudioPlayer()

    override fun createPlayer(): AudioPlayer = player

    override fun loadItemOrdered(
        orderingKey: Any?,
        reference: AudioReference,
        resultHandler: AudioLoadResultHandler,
    ): Future<Void?> {
        onLoad(reference.identifier, resultHandler)
        return CompletableFuture.completedFuture(null)
    }
}

class FakeGuild(val id: Long = 1L) {
    @Volatile
    var connected = false

    /** Set to false to act like Discord while it is still completing the connection. */
    @Volatile
    var connectsImmediately = true

    @Volatile
    var connectionRequests = 0

    private val audio =
        stub<AudioManager> { method, _ ->
            when (method) {
                "openAudioConnection" -> {
                    connectionRequests++
                    connected = connectsImmediately
                    null
                }
                "closeAudioConnection" -> null.also { connected = false }
                "isConnected" -> connected
                else -> null
            }
        }

    val guild: Guild =
        stub { method, _ ->
            when (method) {
                "getIdLong" -> id
                "getId" -> id.toString()
                "getName" -> "Test Server"
                "getAudioManager" -> audio
                else -> null
            }
        }
}

fun silentChannel(): MessageChannel = stub()
