package us.lemesh.nodedb.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Serial GATT operation queue. Android allows only one outstanding GATT operation
 * per connection; overlapping read/write/descriptor/MTU/RSSI calls fail or drop the link.
 */
internal class BleGattOperationQueue(scope: CoroutineScope) {
    private val channel = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val workerJob: Job = scope.launch {
        for (operation in channel) {
            operation()
        }
    }

    suspend fun <T> execute(block: suspend () -> T): T {
        val result = CompletableDeferred<T>()
        val sendResult = channel.trySend {
            try {
                result.complete(block())
            } catch (t: Throwable) {
                result.completeExceptionally(t)
            }
        }
        if (sendResult.isFailure) {
            throw CancellationException("GATT operation queue is closed")
        }
        return result.await()
    }

    fun close() {
        channel.close()
        workerJob.cancel()
    }
}
