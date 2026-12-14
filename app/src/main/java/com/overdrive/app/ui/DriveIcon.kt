package com.overdrive.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Small outline symbols on a 24-unit grid. The adjacent label carries accessibility semantics. */
internal enum class DriveIcon(data: String) {
    Live("M5 5 Q-1 12 5 19 M8 8 Q4 12 8 16 M19 5 Q25 12 19 19 M16 8 Q20 12 16 16 M12 10 A2 2 0 1 0 12 14 A2 2 0 1 0 12 10"),
    Artwork("M6 3 H18 Q21 3 21 6 V18 Q21 21 18 21 H6 Q3 21 3 18 V6 Q3 3 6 3 M3 17 L8 12 L12 16 L17 10 L21 14 M8 7 A1 1 0 1 0 8 9 A1 1 0 1 0 8 7"),
    Settings("M3 7 H7 M13 7 H21 M3 17 H11 M17 17 H21 M10 4 A3 3 0 1 0 10 10 A3 3 0 1 0 10 4 M14 14 A3 3 0 1 0 14 20 A3 3 0 1 0 14 14"),
    Speed("M3 18 A10 10 0 1 1 21 18 M12 14 L16 9 M11 14 H12"),
    Limit("M12 2 A10 10 0 1 0 12 22 A10 10 0 1 0 12 2 M6 14 A6 6 0 0 1 13 7 M12 14 L16 9"),
    Route("M6 16 A3 3 0 1 0 6 22 A3 3 0 1 0 6 16 M9 19 H18 A3.5 3.5 0 1 0 18 12 H6 A3.5 3.5 0 1 1 6 5 H15 M18 2 A3 3 0 1 0 18 8 A3 3 0 1 0 18 2"),
    Music("M10 14 A4 4 0 1 0 10 22 A4 4 0 1 0 10 14 M14 18 V3 Q16 7 20 7"),
    Right("M9 5 L16 12 L9 19"), Down("M5 9 L12 16 L19 9"), Up("M5 15 L12 8 L19 15"),
    Arrow("M4 12 H20 M13 5 L20 12 L13 19"), Play("M6 3 L20 12 L6 21 Z"), Stop("M5 5 H19 V19 H5 Z"),
    Shield("M3 6 Q8 5 12 2 Q16 5 21 6 V12 Q21 18 12 22 Q3 18 3 12 Z M8 12 L11 15 L16 9"),
    Lock("M5 10 H19 V21 H5 Z M8 10 V7 A4 4 0 0 1 16 7 V10 M12 15 V17"),
    Pin("M12 22 Q4 14 4 10 A8 8 0 0 1 20 10 Q20 14 12 22 M12 7 A3 3 0 1 0 12 13 A3 3 0 1 0 12 7"),
    Check("M12 2 A10 10 0 1 0 12 22 A10 10 0 1 0 12 2 M8 12 L11 15 L16 9"),
    Wait("M12 2 A10 10 0 1 0 12 22 A10 10 0 1 0 12 2 M12 6 V12 L16 14"),
    Idle("M2 10 Q3 6 6 4 M10 2 Q14 1 17 3 M20 6 Q23 9 22 13 M20 17 Q18 21 14 22 M10 22 Q6 21 4 18 M2 15 V14"),
    Info("M12 2 A10 10 0 1 0 12 22 A10 10 0 1 0 12 2 M12 11 V17 M12 7 V7.3"),
    Alert("M12 3 L22 21 H2 Z M12 10 V14 M12 17 V17.2"),
    Map("M2 5 L9 2 L15 5 L22 2 V19 L15 22 L9 19 L2 22 Z M9 2 V19 M15 5 V22"),
    Phone("M7 2 H17 Q19 2 19 4 V20 Q19 22 17 22 H7 Q5 22 5 20 V4 Q5 2 7 2 M11 18 H13");

    val path = PathParser().parsePathString(data).toPath()
}

@Composable
internal fun Symbol(icon: DriveIcon, color: Color = LocalContentColor.current, size: Dp = 19.dp) {
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            if (icon == DriveIcon.Stop) drawPath(icon.path, color)
            else drawPath(icon.path, color, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
