package com.example.data.model

enum class ArtworkDisplayMode {
    SONG,
    CANVAS,
    VIDEO,
}

enum class CanvasSource(val label: String) {
    APPLE_MUSIC("Apple Music"),
}

data class CanvasMedia(
    val source: CanvasSource,
    val videoUrl: String,
    val isHls: Boolean,
)

data class TrackCanvasResult(
    val trackKey: String,
    val appleMusic: CanvasMedia? = null,
) {
    val availableSources: List<CanvasMedia>
        get() = listOfNotNull(appleMusic)

    val hasAny: Boolean
        get() = appleMusic != null
}
