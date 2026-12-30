package dev.dimension.flare.ui.component.status

public object TvVideoDuration {
    public fun previewEnabled(tv: Boolean, autoplayEnabled: Boolean, focused: Boolean): Boolean =
        autoplayEnabled && (!tv || focused)

    public fun format(milliseconds: Int?): String? {
        if (milliseconds == null || milliseconds <= 0) return null
        val seconds = milliseconds / 1000
        val hours = seconds / 3600
        val minutes = (seconds / 60) % 60
        val rest = (seconds % 60).toString().padStart(2, '0')
        return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$rest" else "$minutes:$rest"
    }
}
