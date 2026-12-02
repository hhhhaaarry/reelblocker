package io.github.hhhhaaarry.reelblocker.settings

import org.json.JSONObject

/** Nivel de bloqueo de las Stories ajenas (R10, decisión de Harry en spec §9). */
enum class StoriesLevel {
    /** Carrusel oculto salvo «Tu historia» y sin pasar de un perfil a otro (R1 + R3). */
    HIDDEN,

    /** Carrusel visible; al acabar o al pasar de perfil vuelve a la pantalla de origen (R3). */
    NO_JUMP,

    /** Sin restricciones. */
    FREE,
}

/** Perfiles del primer arranque y de los ajustes (R15). */
enum class Profile { STRICT, BALANCED, CUSTOM }

/**
 * Qué bloquea ReelBlocker. Se guarda en el móvil (SettingsRepository) y se traduce a la
 * configuración de rules.js (shared/config.schema.json) con [toRulesConfig].
 */
data class BlockSettings(
    val enabled: Boolean = true,
    val stories: StoriesLevel = StoriesLevel.HIDDEN,
    /** R4a: pestaña y sección Reels. */
    val reelsTab: Boolean = true,
    /** R4b: pasar a Reels de otras cuentas (también desde mensajes). */
    val reelsChain: Boolean = true,
    /** R5: anuncios y publicaciones sugeridas en el feed. */
    val suggestions: Boolean = true,
    /** R6: cuadrícula de Explorar. */
    val exploreGrid: Boolean = true,
) {
    /** El perfil no se guarda: se deduce de los ajustes, así nunca se contradicen. */
    val profile: Profile
        get() = when (copy(enabled = true)) {
            STRICT -> Profile.STRICT
            BALANCED -> Profile.BALANCED
            else -> Profile.CUSTOM
        }

    fun toRulesConfig(diagnostic: Boolean): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put(
            "rules",
            JSONObject()
                .put("R1", stories == StoriesLevel.HIDDEN)
                .put("R3", stories != StoriesLevel.FREE)
                .put("R4a", reelsTab)
                .put("R4b", reelsChain)
                .put("R5", suggestions)
                .put("R6", exploreGrid),
        )
        .put("diagnostic", diagnostic)

    companion object {
        /** Estricto: todas las reglas (R15). Es también el valor por defecto (C5). */
        val STRICT = BlockSettings()

        /** Equilibrado: carrusel visible pero sin pasar de un perfil a otro (spec §9). */
        val BALANCED = BlockSettings(stories = StoriesLevel.NO_JUMP)

        fun forProfile(profile: Profile, current: BlockSettings): BlockSettings = when (profile) {
            Profile.STRICT -> STRICT.copy(enabled = current.enabled)
            Profile.BALANCED -> BALANCED.copy(enabled = current.enabled)
            Profile.CUSTOM -> current
        }
    }
}
