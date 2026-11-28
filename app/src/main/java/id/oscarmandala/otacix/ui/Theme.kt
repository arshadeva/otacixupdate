package id.oscarmandala.otacix.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import id.oscarmandala.otacix.R

// Warna diambil dari logo: biru #064A94 + kuning #FDC12B
val Navy = Color(0xFF040B1E)
val NavyMid = Color(0xFF081C48)
val Blue = Color(0xFF064A94)
val BlueBright = Color(0xFF2B7BFF)
val Yellow = Color(0xFFFDC12B)
val YellowSoft = Color(0xFFFFE08A)

/** Plus Jakarta Sans (SIL OFL) - huruf utama aplikasi, seperti di video update. */
val Jakarta = FontFamily(
    Font(R.font.plusjakartasans_regular, FontWeight.Normal),
    Font(R.font.plusjakartasans_medium, FontWeight.Medium),
    Font(R.font.plusjakartasans_medium, FontWeight.SemiBold),
    Font(R.font.plusjakartasans_bold, FontWeight.Bold),
    Font(R.font.plusjakartasans_extrabold, FontWeight.ExtraBold),
)

/** Rubik (SIL OFL) - pilihan huruf di Video Lirik. */
val Rubik = FontFamily(
    Font(R.font.rubik_regular, FontWeight.Normal),
    Font(R.font.rubik_medium, FontWeight.Medium),
    Font(R.font.rubik_bold, FontWeight.Bold),
    Font(R.font.rubik_black, FontWeight.ExtraBold),
)

@Composable
fun OtacixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Yellow, onPrimary = Navy, secondary = BlueBright,
            background = Navy, surface = NavyMid, onSurface = Color.White, onBackground = Color.White,
        ),
        content = content,
    )
}
