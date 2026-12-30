package nl.jordy.iptv.data.auth

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.dataStoreFile
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import nl.jordy.iptv.data.xtream.XtreamCredentials
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Xtream login, encrypted at rest with AES-256-GCM. The Tink keyset is itself wrapped by a key in
 * the Android Keystore, so the credentials file is useless off the device.
 */
@Singleton
class CredentialStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, "iptv_keyset", "iptv_crypto")
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri("android-keystore://iptv_credentials_key")
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    private val store: DataStore<XtreamCredentials?> by lazy {
        DataStoreFactory.create(EncryptedSerializer(XtreamCredentials.serializer(), AAD) { aead }) { context.dataStoreFile("credentials.bin") }
    }

    /** Another login (OpenSubtitles) in its own file, under the same device-bound key. */
    fun <T : Any> store(file: String, serializer: KSerializer<T>, aad: String): DataStore<T?> =
        DataStoreFactory.create(EncryptedSerializer(serializer, aad.toByteArray()) { aead }) { context.dataStoreFile(file) }

    val credentials: Flow<XtreamCredentials?> get() = store.data

    suspend fun current(): XtreamCredentials? = store.data.first()

    suspend fun save(c: XtreamCredentials) {
        store.updateData { c }
    }

    /** A login taken over from BUIS, locked with this app's own key: the contents for its file. */
    fun seal(json: String, aad: String): ByteArray = aead.encrypt(json.toByteArray(), aad.toByteArray())

    suspend fun clear() {
        store.updateData { null }
    }

    private class EncryptedSerializer<T : Any>(
        private val serializer: KSerializer<T>,
        private val aad: ByteArray,
        private val aead: () -> Aead,
    ) : Serializer<T?> {
        override val defaultValue: T? = null

        override suspend fun readFrom(input: InputStream): T? {
            val bytes = input.readBytes()
            if (bytes.isEmpty()) return null
            return try {
                Json.decodeFromString(serializer, String(aead().decrypt(bytes, aad), Charsets.UTF_8))
            } catch (e: GeneralSecurityException) {
                throw CorruptionException("Cannot decrypt credentials", e)
            }
        }

        override suspend fun writeTo(t: T?, output: OutputStream) {
            if (t == null) return
            output.write(aead().encrypt(Json.encodeToString(serializer, t).toByteArray(), aad))
        }
    }

    private companion object {
        val AAD = "xtream-credentials".toByteArray()
    }
}
