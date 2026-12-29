package app.cliptiffin.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.watch.PendingFinish
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The settings file. A damaged file is replaced by an empty one, so every value is its default. */
fun settingsStore(context: Context, scope: CoroutineScope): DataStore<Preferences> = PreferenceDataStoreFactory.create(
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    scope = scope,
) { context.preferencesDataStoreFile("settings") }          // files/datastore/settings.preferences_pb

private const val KEEP_SEARCHES = 5

private val qualityYouTube = stringPreferencesKey("qualityYouTube")
private val qualityFacebook = stringPreferencesKey("qualityFacebook")
private val wifiOnly = booleanPreferencesKey("wifiOnly")
private val showInGallery = booleanPreferencesKey("showInGallery")
private val theme = stringPreferencesKey("theme")
private val transcriptLanguage = stringPreferencesKey("transcriptLanguage")
private val consentedService = stringPreferencesKey("consentedService")
private val serviceSetupStarted = booleanPreferencesKey("serviceSetupStarted")
private val cleanupRule = stringPreferencesKey("cleanupRule")
private val cleanupEnabledAt = longPreferencesKey("cleanupEnabledAt")
private val cleanupLastRunAt = longPreferencesKey("cleanupLastRunAt")
private val cleanupOffered = booleanPreferencesKey("cleanupOffered")
private val engineAutoUpdate = booleanPreferencesKey("engineAutoUpdate")
private val engineCheckedAt = longPreferencesKey("engineCheckedAt")
private val engineCheckOk = booleanPreferencesKey("engineCheckOk")
private val pendingFinishClipId = longPreferencesKey("pendingFinishClipId")
private val openedOutsideAt = longPreferencesKey("openedOutsideAt")
private val firstRunDone = booleanPreferencesKey("firstRunDone")
private val firstSaveDone = booleanPreferencesKey("firstSaveDone")
private val slotHintDone = booleanPreferencesKey("slotHintDone")
private val notificationsAsked = booleanPreferencesKey("notificationsAsked")
private val notificationHintClosed = booleanPreferencesKey("notificationHintClosed")
private val recentSearches = stringPreferencesKey("recentSearches")

private val json = Json
private val searchesSerializer = ListSerializer(String.serializer())

/** An unknown name gives the default; a missing key gives the default too. */
private inline fun <reified E : Enum<E>> Preferences.enumOr(key: androidx.datastore.preferences.core.Preferences.Key<String>, default: E): E =
    this[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

private inline fun <reified E : Enum<E>> Preferences.enumOrNull(key: androidx.datastore.preferences.core.Preferences.Key<String>): E? =
    this[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } }

private fun read(p: Preferences): Settings {
    val clipId = p[pendingFinishClipId]
    val opened = p[openedOutsideAt]
    val searches = p[recentSearches]?.let { runCatching { json.decodeFromString(searchesSerializer, it) }.getOrNull() }
    return Settings(
        qualityYouTube = p.enumOrNull<VideoQuality>(qualityYouTube),
        qualityFacebook = p.enumOrNull<VideoQuality>(qualityFacebook),
        wifiOnly = p[wifiOnly] ?: true,
        showInGallery = p[showInGallery] ?: true,
        theme = p.enumOr(theme, ThemeChoice.SYSTEM),
        transcriptLanguage = p[transcriptLanguage],
        consentedService = p.enumOr(consentedService, ServiceId.NONE),
        serviceSetupStarted = p[serviceSetupStarted] ?: false,
        cleanupRule = p.enumOr(cleanupRule, CleanupRule.OFF),
        cleanupEnabledAt = p[cleanupEnabledAt] ?: 0,
        cleanupLastRunAt = p[cleanupLastRunAt] ?: 0,
        cleanupOffered = p[cleanupOffered] ?: false,
        engineAutoUpdate = p[engineAutoUpdate] ?: true,
        engineCheckedAt = p[engineCheckedAt] ?: 0,
        engineCheckOk = p[engineCheckOk] ?: true,
        pendingFinish = if (clipId != null && opened != null) PendingFinish(clipId, opened) else null,
        firstRunDone = p[firstRunDone] ?: false,
        firstSaveDone = p[firstSaveDone] ?: false,
        slotHintDone = p[slotHintDone] ?: false,
        notificationsAsked = p[notificationsAsked] ?: false,
        notificationHintClosed = p[notificationHintClosed] ?: false,
        recentSearches = searches?.take(KEEP_SEARCHES) ?: emptyList(),
    )
}

/** Writes every key; a null value removes its key. */
private fun write(p: MutablePreferences, s: Settings) {
    fun <T> put(key: Preferences.Key<T>, value: T?) = if (value == null) p.remove(key) else p[key] = value

    put(qualityYouTube, s.qualityYouTube?.name)
    put(qualityFacebook, s.qualityFacebook?.name)
    put(wifiOnly, s.wifiOnly)
    put(showInGallery, s.showInGallery)
    put(theme, s.theme.name)
    put(transcriptLanguage, s.transcriptLanguage)
    put(consentedService, s.consentedService.name)
    put(serviceSetupStarted, s.serviceSetupStarted)
    put(cleanupRule, s.cleanupRule.name)
    put(cleanupEnabledAt, s.cleanupEnabledAt)
    put(cleanupLastRunAt, s.cleanupLastRunAt)
    put(cleanupOffered, s.cleanupOffered)
    put(engineAutoUpdate, s.engineAutoUpdate)
    put(engineCheckedAt, s.engineCheckedAt)
    put(engineCheckOk, s.engineCheckOk)
    put(pendingFinishClipId, s.pendingFinish?.clipId)
    put(openedOutsideAt, s.pendingFinish?.openedAt)
    put(firstRunDone, s.firstRunDone)
    put(firstSaveDone, s.firstSaveDone)
    put(slotHintDone, s.slotHintDone)
    put(notificationsAsked, s.notificationsAsked)
    put(notificationHintClosed, s.notificationHintClosed)
    put(recentSearches, json.encodeToString(searchesSerializer, s.recentSearches.take(KEEP_SEARCHES)))
}

class SettingsRepository(private val store: DataStore<Preferences>) {
    val settings: Flow<Settings> = store.data.map(::read).distinctUntilChanged()

    /** One edit step, so two updates at once both count. */
    suspend fun update(change: (Settings) -> Settings) {
        store.edit { write(it, change(read(it))) }
    }
}
