package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class MathExtendedColors(
    val formulaSurface: Color,
    val formulaBorder: Color,
    val formulaWarnSurface: Color,
    val formulaWarnBorder: Color,
    val keyboardSurface: Color,
    val keyCap: Color,
    val keyCapSpecial: Color,
    val paperSheet: Color,
)

private val LightExtendedColors = MathExtendedColors(
    formulaSurface = FormulaSurfaceLight,
    formulaBorder = FormulaBorderLight,
    formulaWarnSurface = FormulaWarnSurfaceLight,
    formulaWarnBorder = FormulaWarnBorderLight,
    keyboardSurface = KeyboardSurfaceLight,
    keyCap = KeyCapLight,
    keyCapSpecial = KeyCapSpecialLight,
    paperSheet = PaperSurface,
)

private val DarkExtendedColors = MathExtendedColors(
    formulaSurface = FormulaSurfaceDark,
    formulaBorder = FormulaBorderDark,
    formulaWarnSurface = FormulaWarnSurfaceDark,
    formulaWarnBorder = FormulaWarnBorderDark,
    keyboardSurface = KeyboardSurfaceDark,
    keyCap = KeyCapDark,
    keyCapSpecial = KeyCapSpecialDark,
    paperSheet = SlatePaperDark,
)

val LocalMathColors = staticCompositionLocalOf { LightExtendedColors }

private val DarkColorScheme = darkColorScheme(
    primary = SkyIndigoPrimaryDark,
    onPrimary = SkyIndigoOnPrimaryDark,
    primaryContainer = SkyIndigoContainerDark,
    onPrimaryContainer = SkyIndigoOnContainerDark,
    secondary = MintMathSecondaryDark,
    onSecondary = MintMathOnSecondaryDark,
    secondaryContainer = MintMathContainerDark,
    onSecondaryContainer = MintMathOnContainerDark,
    tertiary = AmberTagTertiaryDark,
    onTertiary = AmberTagOnTertiaryDark,
    tertiaryContainer = AmberTagContainerDark,
    onTertiaryContainer = AmberTagOnContainerDark,
    background = BlackboardBackgroundDark,
    onBackground = ChalkOnDark,
    surface = SlatePaperDark,
    onSurface = ChalkOnDark,
    surfaceVariant = SlateSurfaceVariantDark,
    onSurfaceVariant = ChalkMutedDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
)

private val LightColorScheme = lightColorScheme(
    primary = IndigoInkPrimary,
    onPrimary = IndigoInkOnPrimary,
    primaryContainer = IndigoInkContainer,
    onPrimaryContainer = IndigoInkOnContainer,
    secondary = EmeraldMathSecondary,
    onSecondary = EmeraldMathOnSecondary,
    secondaryContainer = EmeraldMathContainer,
    onSecondaryContainer = EmeraldMathOnContainer,
    tertiary = AmberTagTertiary,
    onTertiary = AmberTagOnTertiary,
    tertiaryContainer = AmberTagContainer,
    onTertiaryContainer = AmberTagOnContainer,
    background = ArchivalBackground,
    onBackground = InkOnPaper,
    surface = PaperSurface,
    onSurface = InkOnPaper,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = SubtleOutline,
    outlineVariant = SubtleOutlineVariant,
)

@Composable
fun MathDocxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalMathColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
