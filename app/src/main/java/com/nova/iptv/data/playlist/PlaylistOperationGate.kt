package com.nova.iptv.data.playlist

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared coordination gate for playlist operations.
 *
 * Ensures that:
 * 1. Refresh admission and deletion reservation are atomic, preventing a new refresh
 *    from registering between cancellation and deletion.
 * 2. An in-flight refresh is cancelled and joined before deletion proceeds.
 * 3. Persistence via [saveImported] cannot interleave with or resurrect a deleted playlist.
 * 4. Locks are acquired per-playlist so other playlist IDs remain completely unaffected.
 * 5. Lock entries are reference-counted and cleaned up when idle, avoiding unbounded memory leaks.
 */
@Singleton
class PlaylistOperationGate @Inject constructor() {

    private class LockHolder(val mutex: Mutex, var refCount: Int = 0)

    private val lockMap = mutableMapOf<String, LockHolder>()
    private val gateLock = Any()
    /** Active deletion reservations, reference-counted because importer and repository both reserve. */
    private val deletionReservations = mutableMapOf<String, Int>()

    fun isDeleting(playlistId: String): Boolean = synchronized(gateLock) {
        deletionReservations.containsKey(playlistId)
    }

    fun markDeleting(playlistId: String) {
        synchronized(gateLock) {
            deletionReservations[playlistId] = (deletionReservations[playlistId] ?: 0) + 1
        }
    }

    fun clearDeleting(playlistId: String) {
        synchronized(gateLock) {
            val reservations = deletionReservations[playlistId] ?: return
            if (reservations <= 1) deletionReservations.remove(playlistId)
            else deletionReservations[playlistId] = reservations - 1
        }
    }

    fun canStartRefresh(playlistId: String): Boolean = synchronized(gateLock) {
        !isDeleting(playlistId)
    }

    /**
     * Atomically checks whether a refresh can start and executes the registration [block].
     * If the playlist is currently deleting, [block] is NOT invoked and this returns null.
     */
    fun <T> tryRegisterRefresh(playlistId: String, block: () -> T): T? {
        synchronized(gateLock) {
            if (isDeleting(playlistId)) return null
            return block()
        }
    }

    /**
     * Atomically marks the playlist as deleting and executes [block] to extract/remove
     * any in-flight refresh run. This guarantees that no new refresh can be admitted
     * between marking deleting and removing the active job.
     */
    fun <T> reserveDeletion(playlistId: String, block: () -> T): T {
        synchronized(gateLock) {
            deletionReservations[playlistId] = (deletionReservations[playlistId] ?: 0) + 1
            return block()
        }
    }

    private fun acquireLock(playlistId: String): Mutex {
        synchronized(gateLock) {
            val holder = lockMap.getOrPut(playlistId) { LockHolder(Mutex()) }
            holder.refCount++
            return holder.mutex
        }
    }

    private fun releaseLock(playlistId: String) {
        synchronized(gateLock) {
            val holder = lockMap[playlistId]
            if (holder != null) {
                holder.refCount--
                if (holder.refCount <= 0) {
                    lockMap.remove(playlistId)
                }
            }
        }
    }

    /** Visible for testing: reports number of actively tracked lock entries in memory. */
    fun activeLockCount(): Int = synchronized(gateLock) { lockMap.size }

    suspend fun <T> withImportAdmission(playlistId: String, block: suspend () -> T): T {
        if (isDeleting(playlistId)) {
            throw CancellationException("Playlist $playlistId is being deleted")
        }
        val mutex = acquireLock(playlistId)
        try {
            return mutex.withLock {
                if (isDeleting(playlistId)) {
                    throw CancellationException("Playlist $playlistId is being deleted")
                }
                block()
            }
        } finally {
            releaseLock(playlistId)
        }
    }

    suspend fun <T> withDeletionAdmission(playlistId: String, block: suspend () -> T): T {
        markDeleting(playlistId)
        val mutex = acquireLock(playlistId)
        try {
            return mutex.withLock {
                block()
            }
        } finally {
            clearDeleting(playlistId)
            releaseLock(playlistId)
        }
    }
}
