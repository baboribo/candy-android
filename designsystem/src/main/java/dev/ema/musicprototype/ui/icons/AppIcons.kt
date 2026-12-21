package dev.ema.musicprototype.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Lucide icons the app draws (lucide-static 0.544.0). 24dp, 2px stroke, round caps and joins.
 * Strokes and fills are black so [androidx.compose.material3.Icon] tints them with LocalContentColor.
 */
object AppIcons {
    // Lucide timer.svg, 0.544.0: the two lines and the original circle.
    val Timer: ImageVector = icon(
        "Timer",
        "M10 2H14" to false,
        "M12 14l3 -3" to false,
        "M4 14A8 8 0 1 1 20 14A8 8 0 1 1 4 14Z" to false,
    )

    val Home: ImageVector = icon(
        "Home",
        "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8" to false,
        "M3 10a2 2 0 0 1 .709-1.528l7-6a2 2 0 0 1 2.582 0l7 6A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z" to false,
    )

    val Search: ImageVector = icon(
        "Search",
        "m21 21-4.34-4.34" to false,
        "M3 11A8 8 0 1 1 19 11A8 8 0 1 1 3 11Z" to false,
    )

    val Library: ImageVector = icon(
        "Library",
        "m16 6 4 14" to false,
        "M12 6v14" to false,
        "M8 8v12" to false,
        "M4 4v16" to false,
    )

    val Play: ImageVector = icon(
        "Play",
        "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z" to false,
    )

    /** Filled triangle for the 72dp play button. */
    val PlayFilled: ImageVector = icon(
        "PlayFilled",
        "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z" to true,
    )

    val Pause: ImageVector = icon(
        "Pause",
        "M15 3H18A1 1 0 0 1 19 4V20A1 1 0 0 1 18 21H15A1 1 0 0 1 14 20V4A1 1 0 0 1 15 3Z" to false,
        "M6 3H9A1 1 0 0 1 10 4V20A1 1 0 0 1 9 21H6A1 1 0 0 1 5 20V4A1 1 0 0 1 6 3Z" to false,
    )

    /** Filled bars for the 72dp play button. */
    val PauseFilled: ImageVector = icon(
        "PauseFilled",
        "M15 3H18A1 1 0 0 1 19 4V20A1 1 0 0 1 18 21H15A1 1 0 0 1 14 20V4A1 1 0 0 1 15 3Z" to true,
        "M6 3H9A1 1 0 0 1 10 4V20A1 1 0 0 1 9 21H6A1 1 0 0 1 5 20V4A1 1 0 0 1 6 3Z" to true,
    )

    val SkipBack: ImageVector = icon(
        "SkipBack",
        "M17.971 4.285A2 2 0 0 1 21 6v12a2 2 0 0 1-3.029 1.715l-9.997-5.998a2 2 0 0 1-.003-3.432z" to false,
        "M3 20V4" to false,
    )

    /** Closed shape filled. Full-player previous only. */
    val SkipBackFilled: ImageVector = icon(
        "SkipBackFilled",
        "M17.971 4.285A2 2 0 0 1 21 6v12a2 2 0 0 1-3.029 1.715l-9.997-5.998a2 2 0 0 1-.003-3.432z" to true,
        "M3 20V4" to false,
    )

    val SkipForward: ImageVector = icon(
        "SkipForward",
        "M21 4v16" to false,
        "M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z" to false,
    )

    /** Closed shape filled. Full-player next only. */
    val SkipForwardFilled: ImageVector = icon(
        "SkipForwardFilled",
        "M21 4v16" to false,
        "M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z" to true,
    )

    val Shuffle: ImageVector = icon(
        "Shuffle",
        "m18 14 4 4-4 4" to false,
        "m18 2 4 4-4 4" to false,
        "M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22" to false,
        "M2 6h1.972a4 4 0 0 1 3.6 2.2" to false,
        "M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45" to false,
    )

    val Repeat: ImageVector = icon(
        "Repeat",
        "m17 2 4 4-4 4" to false,
        "M3 11v-1a4 4 0 0 1 4-4h14" to false,
        "m7 22-4-4 4-4" to false,
        "M21 13v1a4 4 0 0 1-4 4H3" to false,
    )

    val Repeat1: ImageVector = icon(
        "Repeat1",
        "m17 2 4 4-4 4" to false,
        "M3 11v-1a4 4 0 0 1 4-4h14" to false,
        "m7 22-4-4 4-4" to false,
        "M21 13v1a4 4 0 0 1-4 4H3" to false,
        "M11 10h1v4" to false,
    )

    // Exact Lucide list-video source blob 4a5fa8e5dd54ae16941dc3f734362354f3dcf69f.
    val ListVideo: ImageVector = icon(
        "ListVideo",
        "M21 5H3" to false,
        "M10 12H3" to false,
        "M10 19H3" to false,
        "M15 12.003a1 1 0 0 1 1.517-.859l4.997 2.997a1 1 0 0 1 0 1.718l-4.997 2.997a1 1 0 0 1-1.517-.86z" to false,
    )

    val ListMusic: ImageVector = icon(
        "ListMusic",
        "M16 5H3" to false,
        "M11 12H3" to false,
        "M11 19H3" to false,
        "M21 16V5" to false,
        "M15 16A3 3 0 1 1 21 16A3 3 0 1 1 15 16Z" to false,
    )

    // Exact Lucide source blob bcc0caa8bc2fa8079eeb33108866bdda3e31e985 (Figma menu revision).
    val ListStart: ImageVector = icon(
        "ListStart",
        "M3 5h6" to false,
        "M3 12h13" to false,
        "M3 19h13" to false,
        "m16 8-3-3 3-3" to false,
        "M21 19V7a2 2 0 0 0-2-2h-6" to false,
    )

    // Exact Lucide source blob 35f58145124d37913c08eac16cded9ef0553d345 (Figma menu revision).
    val ListEnd: ImageVector = icon(
        "ListEnd",
        "M16 5H3" to false,
        "M16 12H3" to false,
        "M9 19H3" to false,
        "m16 16-3 3 3 3" to false,
        "M21 5v12a2 2 0 0 1-2 2h-6" to false,
    )

    // Exact Lucide source blob 9165e1ceb23d3bcef3ce58678446f93034d47035 (Figma menu revision).
    val Share: ImageVector = icon(
        "Share",
        "M12 2v13" to false,
        "m16 6-4-4-4 4" to false,
        "M4 12v8a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-8" to false,
    )

    // Exact Lucide source blob 60fa609a596063094aa7e34eacb16d51613f2b68 (Figma menu revision).
    val UsersRound: ImageVector = icon(
        "UsersRound",
        "M18 21a8 8 0 0 0-16 0" to false,
        "M5 8a5 5 0 1 1 10 0a5 5 0 1 1 -10 0Z" to false,
        "M22 20c0-3.37-2-6.5-4-8a5 5 0 0 0-.45-8.3" to false,
    )

    // Exact Lucide source blob 208a2ea8a52816dcb3120b74f97db48411392346 (Figma menu revision).
    val SquareBookmark: ImageVector = icon(
        "SquareBookmark",
        "M11 3v7.751a.25.25 0 00.407.195l2.28-1.834a.5.5 0 01.627 0l2.28 1.834a.25.25 0 00.406-.195V3" to false,
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z" to false,
    )

    val MoreVertical: ImageVector = icon(
        "MoreVertical",
        "M11 12A1 1 0 1 1 13 12A1 1 0 1 1 11 12Z" to false,
        "M11 5A1 1 0 1 1 13 5A1 1 0 1 1 11 5Z" to false,
        "M11 19A1 1 0 1 1 13 19A1 1 0 1 1 11 19Z" to false,
    )

    val ChevronDown: ImageVector = icon(
        "ChevronDown",
        "m6 9 6 6 6-6" to false,
    )

    val ChevronLeft: ImageVector = icon(
        "ChevronLeft",
        "m15 18-6-6 6-6" to false,
    )

    val ChevronRight: ImageVector = icon(
        "ChevronRight",
        "m9 18 6-6-6-6" to false,
    )

    val ArrowLeft: ImageVector = icon(
        "ArrowLeft",
        "m12 19-7-7 7-7" to false,
        "M19 12H5" to false,
    )

    val Heart: ImageVector = icon(
        "Heart",
        "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5" to false,
    )

    val HeartFilled: ImageVector = icon(
        "HeartFilled",
        "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5Z" to true,
    )

    val CirclePlus: ImageVector = icon(
        "CirclePlus",
        "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12Z" to false,
        "M8 12h8" to false,
        "M12 8v8" to false,
    )

    val CircleCheck: ImageVector = icon(
        "CircleCheck",
        "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12Z" to false,
        "m9 12 2 2 4-4" to false,
    )

    val Download: ImageVector = icon(
        "Download",
        "M12 15V3" to false,
        "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" to false,
        "m7 10 5 5 5-5" to false,
    )

    val Settings: ImageVector = icon(
        "Settings",
        "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915" to false,
        "M9 12A3 3 0 1 1 15 12A3 3 0 1 1 9 12Z" to false,
    )

    val Music: ImageVector = icon(
        "Music",
        "M4 18A4 4 0 1 1 12 18A4 4 0 1 1 4 18Z" to false,
        "M12 18V2l7 4" to false,
    )

    val X: ImageVector = icon(
        "X",
        "M18 6 6 18" to false,
        "m6 6 12 12" to false,
    )

    // Lucide grip-vertical: six circles.
    val GripVertical: ImageVector = icon(
        "GripVertical",
        "M8 5a1 1 0 1 0 2 0a1 1 0 1 0-2 0" to false,
        "M8 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0" to false,
        "M8 19a1 1 0 1 0 2 0a1 1 0 1 0-2 0" to false,
        "M14 5a1 1 0 1 0 2 0a1 1 0 1 0-2 0" to false,
        "M14 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0" to false,
        "M14 19a1 1 0 1 0 2 0a1 1 0 1 0-2 0" to false,
    )

    val SearchX: ImageVector = icon(
        "SearchX",
        "m13.5 8.5-5 5" to false,
        "m8.5 8.5 5 5" to false,
        "M3 11A8 8 0 1 1 19 11A8 8 0 1 1 3 11Z" to false,
        "m21 21-4.3-4.3" to false,
    )

    // Official Lucide 0.544.0 copy.svg (rect converted to an equivalent path) and check.svg.
    val Copy: ImageVector = icon(
        "Copy",
        "M10 8H20A2 2 0 0 1 22 10V20A2 2 0 0 1 20 22H10A2 2 0 0 1 8 20V10A2 2 0 0 1 10 8Z" to false,
        "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2" to false,
    )

    val Check: ImageVector = icon("Check", "M20 6 9 17l-5-5" to false)

    val Info: ImageVector = icon(
        "Info",
        "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12Z" to false,
        "M12 16v-4" to false,
        "M12 8h.01" to false,
    )

    val Pin: ImageVector = icon(
        "Pin",
        "M12 17v5" to false,
        "M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7a1 1 0 0 1 1-1 2 2 0 0 0 0-4H8a2 2 0 0 0 0 4 1 1 0 0 1 1 1z" to false,
    )

    val AudioLines: ImageVector = icon(
        "AudioLines",
        "M2 10v3" to false,
        "M6 6v11" to false,
        "M10 3v18" to false,
        "M14 8v7" to false,
        "M18 5v13" to false,
        "M22 10v3" to false,
    )

    val Disc: ImageVector = icon(
        "Disc",
        "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12Z" to false,
        "M10 12A2 2 0 1 1 14 12A2 2 0 1 1 10 12Z" to false,
    )

    val User: ImageVector = icon(
        "User",
        "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2" to false,
        "M8 7A4 4 0 1 1 16 7A4 4 0 1 1 8 7Z" to false,
    )

    val UserX: ImageVector = icon(
        "UserX",
        "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" to false,
        "M5 7A4 4 0 1 1 13 7A4 4 0 1 1 5 7Z" to false,
        "M17 8L22 13" to false,
        "M22 8L17 13" to false,
    )

    val LogIn: ImageVector = icon(
        "LogIn",
        "m10 17 5-5-5-5" to false,
        "M15 12H3" to false,
        "M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4" to false,
    )

    val LogOut: ImageVector = icon(
        "LogOut",
        "m16 17 5-5-5-5" to false,
        "M21 12H9" to false,
        "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" to false,
    )

    val CircleUser: ImageVector = icon(
        "CircleUser",
        "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12Z" to false,
        "M9 10A3 3 0 1 1 15 10A3 3 0 1 1 9 10Z" to false,
        "M7 20.662V19a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v1.662" to false,
    )

    val SquareUser: ImageVector = icon(
        "SquareUser",
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z" to false,
        "M9 10A3 3 0 1 1 15 10A3 3 0 1 1 9 10Z" to false,
        "M7 21v-2a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v2" to false,
    )

    val Code: ImageVector = icon(
        "Code",
        "m16 18 6-6-6-6" to false,
        "m8 6-6 6 6 6" to false,
    )

    val Braces: ImageVector = icon(
        "Braces",
        "M8 3H7a2 2 0 0 0-2 2v5a2 2 0 0 1-2 2 2 2 0 0 1 2 2v5c0 1.1.9 2 2 2h1" to false,
        "M16 21h1a2 2 0 0 0 2-2v-5c0-1.1.9-2 2-2a2 2 0 0 1-2-2V5a2 2 0 0 0-2-2h-1" to false,
    )

    val Radio: ImageVector = icon(
        "Radio",
        "M16.247 7.761a6 6 0 0 1 0 8.478" to false,
        "M19.075 4.933a10 10 0 0 1 0 14.134" to false,
        "M4.925 19.067a10 10 0 0 1 0-14.134" to false,
        "M7.753 16.239a6 6 0 0 1 0-8.478" to false,
        "M10 12A2 2 0 1 1 14 12A2 2 0 1 1 10 12Z" to false,
    )

    val Headphones: ImageVector = icon(
        "Headphones",
        "M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3" to false,
    )

    val SquarePlay: ImageVector = icon(
        "SquarePlay",
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z" to false,
        "M9 9.003a1 1 0 0 1 1.517-.859l4.997 2.997a1 1 0 0 1 0 1.718l-4.997 2.997A1 1 0 0 1 9 14.996z" to false,
    )

    val Monitor: ImageVector = icon(
        "Monitor",
        "M4 3H20A2 2 0 0 1 22 5V15A2 2 0 0 1 20 17H4A2 2 0 0 1 2 15V5A2 2 0 0 1 4 3Z" to false,
        "M8 21L16 21" to false,
        "M12 17L12 21" to false,
    )

    val TriangleAlert: ImageVector = icon(
        "TriangleAlert",
        "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3" to false,
        "M12 9v4" to false,
        "M12 17h.01" to false,
    )

    val CircleAlert: ImageVector = icon(
        "CircleAlert",
        "M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12Z" to false,
        "M12 8L12 12" to false,
        "M12 16L12.01 16" to false,
    )

    val RefreshCw: ImageVector = icon(
        "RefreshCw",
        "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8" to false,
        "M21 3v5h-5" to false,
        "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16" to false,
        "M8 16H3v5" to false,
    )

    val Square: ImageVector = icon(
        "Square",
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z" to false,
    )

    val SquareCheck: ImageVector = icon(
        "SquareCheck",
        "M5 3H19A2 2 0 0 1 21 5V19A2 2 0 0 1 19 21H5A2 2 0 0 1 3 19V5A2 2 0 0 1 5 3Z" to false,
        "m9 12 2 2 4-4" to false,
    )

    val Languages: ImageVector = icon(
        "Languages",
        "m5 8 6 6" to false,
        "m4 14 6-6 2-3" to false,
        "M2 5h12" to false,
        "M7 2h1" to false,
        "m22 22-5-10-5 10" to false,
        "M14 18h6" to false,
    )

    /** Custom lyrics glyph: opening quotes over one line. Lucide has no lyrics icon. */
    val Lyrics: ImageVector = icon(
        "Lyrics",
        "M4.5 7.2A1.7 1.7 0 1 1 7.9 7.2A1.7 1.7 0 1 1 4.5 7.2Z" to false,
        "M7.55 8.4 5.5 12.8" to false,
        "M10.9 7.2A1.7 1.7 0 1 1 14.3 7.2A1.7 1.7 0 1 1 10.9 7.2Z" to false,
        "M13.95 8.4 11.9 12.8" to false,
        "M4 17.5h16" to false,
    )

    val OctagonAlert: ImageVector = icon(
        "OctagonAlert",
        "M12 16h.01" to false,
        "M12 8v4" to false,
        "M15.312 2a2 2 0 0 1 1.414.586l4.688 4.688A2 2 0 0 1 22 8.688v6.624a2 2 0 0 1-.586 1.414l-4.688 4.688a2 2 0 0 1-1.414.586H8.688a2 2 0 0 1-1.414-.586l-4.688-4.688A2 2 0 0 1 2 15.312V8.688a2 2 0 0 1 .586-1.414l4.688-4.688A2 2 0 0 1 8.688 2z" to false,
    )

    private fun icon(name: String, vararg paths: Pair<String, Boolean>): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for ((d, fill) in paths) {
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = if (fill) SolidColor(Color.Black) else null,
                stroke = if (fill) null else SolidColor(Color.Black),
                strokeLineWidth = if (fill) 0f else 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
