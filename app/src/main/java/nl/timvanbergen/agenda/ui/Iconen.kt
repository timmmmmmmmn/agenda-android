package nl.timvanbergen.agenda.ui

private fun rond(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0z"
private fun vak(x: Float, y: Float, w: Float, h: Float, r: Float) =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

/** Lijn-iconen (24×24) als SVG-paden; ook het glazen menu kan hiermee overweg. */
object Iconen {
    private val kalender = vak(3f, 5f, 18f, 16f, 3f) + "M3 10h18M8 3v4M16 3v4"
    val day = kalender + vak(10f, 13.5f, 4f, 4f, 1f)
    val week = kalender + "M9.5 10v11M14.5 10v11"
    val month = kalender + "M3 15.5h18M9 10v11M15 10v11"
    val list = "M9 6h11M9 12h11M9 18h11" + rond(4.5f, 6f, 1.2f) + rond(4.5f, 12f, 1.2f) + rond(4.5f, 18f, 1.2f)
    val search = rond(11f, 11f, 7f) + "M20 20l-3.5-3.5"
    val more = rond(5.5f, 12f, 1.6f) + rond(12f, 12f, 1.6f) + rond(18.5f, 12f, 1.6f)
    const val plus = "M12 5v14M5 12h14"
    const val left = "M15 18l-6-6 6-6"
    const val right = "M9 18l6-6-6-6"
    const val up = "M6 15l6-6 6 6"
    const val down = "M6 9l6 6 6-6"
    const val close = "M6 6l12 12M18 6L6 18"
    const val check = "M20 6L9 17l-5-5"
    const val repeat = "M17 2l4 4-4 4M3 11V9a3 3 0 0 1 3-3h15M7 22l-4-4 4-4M21 13v2a3 3 0 0 1-3 3H3"
    val eye = "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z" + rond(12f, 12f, 3f)
    const val download = "M12 3v12M7 10l5 5 5-5M4 21h16"
    const val upload = "M12 15V3M7 8l5-5 5 5M4 21h16"
    const val link = "M10 14a4 4 0 0 0 5.7 0l3.6-3.6a4 4 0 0 0-5.7-5.7L12 6.3M14 10a4 4 0 0 0-5.7 0l-3.6 3.6a4 4 0 0 0 5.7 5.7L12 17.7"
    const val hourglass = "M6 2h12M6 22h12M7 2v4a5 5 0 0 0 5 5 5 5 0 0 0 5-5V2M7 22v-4a5 5 0 0 1 5-5 5 5 0 0 1 5 5v4"
}
