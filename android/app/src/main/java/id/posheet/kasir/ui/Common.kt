package id.posheet.kasir.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val Light = lightColorScheme(
    primary = Color(0xFF0B6B4F), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBDD), onPrimaryContainer = Color(0xFF00382A),
    secondary = Color(0xFF8A4B00), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1EBE4), onSecondaryContainer = Color(0xFF1B3529),
    background = Color(0xFFF6F8F5), onBackground = Color(0xFF181D1A),
    surface = Color(0xFFF6F8F5), onSurface = Color(0xFF181D1A),
    surfaceVariant = Color(0xFFE3E9E4), onSurfaceVariant = Color(0xFF47524B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDF1ED), surfaceContainerHigh = Color(0xFFEDF1ED),
    surfaceContainerHighest = Color(0xFFE3E9E4),
    outline = Color(0xFF75817A), outlineVariant = Color(0xFFCBD4CD),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7FD8B4), onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0A5540), onPrimaryContainer = Color(0xFFCDEBDD),
    secondary = Color(0xFFFFB870), onSecondary = Color(0xFF4A2800),
    secondaryContainer = Color(0xFF2B3B32), onSecondaryContainer = Color(0xFFD5E6DB),
    background = Color(0xFF101411), onBackground = Color(0xFFE0E4DF),
    surface = Color(0xFF101411), onSurface = Color(0xFFE0E4DF),
    surfaceVariant = Color(0xFF3A443E), onSurfaceVariant = Color(0xFFBCC8C0),
    surfaceContainerLowest = Color(0xFF0B0F0C), surfaceContainerLow = Color(0xFF1A1F1B),
    surfaceContainer = Color(0xFF1E2420), surfaceContainerHigh = Color(0xFF262D28),
    surfaceContainerHighest = Color(0xFF303833),
    outline = Color(0xFF87938B), outlineVariant = Color(0xFF3F4943),
)

/** Pilihan warna di menu Atur. Nama enum disimpan di HP, jadi jangan diganti. */
enum class ThemeColor(
    val label: String, val main: Color, private val container: Color, private val onContainer: Color,
    private val darkMain: Color, private val darkContainer: Color,
) {
    Hijau("Hijau", Color(0xFF0B6B4F), Color(0xFFCDEBDD), Color(0xFF00382A), Color(0xFF7FD8B4), Color(0xFF0A5540)),
    Bata("Merah bata", Color(0xFFA8361F), Color(0xFFFFDBD2), Color(0xFF5A1406), Color(0xFFFFB4A1), Color(0xFF7D2411)),
    Biru("Biru", Color(0xFF1D3FA8), Color(0xFFDCE2FF), Color(0xFF0A1F63), Color(0xFFB6C4FF), Color(0xFF24439E)),
    Toska("Toska", Color(0xFF00677A), Color(0xFFC4EBF4), Color(0xFF00363F), Color(0xFF7CD3E8), Color(0xFF004E5D)),
    Ungu("Ungu", Color(0xFF6A3D9A), Color(0xFFEEDCFF), Color(0xFF331056), Color(0xFFDAB9FF), Color(0xFF523078)),
    Hitam("Hitam", Color(0xFF2B2F33), Color(0xFFDFE3E7), Color(0xFF16191C), Color(0xFFD5DADF), Color(0xFF42474C));

    fun scheme(dark: Boolean): ColorScheme = when {
        this == Hijau -> if (dark) Dark else Light
        dark -> {
            fun tint(base: Long, amount: Float = .05f) = lerp(Color(base), main, amount)
            Dark.copy(
                primary = darkMain, onPrimary = onContainer, primaryContainer = darkContainer, onPrimaryContainer = container,
                secondaryContainer = tint(0xFF303234, .25f), onSecondaryContainer = container,
                background = tint(0xFF111213), surface = tint(0xFF111213),
                surfaceVariant = tint(0xFF3E4144), onSurfaceVariant = Color(0xFFC2C6CA),
                surfaceContainerLowest = tint(0xFF0B0C0D), surfaceContainerLow = tint(0xFF1B1C1E),
                surfaceContainer = tint(0xFF1F2123), surfaceContainerHigh = tint(0xFF282A2C), surfaceContainerHighest = tint(0xFF323437),
                outline = Color(0xFF8C9195), outlineVariant = Color(0xFF43474A),
            )
        }
        else -> {
            fun tint(amount: Float) = lerp(Color.White, main, amount)
            Light.copy(
                primary = main, primaryContainer = container, onPrimaryContainer = onContainer,
                secondaryContainer = tint(.13f), onSecondaryContainer = onContainer,
                background = tint(.03f), surface = tint(.03f), surfaceVariant = tint(.11f), onSurfaceVariant = Color(0xFF4A4E52),
                surfaceContainer = tint(.07f), surfaceContainerHigh = tint(.07f), surfaceContainerHighest = tint(.11f),
                outline = Color(0xFF777C80), outlineVariant = tint(.22f),
            )
        }
    }

    companion object { fun of(name: String) = entries.find { it.name == name } ?: Hijau }
}

@Composable
fun PosheetTheme(color: ThemeColor = ThemeColor.Hijau, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = color.scheme(isSystemInDarkTheme()), content = content)

fun String.digits(max: Int = 11) = filter { it in '0'..'9' }.trimStart('0').take(max)

/** Menampilkan 15000 sebagai 15.000 sambil tetap menyimpan angka polos. */
object ThousandsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = raw.reversed().chunked(3).joinToString(".").reversed()
        // Titik yang muncul sebelum posisi ke-n = total titik - titik pada sisa angka di kanannya.
        fun dots(digits: Int) = if (digits <= 0) 0 else (digits - 1) / 3
        val map = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val right = raw.length - offset
                return (out.length - (right + dots(right))).coerceIn(0, out.length)
            }
            override fun transformedToOriginal(offset: Int): Int = out.take(offset).count { it != '.' }
        }
        return TransformedText(AnnotatedString(out), map)
    }
}

@Composable
fun MoneyField(
    value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    prefix: String? = "Rp", isError: Boolean = false, supporting: String? = null,
) = OutlinedTextField(
    value, { onValue(it.digits()) }, modifier, singleLine = true, label = { Text(label) },
    prefix = prefix?.let { { Text(it) } }, isError = isError, supportingText = supporting?.let { { Text(it) } },
    visualTransformation = ThousandsTransformation,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
)

@Composable
fun AmountRow(label: String, value: String, strong: Boolean = false, modifier: Modifier = Modifier) {
    val style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    val weight = if (strong) FontWeight.Bold else null
    Row(modifier.fillMaxWidth().padding(vertical = 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = style, fontWeight = weight)
        Text(value, style = style, fontWeight = weight)
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) =
    Column(modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
        confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Kembali") } },
    )
