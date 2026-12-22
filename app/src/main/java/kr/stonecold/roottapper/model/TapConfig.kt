package kr.stonecold.roottapper.model

enum class TapperStatus(val label: String) {
    IDLE("대기 중"), RUNNING("실행 중"), PAUSED("일시 중지"),
}

data class TapPoint(val x: Int, val y: Int)

data class TapConfig(
    val count: Int = 3,
    val intervalMs: Long = 100L,
    val points: List<TapPoint> = defaultPoints(),
) {
    companion object {
        const val MAX_POINTS = 100
        fun defaultPoints(): List<TapPoint> = listOf(
            TapPoint(300, 800), TapPoint(540, 800), TapPoint(780, 800),
            TapPoint(300, 1200), TapPoint(540, 1200), TapPoint(780, 1200),
        )
        fun defaultPoint(index: Int): TapPoint = defaultPoints().getOrElse(index) { TapPoint(0, 0) }
    }
}
