package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CollectionWithCount
import com.example.data.MediaCollectionEntity
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Floating dock of Playlist and Ordner target buttons.
 * Reports each button's root coordinates so dragged Tinder cards can be dropped
 * directly onto any floating button with magnetic hover feedback.
 */
@Composable
fun FloatingTargetDock(
    collections: List<CollectionWithCount>,
    hoveredCollectionId: Long?,
    activeTargetHint: String,
    isDraggingCard: Boolean,
    onCollectionBoundsChanged: (Long, Rect) -> Unit,
    onCollectionClick: (MediaCollectionEntity) -> Unit,
    onCreateCollectionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_target_dock"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(
            width = if (isDraggingCard) 1.5.dp else 1.dp,
            color = if (isDraggingCard) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            Color.Transparent
                        )
                    )
                )
                .padding(top = 8.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isDraggingCard) "Auf Ziel-Button loslassen" else "FLOATING ORDNER & PLAYLISTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDraggingCard) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = activeTargetHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(7.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(collections, key = { it.collection.id }) { item ->
                    val isHovered = hoveredCollectionId == item.collection.id
                    FloatingCollectionPill(
                        item = item,
                        isHovered = isHovered,
                        onBoundsChanged = { rect ->
                            onCollectionBoundsChanged(item.collection.id, rect)
                        },
                        onClick = { onCollectionClick(item.collection) }
                    )
                }

                item(key = "add_new_floating") {
                    Surface(
                        onClick = onCreateCollectionClick,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("floating_add_collection_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Neuen Ordner oder Playlist erstellen",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Neu",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingCollectionPill(
    item: CollectionWithCount,
    isHovered: Boolean,
    onBoundsChanged: (Rect) -> Unit,
    onClick: () -> Unit
) {
    val accent = Color(item.collection.colorHex)
    val scale by animateFloatAsState(
        targetValue = if (isHovered) 1.10f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "floating_pill_scale"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isHovered) accent.copy(alpha = 0.32f) else accent.copy(alpha = 0.14f),
        label = "floating_pill_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isHovered) accent else accent.copy(alpha = 0.48f),
        label = "floating_pill_border"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (isHovered) 2.dp else 1.dp, borderColor),
        shadowElevation = if (isHovered) 10.dp else 2.dp,
        modifier = Modifier
            .height(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            }
            .testTag("floating_collection_${item.collection.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(accent.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = collectionIcon(item.collection.iconKey, item.collection.kind),
                    contentDescription = item.collection.name,
                    tint = accent,
                    modifier = Modifier.size(17.dp)
                )
            }

            Column(
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = item.collection.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = item.collection.kind.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontFamily = JetBrainsMonoFamily
                    )
                    Text(
                        text = "• ${item.itemCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = JetBrainsMonoFamily
                    )
                }
            }
        }
    }
}
