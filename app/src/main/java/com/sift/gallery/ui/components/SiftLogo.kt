package com.sift.gallery.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sift.gallery.ui.theme.LocalSiftColors

@Composable
fun SiftLogo(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 34.sp,
    textColor: Color = MaterialTheme.colorScheme.onBackground
) {
    val slashColor = LocalSiftColors.current.accent

    Row(
        modifier = modifier.semantics { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "SIFT",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.4).sp
            ),
            color = textColor
        )
        Spacer(modifier = Modifier.width(6.dp))
        Spacer(
            modifier = Modifier
                .width(11.dp)
                .height(26.dp)
                .padding(top = 2.dp)
                .drawBehind {
                    drawLine(
                        color = slashColor,
                        start = Offset(x = size.width * 0.15f, y = size.height * 0.92f),
                        end = Offset(x = size.width * 0.85f, y = size.height * 0.08f),
                        strokeWidth = 4.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
        )
    }
}
