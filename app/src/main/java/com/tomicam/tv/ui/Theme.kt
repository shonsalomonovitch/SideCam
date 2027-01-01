package com.tomicam.tv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme

val Background = Color(0xFF080A0F)
val Elevated = Color(0xFF10141D)
val Surface = Color(0xFF171D28)
val Accent = Color(0xFF72D8DF)
val Violet = Color(0xFF8FA8FF)
val White = Color(0xFFF8FAFC)
val Muted = Color(0xFFA1AABD)
val LiveGreen = Color(0xFF48D597)
val Amber = Color(0xFFF5B85B)
val Line = Color(0xFF303D4D)
val Motion = compositionLocalOf { true }
val Night = compositionLocalOf { false }

@Composable
fun TomiTheme(motion: Boolean, night: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(
        background = Background, surface = Surface, primary = Accent, onPrimary = Background,
        onBackground = White, onSurface = White,
    )) {
        CompositionLocalProvider(Motion provides motion, Night provides night, content = content)
    }
}

@Composable
fun Copy(text: String, size: Int, color: Color = White, weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier) {
    Text(text, modifier, color = color, fontSize = size.sp, lineHeight = (size + size / 4).sp, fontWeight = weight)
}

@Composable
fun Action(
    title: String, modifier: Modifier = Modifier, prominent: Boolean = false, enabled: Boolean = true,
    icon: Glyph? = null, onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.04f else 1f,
        tween(if (Motion.current) 170 else 0), label = "focus")
    val dim = Night.current
    val shape = RoundedCornerShape(12.dp)
    val fill = when {
        focused -> if (dim) Color(0xFF193F45) else Color(0xFF214A52)
        prominent -> if (dim) Color(0xFF152A32) else Color(0xFF142F3A)
        else -> Elevated.copy(alpha = .96f)
    }
    Row(modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .background(fill)
        .border(BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Accent else if (prominent) Color(0xFF355B66) else Line), shape)
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 15.dp, vertical = 10.dp)
        .heightIn(min = 20.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (icon != null) IconGlyph(icon, tint = if (enabled) Accent else Muted, size = 18)
        Copy(title, 15, if (enabled) White else Muted, FontWeight.SemiBold)
    }
}

@Composable
fun PageSurface(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
        if (Night.current) Background else Color(0xFF111B28), Background,
    ))), content = content)
}
