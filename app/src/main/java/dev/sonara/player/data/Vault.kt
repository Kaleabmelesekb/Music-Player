package dev.sonara.player.data

import java.security.MessageDigest
import java.util.UUID

/**
 * What is hidden behind the PIN. Hidden songs and videos (one by one, or a whole folder) disappear from every list
 * in the app and show up only in the private vault. The PIN is kept as a salted hash, never as the number itself.
 */
class Vault(private val store: Store) {
    private fun hash(pin: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    fun hasPin(): Boolean = store.getString("vault_hash").isNotEmpty()

    fun setPin(pin: String) {
        val salt = UUID.randomUUID().toString()
        store.putString("vault_salt", salt)
        store.putString("vault_hash", hash(pin, salt))
    }

    fun check(pin: String): Boolean = hasPin() && hash(pin, store.getString("vault_salt")) == store.getString("vault_hash")

    /** Forgotten PIN: the PIN goes and everything hidden becomes visible again. */
    fun reset() {
        store.putString("vault_hash", "")
        store.putString("vault_salt", "")
        songIds = emptySet()
        videoIds = emptySet()
        songFolders = emptySet()
        videoFolders = emptySet()
    }

    var songIds: Set<Long>
        get() = store.getLongList("vault_songs").toSet()
        set(v) = store.putLongList("vault_songs", v.toList())

    var videoIds: Set<Long>
        get() = store.getLongList("vault_videos").toSet()
        set(v) = store.putLongList("vault_videos", v.toList())

    var songFolders: Set<String>
        get() = store.getString("vault_sfold").split('\n').filter { it.isNotEmpty() }.toSet()
        set(v) = store.putString("vault_sfold", v.joinToString("\n"))

    var videoFolders: Set<String>
        get() = store.getString("vault_vfold").split('\n').filter { it.isNotEmpty() }.toSet()
        set(v) = store.putString("vault_vfold", v.joinToString("\n"))
}
