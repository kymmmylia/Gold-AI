package com.goldai.mobile

import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.atomic.AtomicLong

/**
 * Coalesces concurrent requests for the same key into one in-flight operation.
 * Completed values are not cached: the next refresh can always fetch new data.
 */
internal class SingleFlightRequestCoordinator<K : Any, V : Any> {
    private val inFlight = ConcurrentHashMap<K, FutureTask<V>>()
    private val joinedRequests = AtomicLong(0L)

    fun execute(key: K, operation: () -> V): V {
        val candidate = FutureTask<V> { operation() }
        val existing = inFlight.putIfAbsent(key, candidate)
        val selected = existing ?: candidate

        if (existing == null) selected.run() else joinedRequests.incrementAndGet()

        try {
            return selected.get()
        } catch (error: ExecutionException) {
            val cause = error.cause ?: error
            when (cause) {
                is IOException -> throw cause
                is RuntimeException -> throw cause
                is Error -> throw cause
                else -> throw IOException("The shared market-data request failed.", cause)
            }
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException("Waiting for the shared market-data request was cancelled.").also {
                it.initCause(error)
            }
        } finally {
            if (existing == null) inFlight.remove(key, candidate)
        }
    }

    internal fun inFlightCount(): Int = inFlight.size
    internal fun joinedRequestCount(): Long = joinedRequests.get()
}

/**
 * A monotonically increasing generation prevents a slower, older response
 * from replacing the result of a request started more recently.
 */
internal class LatestRequestGate {
    private val generations = ConcurrentHashMap<String, AtomicLong>()

    fun begin(key: String): Long =
        generations.computeIfAbsent(key) { AtomicLong(0L) }.incrementAndGet()

    fun isLatest(key: String, generation: Long): Boolean =
        generations[key]?.get() == generation
}

internal class MarketDataHttpException(val statusCode: Int) :
    IOException("Market-data request failed (HTTP $statusCode).")

/** Bounded retry policy for transient transport and server failures only. */
internal object MarketDataRetryPolicy {
    const val MAX_ATTEMPTS = 3

    fun shouldRetry(error: IOException, attemptNumber: Int): Boolean {
        if (attemptNumber >= MAX_ATTEMPTS) return false

        return when (error) {
            is MarketDataHttpException ->
                error.statusCode == 408 ||
                    error.statusCode == 425 ||
                    error.statusCode == 429 ||
                    error.statusCode in 500..599
            is SocketTimeoutException,
            is ConnectException,
            is UnknownHostException,
            is NoRouteToHostException,
            is EOFException -> true
            else -> false
        }
    }

    fun delayBeforeRetryMillis(failedAttemptNumber: Int): Long =
        when (failedAttemptNumber) {
            1 -> 350L
            2 -> 900L
            else -> 1_500L
        }
}


internal enum class FeedCircuitState { CLOSED, OPEN, HALF_OPEN }

internal data class FeedCircuitSnapshot(
    val state: FeedCircuitState,
    val consecutiveFailures: Int,
    val retryAfterMillis: Long,
    val lastFailureAtMillis: Long?,
    val probeInFlight: Boolean = false
)

/**
 * Circuit breaker around one complete feed refresh cycle (including bounded
 * transport retries). Three consecutive failed cycles open the circuit.
 * Default cooldowns progress 90s -> 180s -> 300s maximum. A feed-specific
 * cooldown policy may override these values (for example, by market session).
 * After cooldown, exactly one half-open probe is admitted. A successful probe
 * resets the circuit.
 */
internal class FeedCircuitBreaker(
    private val failureThreshold: Int = 3,
    private val initialCooldownMillis: Long = 90_000L,
    private val maximumCooldownMillis: Long = 300_000L,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val cooldownPolicy: ((String, Int) -> Long)? = null
) {
    private data class MutableCircuit(
        var consecutiveFailures: Int = 0,
        var openUntilMillis: Long = 0L,
        var probeInFlight: Boolean = false,
        var lastFailureAtMillis: Long? = null
    )

    private val lock = Any()
    private val circuits = mutableMapOf<String, MutableCircuit>()

    init {
        require(failureThreshold > 0)
        require(initialCooldownMillis > 0L)
        require(maximumCooldownMillis >= initialCooldownMillis)
    }

    fun <T> execute(key: String, operation: () -> T): T {
        require(key.isNotBlank()) { "A feed circuit key is required." }
        val now = clockMillis()
        val retryAfterMillis = synchronized(lock) {
            val circuit = circuits[key] ?: return@synchronized null
            if (circuit.consecutiveFailures < failureThreshold) return@synchronized null
            if (now < circuit.openUntilMillis) {
                return@synchronized (circuit.openUntilMillis - now).coerceAtLeast(1L)
            }
            if (circuit.probeInFlight) return@synchronized 1_000L
            circuit.probeInFlight = true
            null
        }

        if (retryAfterMillis != null) throw FeedCircuitOpenException(key, retryAfterMillis)

        try {
            val result = operation()
            synchronized(lock) { circuits.remove(key) }
            return result
        } catch (cancelled: CancellationException) {
            // Lifecycle cancellation is not evidence of provider failure. Release
            // a half-open probe so the next foreground refresh can try again.
            synchronized(lock) {
                circuits[key]?.probeInFlight = false
            }
            throw cancelled
        } catch (error: Exception) {
            synchronized(lock) {
                val circuit = circuits.getOrPut(key) { MutableCircuit() }
                circuit.consecutiveFailures += 1
                circuit.probeInFlight = false
                val failedAt = clockMillis()
                circuit.lastFailureAtMillis = failedAt
                if (circuit.consecutiveFailures >= failureThreshold) {
                    val exponent = (circuit.consecutiveFailures - failureThreshold).coerceAtMost(20)
                    val multiplier = 1L shl exponent
                    val defaultCooldown = if (initialCooldownMillis > maximumCooldownMillis / multiplier) {
                        maximumCooldownMillis
                    } else {
                        (initialCooldownMillis * multiplier).coerceAtMost(maximumCooldownMillis)
                    }
                    val cooldown = cooldownPolicy
                        ?.invoke(key, circuit.consecutiveFailures)
                        ?.coerceAtLeast(1L)
                        ?: defaultCooldown
                    circuit.openUntilMillis = if (failedAt > Long.MAX_VALUE - cooldown) {
                        Long.MAX_VALUE
                    } else {
                        failedAt + cooldown
                    }
                } else {
                    circuit.openUntilMillis = 0L
                }
            }
            throw error
        }
    }

    fun snapshot(key: String): FeedCircuitSnapshot = synchronized(lock) {
        val now = clockMillis()
        val circuit = circuits[key] ?: return@synchronized FeedCircuitSnapshot(
            FeedCircuitState.CLOSED, 0, 0L, null
        )
        val state = when {
            circuit.consecutiveFailures < failureThreshold -> FeedCircuitState.CLOSED
            now < circuit.openUntilMillis -> FeedCircuitState.OPEN
            else -> FeedCircuitState.HALF_OPEN
        }
        FeedCircuitSnapshot(
            state = state,
            consecutiveFailures = circuit.consecutiveFailures,
            retryAfterMillis = (circuit.openUntilMillis - now).coerceAtLeast(0L),
            lastFailureAtMillis = circuit.lastFailureAtMillis,
            probeInFlight = circuit.probeInFlight
        )
    }
}

internal class FeedCircuitOpenException(
    val feedKey: String,
    val retryAfterMillis: Long
) : IOException(
    "${feedLabel(feedKey)} feed is temporarily paused after repeated failures. " +
        "Automatic recovery can retry in ${((retryAfterMillis + 999L) / 1_000L).coerceAtLeast(1L)} seconds."
) {
    companion object {
        private fun feedLabel(key: String): String = when {
            key == "spot" -> "Gold spot"
            key == "calendar" -> "Economic calendar"
            key.startsWith("candles:") -> "${key.removePrefix("candles:")} candle"
            else -> "Market data"
        }
    }
}
