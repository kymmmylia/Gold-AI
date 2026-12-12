package com.goldai.mobile

import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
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
            throw IOException("Interrupted while waiting for a shared market-data request.", error)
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
