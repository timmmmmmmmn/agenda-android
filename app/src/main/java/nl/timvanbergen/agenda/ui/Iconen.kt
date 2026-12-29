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
    val clock = rond(12f, 12f, 9f) + "M12 7v5l3.2 2"
    val pin = "M12 21.5s7-6.2 7-11.8a7 7 0 1 0-14 0c0 5.6 7 11.8 7 11.8z" + rond(12f, 9.8f, 2.5f)
    const val bell = "M18 9a6 6 0 1 0-12 0c0 6-2.5 7.5-2.5 7.5h17S18 15 18 9M10 20.5a2.3 2.3 0 0 0 4 0"
    const val lines = "M4 6h16M4 12h16M4 18h10"
    const val pencil = "M4 20l1-4.5L16.2 4.3a2 2 0 0 1 2.8 0l.7.7a2 2 0 0 1 0 2.8L8.5 19z"
    const val trash = "M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13"
    val copy = vak(8.5f, 8.5f, 12f, 12f, 3f) + "M5 15.5a1.8 1.8 0 0 1-1.5-1.8V6A2.5 2.5 0 0 1 6 3.500h7.700a1.8 1.8 0 0 1 1.8 1.500"
    val gear = rond(12f, 12f, 3f) + "M12 2.800v2.700M12 18.500v2.700M21.200 12h-2.700M5.500 12H2.800M18.500 5.500l-1.900 1.900M7.400 16.600l-1.900 1.900M18.500 18.500l-1.900-1.900M7.400 7.400L5.500 5.500"
    val user = rond(12f, 8f, 4f) + "M4.500 20.500c.8-4 3.900-6 7.500-6s6.700 2 7.500 6"
    const val out = "M14 4H6.500A2.500 2.500 0 0 0 4 6.500v11A2.500 2.500 0 0 0 6.500 20H14M10 12h11M17.500 8.500L21 12l-3.500 3.500"
    const val code = "M8.500 7L3.500 12l5 5M15.500 7l5 5-5 5"
    /** Alleen het blad van een kalender; de datum komt er als tekst in te staan. */
    val today = vak(3.500f, 4.500f, 17f, 16f, 4f)
    const val spark = "M12 3l1.900 5.600L19.500 10.500l-5.600 1.900L12 18l-1.900-5.600L4.500 10.500l5.600-1.900z"
}
