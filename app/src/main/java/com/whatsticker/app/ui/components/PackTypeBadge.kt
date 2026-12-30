package com.whatsticker.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.whatsticker.app.domain.pack.PackType

/** Textual pack type badge ("Animado"/"Estático"). Text is always shown; color is only reinforcement. */
@Composable
fun PackTypeBadge(isAnimated: Boolean, modifier: Modifier = Modifier) {
    val label = if (isAnimated) "Animado" else "Estático"
    val description = if (isAnimated) "Paquete animado" else "Paquete estático"
    val container = if (isAnimated) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (isAnimated) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = container,
        contentColor = content,
        modifier = modifier.semantics { contentDescription = description }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun PackTypeBadge(type: PackType, modifier: Modifier = Modifier) =
    PackTypeBadge(isAnimated = type.isAnimated, modifier = modifier)
