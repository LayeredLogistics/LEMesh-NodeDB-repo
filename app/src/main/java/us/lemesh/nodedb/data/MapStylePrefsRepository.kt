package us.lemesh.nodedb.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import us.lemesh.nodedb.ui.MapBaseLayer
import us.lemesh.nodedb.ui.MapBaseStyle
import java.io.IOException

private val Context.mapStylePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lemesh_map_style_prefs"
)

/**
 * DataStore-backed persistence for the active base map style / layer selection,
 * its quick-flip previous distinct style, and zoom rocker visibility.
 */
class MapStylePrefsRepository(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    constructor(
        context: Context,
        scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    ) : this(
        dataStore = context.applicationContext.mapStylePrefsDataStore,
        scope = scope
    )

    private val _selectedStyle = MutableStateFlow(MapBaseStyle.DARK_TACTICAL)
    val selectedStyle: StateFlow<MapBaseStyle> = _selectedStyle.asStateFlow()

    private val _previousStyle = MutableStateFlow(MapBaseStyle.HYBRID)
    val previousStyle: StateFlow<MapBaseStyle> = _previousStyle.asStateFlow()

    private val _selectedBaseLayer = MutableStateFlow(MapBaseLayer.DARK_MATTER)
    val selectedBaseLayer: StateFlow<MapBaseLayer> = _selectedBaseLayer.asStateFlow()

    private val _showZoomButtons = MutableStateFlow(true)
    val showZoomButtons: StateFlow<Boolean> = _showZoomButtons.asStateFlow()

    val selectedBaseLayerFlow: Flow<MapBaseLayer> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.resolveBaseLayer() }

    val selectedStyleFlow: Flow<MapBaseStyle> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            prefs[KEY_SELECTED_MAP_STYLE]
                ?.let { raw -> runCatching { MapBaseStyle.valueOf(raw) }.getOrNull() }
                ?: MapBaseStyle.fromBaseLayer(prefs.resolveBaseLayer())
        }

    val previousStyleFlow: Flow<MapBaseStyle> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val current = prefs[KEY_SELECTED_MAP_STYLE]
                ?.let { raw -> runCatching { MapBaseStyle.valueOf(raw) }.getOrNull() }
                ?: MapBaseStyle.fromBaseLayer(prefs.resolveBaseLayer())
            val rawPrev = prefs[KEY_PREVIOUS_MAP_STYLE]
                ?.let { raw -> runCatching { MapBaseStyle.valueOf(raw) }.getOrNull() }
            resolveDistinctFallback(current = current, candidate = rawPrev)
        }

    val showZoomButtonsFlow: Flow<Boolean> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs[KEY_SHOW_ZOOM_BUTTONS] ?: true }

    init {
        scope.launch {
            selectedBaseLayerFlow.collect { layer ->
                _selectedBaseLayer.value = layer
                val nextStyle = MapBaseStyle.fromBaseLayer(layer)
                _selectedStyle.value = nextStyle
                if (_previousStyle.value == nextStyle) {
                    _previousStyle.value = defaultFallbackFor(nextStyle)
                }
            }
        }
        scope.launch {
            previousStyleFlow.collect { prev ->
                _previousStyle.value = prev
            }
        }
        scope.launch {
            showZoomButtonsFlow.collect { show ->
                _showZoomButtons.value = show
            }
        }
    }

    suspend fun readInitialBaseLayer(): MapBaseLayer {
        return runCatching { selectedBaseLayerFlow.first() }.getOrDefault(MapBaseLayer.DARK_MATTER)
    }

    suspend fun saveMapStyle(style: MapBaseStyle) {
        val current = _selectedStyle.value
        val nextPrevious = if (current != style) current else resolveDistinctFallback(style, _previousStyle.value)
        val layer = style.toBaseLayer()
        _previousStyle.value = nextPrevious
        _selectedStyle.value = style
        _selectedBaseLayer.value = layer
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_MAP_STYLE] = style.name
            prefs[KEY_SELECTED_BASE_LAYER] = layer.name
            prefs[KEY_PREVIOUS_MAP_STYLE] = nextPrevious.name
        }
    }

    suspend fun saveBaseLayer(layer: MapBaseLayer) {
        val style = MapBaseStyle.fromBaseLayer(layer)
        val current = _selectedStyle.value
        val nextPrevious = if (current != style) current else resolveDistinctFallback(style, _previousStyle.value)
        _previousStyle.value = nextPrevious
        _selectedBaseLayer.value = layer
        _selectedStyle.value = style
        dataStore.edit { prefs ->
            prefs[KEY_SELECTED_BASE_LAYER] = layer.name
            prefs[KEY_SELECTED_MAP_STYLE] = style.name
            prefs[KEY_PREVIOUS_MAP_STYLE] = nextPrevious.name
        }
    }

    fun setMapStyle(style: MapBaseStyle) {
        val current = _selectedStyle.value
        if (current != style) {
            _previousStyle.value = current
        } else if (_previousStyle.value == style) {
            _previousStyle.value = defaultFallbackFor(style)
        }
        _selectedStyle.value = style
        _selectedBaseLayer.value = style.toBaseLayer()
        scope.launch { saveMapStyle(style) }
    }

    fun setBaseLayer(layer: MapBaseLayer) {
        val style = MapBaseStyle.fromBaseLayer(layer)
        val current = _selectedStyle.value
        if (current != style) {
            _previousStyle.value = current
        } else if (_previousStyle.value == style) {
            _previousStyle.value = defaultFallbackFor(style)
        }
        _selectedBaseLayer.value = layer
        _selectedStyle.value = style
        scope.launch { saveBaseLayer(layer) }
    }

    suspend fun saveShowZoomButtons(enabled: Boolean) {
        _showZoomButtons.value = enabled
        dataStore.edit { prefs ->
            prefs[KEY_SHOW_ZOOM_BUTTONS] = enabled
        }
    }

    fun setShowZoomButtons(enabled: Boolean) {
        _showZoomButtons.value = enabled
        scope.launch { saveShowZoomButtons(enabled) }
    }

    fun flipToPreviousStyle(): MapBaseStyle {
        val current = _selectedStyle.value
        val target = resolveDistinctFallback(current = current, candidate = _previousStyle.value)
        setMapStyle(target)
        return target
    }

    private fun Preferences.resolveBaseLayer(): MapBaseLayer {
        val rawLayer = this[KEY_SELECTED_BASE_LAYER]
        val parsedLayer = rawLayer?.let { name ->
            runCatching { MapBaseLayer.valueOf(name) }.getOrNull()
        }
        if (parsedLayer != null) return parsedLayer

        val rawStyle = this[KEY_SELECTED_MAP_STYLE]
        val parsedStyle = rawStyle?.let { name ->
            runCatching { MapBaseStyle.valueOf(name) }.getOrNull()
        }
        return parsedStyle?.toBaseLayer() ?: MapBaseLayer.DARK_MATTER
    }

    companion object {
        private val KEY_SELECTED_MAP_STYLE = stringPreferencesKey("selected_map_style")
        private val KEY_SELECTED_BASE_LAYER = stringPreferencesKey("selected_base_layer")
        private val KEY_PREVIOUS_MAP_STYLE = stringPreferencesKey("previous_map_style")
        private val KEY_SHOW_ZOOM_BUTTONS = booleanPreferencesKey("show_zoom_buttons")

        internal fun defaultFallbackFor(current: MapBaseStyle): MapBaseStyle =
            if (current == MapBaseStyle.DARK_TACTICAL) MapBaseStyle.HYBRID else MapBaseStyle.DARK_TACTICAL

        internal fun resolveDistinctFallback(current: MapBaseStyle, candidate: MapBaseStyle?): MapBaseStyle =
            candidate?.takeIf { it != current } ?: defaultFallbackFor(current)
    }
}
