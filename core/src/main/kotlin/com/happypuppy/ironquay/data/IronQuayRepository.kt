package com.happypuppy.ironquay.data

import com.happypuppy.ironquay.PreferencesStore
import com.happypuppy.ironquay.sim.HarborMapCatalog
import com.happypuppy.ironquay.sim.IronQuaySaveCodec
import com.happypuppy.ironquay.sim.IronQuaySaveData
import com.happypuppy.ironquay.sim.IronQuaySettings

/**
 * Pure-Kotlin local persistence repository backed by [PreferencesStore] and [IronQuaySaveCodec].
 *
 * Stores best wave/score/victory counts, selected harbor map, and live touch-ergonomics &
 * accessibility settings. Automatically falls back to safe defaults on missing or corrupted data
 * with zero `android.*` or `com.badlogic.gdx.*` imports.
 */
class IronQuayRepository(
    private val store: PreferencesStore,
    private val saveKey: String = SAVE_KEY,
) {
    fun load(): IronQuaySaveData {
        val raw = runCatching { store.getString(saveKey, "") }.getOrDefault("")
        return if (raw.isBlank()) {
            IronQuaySaveData()
        } else {
            runCatching { IronQuaySaveCodec.decode(raw) }.getOrDefault(IronQuaySaveData())
        }
    }

    fun save(data: IronQuaySaveData) {
        val encoded = IronQuaySaveCodec.encode(data)
        store.putString(saveKey, encoded)
        store.flush()
    }

    fun updateSettings(transform: (IronQuaySettings) -> IronQuaySettings): IronQuaySaveData {
        val current = load()
        val updated = current.copy(settings = transform(current.settings))
        save(updated)
        return updated
    }

    fun setSelectedMap(mapIndex: Int): IronQuaySaveData {
        val current = load()
        val clamped = mapIndex.coerceIn(0, (HarborMapCatalog.MAP_COUNT - 1).coerceAtLeast(0))
        val updated = current.copy(selectedMapIndex = clamped)
        save(updated)
        return updated
    }

    fun recordRunResult(
        waveReached: Int,
        score: Int,
        victory: Boolean,
    ): IronQuaySaveData {
        val current = load()
        val safeWave = waveReached.coerceAtLeast(1)
        val safeScore = score.coerceAtLeast(0)
        val updated = current.copy(
            bestWave = maxOf(current.bestWave, safeWave),
            bestScore = maxOf(current.bestScore, safeScore),
            victories = current.victories + if (victory) 1 else 0,
            runsPlayed = current.runsPlayed + 1,
        )
        save(updated)
        return updated
    }

    /**
     * Resets best scores/waves while preserving user touch, audio, and accessibility settings.
     */
    fun resetProgress(): IronQuaySaveData {
        val current = load()
        val updated = IronQuaySaveData(
            selectedMapIndex = current.selectedMapIndex,
            settings = current.settings,
        )
        save(updated)
        return updated
    }

    companion object {
        const val SAVE_KEY = "iron_quay_save_v1"
    }
}
