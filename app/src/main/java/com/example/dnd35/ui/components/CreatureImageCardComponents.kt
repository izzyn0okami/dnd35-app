package com.example.dnd35.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.dnd35.model.CreatureDefinition
import com.example.dnd35.ui.dialogs.RulesGlossaryDialog
import com.example.dnd35.ui.dialogs.RulesGlossaryType
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CreatureImage(
    creature: CreatureDefinition,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxDimensionPx: Int = 1100
) {
    val context = LocalContext.current
    val assetFiles = remember(context) { context.assets.list("monsters")?.toList().orEmpty() }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, creature.id, creature.name, maxDimensionPx) {
        value = withContext(Dispatchers.IO) {
            val keys = setOf(normalizeCreatureImageKey(creature.name), normalizeCreatureImageKey(creature.id))
            val filename = assetFiles.firstOrNull { file ->
                normalizeCreatureImageKey(file.substringBeforeLast('.', file)) in keys
            }
            if (filename == null) {
                null
            } else {
                val path = "monsters/$filename"
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.assets.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > maxDimensionPx ||
                    bounds.outHeight / sampleSize > maxDimensionPx
                ) sampleSize *= 2
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                context.assets.open(path).use { input ->
                    BitmapFactory.decodeStream(input, null, options)?.asImageBitmap()
                }
            }
        }
    }

    val specialDrawable = when (creature.id) {
        "abolete-mago-nivel-10" -> R.drawable.creature_abolete_mago
        "diabo-farpado-hamatula" -> R.drawable.creature_diabo_farpado
        else -> null
    }

    Box(modifier = modifier.clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        if (specialDrawable != null) {
            Image(
                painter = painterResource(id = specialDrawable),
                contentDescription = "Ilustração de ${creature.name}",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = "Ilustração de ${creature.name}",
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Pets, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Imagem não disponível", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun normalizeCreatureImageKey(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .filter { it.isLetterOrDigit() }

/** Direção decidida ao soltar a carta da frente da pilha. */
internal enum class CreatureCardDragDecision { NEXT, PREVIOUS, RETURN }

/**
 * Decide se o arrasto troca de carta. Arrastar para a esquerda avança e para a
 * direita volta; um arremesso rápido também troca, mesmo com pouco deslocamento.
 */
internal fun creatureCardDragDecision(
    offsetPx: Float,
    velocityPxPerSecond: Float,
    thresholdPx: Float = 110f,
    velocityThresholdPxPerSecond: Float = 900f
): CreatureCardDragDecision = when {
    offsetPx <= -thresholdPx || velocityPxPerSecond <= -velocityThresholdPxPerSecond ->
        CreatureCardDragDecision.NEXT
    offsetPx >= thresholdPx || velocityPxPerSecond >= velocityThresholdPxPerSecond ->
        CreatureCardDragDecision.PREVIOUS
    else -> CreatureCardDragDecision.RETURN
}

/** Faixa visual de raridade derivada do ND, de 0 (comum) a 5 (lendário). */
internal fun creatureCardRarityTier(challengeRatingValue: Double): Int = when {
    challengeRatingValue <= 1.0 -> 0
    challengeRatingValue <= 4.0 -> 1
    challengeRatingValue <= 8.0 -> 2
    challengeRatingValue <= 12.0 -> 3
    challengeRatingValue <= 16.0 -> 4
    else -> 5
}

private fun creatureCardRarityColor(challengeRatingValue: Double): Color =
    when (creatureCardRarityTier(challengeRatingValue)) {
        0 -> Color(0xFF65A30D)
        1 -> Color(0xFF0284C7)
        2 -> Color(0xFF9333EA)
        3 -> Color(0xFFEA580C)
        4 -> Color(0xFFE11D48)
        else -> Color(0xFFD97706)
    }

/**
 * Apresenta uma pilha navegável de cartas com comportamento de card game: a carta
 * da frente acompanha o dedo com inclinação, as seguintes formam um leque atrás
 * dela e crescem conforme o arrasto avança, e ao soltar a carta sai voando ou
 * volta com um elástico. Os botões Anterior/Próxima oferecem o mesmo caminho
 * para quem não usa o gesto.
 */
@Composable
fun <T> CreatureCardStack(
    items: List<T>,
    key: (T) -> String,
    modifier: Modifier = Modifier,
    card: @Composable (T) -> Unit
) {
    if (items.isEmpty()) return
    val identity = items.map(key)
    var activeIndex by remember(identity) { mutableStateOf(0) }
    val safeIndex = activeIndex.coerceIn(0, items.lastIndex)
    val visibleCount = minOf(items.size, 4)
    val visible = (0 until visibleCount).map { offset ->
        items[(safeIndex + offset) % items.size]
    }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var dragOffsetPx by remember(identity) { mutableFloatStateOf(0f) }
    var isSettling by remember(identity) { mutableStateOf(false) }
    val dealProgress = remember(identity) { Animatable(0f) }

    // As cartas são "distribuídas" ao abrir a pilha ou trocar busca/filtro.
    LaunchedEffect(identity) {
        dealProgress.snapTo(0f)
        dealProgress.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }

    fun settle(decision: CreatureCardDragDecision, flyDistancePx: Float) {
        if (isSettling) return
        isSettling = true
        scope.launch {
            when (decision) {
                CreatureCardDragDecision.RETURN -> {
                    Animatable(dragOffsetPx).animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ) { dragOffsetPx = value }
                }
                CreatureCardDragDecision.NEXT, CreatureCardDragDecision.PREVIOUS -> {
                    val direction = if (decision == CreatureCardDragDecision.NEXT) -1f else 1f
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    Animatable(dragOffsetPx).animateTo(
                        targetValue = direction * flyDistancePx,
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                    ) { dragOffsetPx = value }
                    activeIndex = if (decision == CreatureCardDragDecision.NEXT) {
                        (safeIndex + 1) % items.size
                    } else {
                        (safeIndex - 1 + items.size) % items.size
                    }
                    dragOffsetPx = 0f
                }
            }
            isSettling = false
        }
    }

    val dragProgress = (abs(dragOffsetPx) / 240f).coerceIn(0f, 1f)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(710.dp)
                .pointerInput(identity, safeIndex, isSettling) {
                    if (!isSettling && items.size > 1) {
                        val flyDistancePx = size.width + 160f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, amount ->
                                dragOffsetPx += amount
                                change.consume()
                            },
                            onDragEnd = { velocity ->
                                settle(creatureCardDragDecision(dragOffsetPx, velocity), flyDistancePx)
                            },
                            onDragCancel = {
                                settle(CreatureCardDragDecision.RETURN, flyDistancePx)
                            }
                        )
                    }
                },
            contentAlignment = Alignment.TopStart
        ) {
            // As cartas seguintes formam um leque; a ativa é desenhada por último.
            visible.drop(1).forEachIndexed { index, item ->
                val depth = index + 1
                val promotion = if (depth == 1) dragProgress else 0f
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = ((depth * 14 - promotion * 14) * density.density).roundToInt(),
                                y = ((depth * 7 - promotion * 7 +
                                    (1f - dealProgress.value) * (26 + depth * 16)) * density.density)
                                    .roundToInt()
                            )
                        }
                        .fillMaxWidth()
                        .height(690.dp)
                        .graphicsLayer {
                            rotationZ = depth * 2.4f - promotion * 2.4f
                            val cardScale = 1f - depth * 0.035f + promotion * 0.035f
                            scaleX = cardScale
                            scaleY = cardScale
                            alpha = (1f - depth * 0.14f + promotion * 0.14f) *
                                (0.35f + 0.65f * dealProgress.value)
                        }
                        .zIndex(index.toFloat())
                ) { card(item) }
            }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = dragOffsetPx.roundToInt(),
                            y = (-abs(dragOffsetPx) * 0.045f +
                                (1f - dealProgress.value) * 42f * density.density).roundToInt()
                        )
                    }
                    .fillMaxWidth()
                    .height(690.dp)
                    .graphicsLayer {
                        rotationZ = (dragOffsetPx / 18f).coerceIn(-14f, 14f) -
                            (1f - dealProgress.value) * 4f
                        val cardScale = 1f + dragProgress * 0.02f
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = 0.35f + 0.65f * dealProgress.value
                        shadowElevation = 18f + dragProgress * 26f
                    }
                    .zIndex(10f)
            ) { card(visible.first()) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    val flyDistancePx = with(density) { 420.dp.toPx() }
                    settle(CreatureCardDragDecision.PREVIOUS, flyDistancePx)
                },
                enabled = items.size > 1 && !isSettling
            ) { Text("Anterior") }
            Text(
                "${safeIndex + 1} / ${items.size} • arraste a carta",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = {
                    val flyDistancePx = with(density) { 420.dp.toPx() }
                    settle(CreatureCardDragDecision.NEXT, flyDistancePx)
                },
                enabled = items.size > 1 && !isSettling
            ) { Text("Próxima") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CreatureImageTradingCard(
    creature: CreatureDefinition,
    details: String,
    stats: String,
    modifier: Modifier = Modifier,
    footer: String? = null,
    titleOverride: String? = null,
    selectLabel: String = "Selecionar criatura",
    onSelect: (() -> Unit)? = null
) {
    var showBack by remember(creature.id) { mutableStateOf(false) }
    var showDetails by remember(creature.id) { mutableStateOf(false) }
    var choosing by remember(creature.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val rarityColor = creatureCardRarityColor(creature.challengeRatingValue)
    val flipRotation by animateFloatAsState(
        targetValue = if (showBack) 180f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "creatureCardFlip"
    )
    val chooseScale by animateFloatAsState(
        targetValue = if (choosing) 1.035f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "creatureCardChoose"
    )
    fun choose() {
        val select = onSelect ?: return
        if (choosing) return
        choosing = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            delay(240)
            select()
            choosing = false
        }
    }

    Card(
        modifier = modifier.fillMaxWidth().height(690.dp)
            .graphicsLayer {
                rotationY = if (flipRotation <= 90f) flipRotation else flipRotation - 180f
                cameraDistance = 18f * density
                val flipDip = 1f - 0.035f * sin(PI * flipRotation / 180.0).toFloat()
                scaleX = chooseScale * flipDip
                scaleY = chooseScale
                shadowElevation = if (choosing) 42f else 14f
            }
            .combinedClickable(
                onClick = {
                    if (!choosing) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showBack = !showBack
                    }
                },
                onLongClick = { showDetails = true }
            ),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            if (choosing) 4.dp else 3.dp,
            if (choosing) Color(0xFFF59E0B) else rarityColor
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(titleOverride?.takeIf { it.isNotBlank() } ?: creature.name,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("ND ${creature.challengeRating} • ${creature.size}",
                        style = MaterialTheme.typography.labelSmall, color = rarityColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Surface(shape = RoundedCornerShape(8.dp), color = rarityColor) {
                    Text(if (showBack) "VERSO" else "COMBATE",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        color = Color.White)
                }
            }
            if (flipRotation <= 90f) {
                CreatureImage(creature = creature,
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    contentScale = ContentScale.Crop, maxDimensionPx = 1000)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CreatureCombatValue("PV", creature.hitPoints.toString(), Modifier.weight(1f))
                    CreatureCombatValue("CA", creature.armorClassText, Modifier.weight(1f))
                    CreatureCombatValue("Iniciativa", creature.initiative.creatureSigned(), Modifier.weight(1.15f))
                    CreatureCombatValue("Desloc.", creature.speed, Modifier.weight(1.25f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CreatureCombatValue("Fort.", creature.saves.fort.creatureSigned(), Modifier.weight(1f))
                    CreatureCombatValue("Ref.", creature.saves.ref.creatureSigned(), Modifier.weight(1f))
                    CreatureCombatValue("Von.", creature.saves.will.creatureSigned(), Modifier.weight(1f))
                }
                CreatureAttackLine("Ataque", creature.attack)
                if (creature.fullAttack.isNotBlank() && creature.fullAttack != creature.attack) {
                    CreatureAttackLine("Ataque total", creature.fullAttack)
                }
                if (creature.specialAttacks.isNotBlank()) {
                    Surface(modifier = Modifier.fillMaxWidth().weight(1f),
                        color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(9.dp)) {
                        Column(modifier = Modifier.fillMaxSize().padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Magias e ataques especiais", style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(creature.specialAttacks, style = MaterialTheme.typography.bodySmall,
                                maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else Spacer(modifier = Modifier.weight(1f))
                Text("Toque para ver o verso • pressione e segure para a ficha completa",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (onSelect != null) Button(
                    onClick = { choose() },
                    enabled = !choosing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (choosing) "Escolhido!" else selectLabel)
                }
            } else {
                Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("INFORMAÇÕES COMPLEMENTARES", style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold)
                    Text("${creature.type} • ${creature.typeDetail.ifBlank { creature.type }}",
                        style = MaterialTheme.typography.bodySmall)
                    Text("BBA: ${creature.baseAttack.creatureSigned()} • Agarrar: ${creature.grapple.creatureSigned()}",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Iniciativa: ${creature.initiative.creatureSigned()}",
                        style = MaterialTheme.typography.bodySmall)
                    Text("CA de toque: ${creature.touchAc} • CA surpresa: ${creature.flatFootedAc}",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Resistências: Fort ${creature.saves.fort.creatureSigned()} • Ref ${creature.saves.ref.creatureSigned()} • Von ${creature.saves.will.creatureSigned()}",
                        style = MaterialTheme.typography.bodySmall)
                    val a = creature.abilities
                    Text("FOR ${a.str ?: "—"} • DES ${a.dex ?: "—"} • CON ${a.con ?: "—"}",
                        style = MaterialTheme.typography.bodySmall)
                    Text("INT ${a.int ?: "—"} • SAB ${a.wis ?: "—"} • CAR ${a.cha ?: "—"}",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Espaço/Alcance: ${creature.spaceReach}", style = MaterialTheme.typography.bodySmall)
                    CreatureBackField("Qualidades especiais", creature.specialQualities)
                    CreatureBackField("Perícias", creature.skills)
                    CreatureBackField("Talentos", creature.feats)
                    CreatureBackField("Ambiente / Organização", "${creature.environment} • ${creature.organization}")
                    CreatureBackField("Tesouro / Tendência", "${creature.treasure} • ${creature.alignment}")
                    CreatureBackField("Progressão / Ajuste de nível", "${creature.advancement} • ${creature.levelAdjustment}")
                    CreatureBackField("Contexto", details)
                    CreatureBackField("Resumo adicional", stats)
                    if (!footer.isNullOrBlank()) CreatureBackField("Observação", footer)
                }
                if (onSelect != null) Button(
                    onClick = { choose() },
                    enabled = !choosing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (choosing) "Escolhido!" else selectLabel)
                }
                Text("Toque para voltar à frente • pressione e segure para a ficha completa",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val shineAlpha = 0.16f * sin(PI * flipRotation / 180.0).toFloat() +
            if (choosing) 0.10f else 0f
        if (shineAlpha > 0.01f) {
            Box(
                modifier = Modifier.matchParentSize().background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = shineAlpha),
                            Color.Transparent
                        )
                    )
                )
            )
        }
      }
    }
    if (showDetails) CreatureDetailsOverlay(creature, onDismiss = { showDetails = false })
}

@Composable
private fun CreatureCombatValue(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(9.dp)) {
        Column(modifier = Modifier.padding(horizontal = 5.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CreatureAttackLine(title: String, value: String) {
    if (value.isBlank()) return
    Surface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(9.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CreatureBackField(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun CreatureDetailsOverlay(creature: CreatureDefinition, onDismiss: () -> Unit) {
    var showGlossary by rememberSaveable(creature.id) { mutableStateOf(false) }
    if (showGlossary) {
        RulesGlossaryDialog(type = RulesGlossaryType.BESTIARY, onDismiss = { showGlossary = false })
    }
    CreatureDeckOverlay(
        title = creature.name,
        subtitle = "${creature.typeDetail.ifBlank { creature.type }} • ${creature.size} • ND ${creature.challengeRating}",
        onDismiss = onDismiss,
        headerAction = {
            TextButton(onClick = { showGlossary = true }) {
                Icon(Icons.Default.Info, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Glossário")
            }
        }
    ) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CreatureImage(creature, Modifier.fillMaxWidth().height(300.dp),
                    contentScale = ContentScale.Fit, maxDimensionPx = 1800)
            }
            item { CreatureInfoSection("Descrição") {
                Text(creature.description.ifBlank { "Texto descritivo pendente de conferência no Livro dos Monstros." })
            } }
            item { CreatureInfoSection("Bloco de estatísticas") {
                CreatureInfoField("Dados de Vida", "${creature.hitDice} (${creature.hitPoints} PV)")
                CreatureInfoField("Iniciativa", creature.initiative.creatureSigned())
                CreatureInfoField("Deslocamento", creature.speed)
                CreatureInfoField("Classe de Armadura", creature.armorClassText)
                CreatureInfoField("CA de Toque / Surpresa", "${creature.touchAc} / ${creature.flatFootedAc}")
                CreatureInfoField("Ataque Base/Agarrar", "${creature.baseAttack.creatureSigned()}/${creature.grapple.creatureSigned()}")
                CreatureInfoField("Ataque", creature.attack)
                CreatureInfoField("Ataque Total", creature.fullAttack)
                CreatureInfoField("Espaço/Alcance", creature.spaceReach)
                CreatureInfoField("Ataques Especiais", creature.specialAttacks)
                CreatureInfoField("Qualidades Especiais", creature.specialQualities)
                CreatureInfoField("Testes de Resistência",
                    "Fort ${creature.saves.fort.creatureSigned()} • Ref ${creature.saves.ref.creatureSigned()} • Von ${creature.saves.will.creatureSigned()}")
            } }
            item { CreatureInfoSection("Habilidades") {
                val a = creature.abilities
                CreatureInfoField("Força", a.str?.toString() ?: "—")
                CreatureInfoField("Destreza", a.dex?.toString() ?: "—")
                CreatureInfoField("Constituição", a.con?.toString() ?: "—")
                CreatureInfoField("Inteligência", a.int?.toString() ?: "—")
                CreatureInfoField("Sabedoria", a.wis?.toString() ?: "—")
                CreatureInfoField("Carisma", a.cha?.toString() ?: "—")
            } }
            item { CreatureInfoSection("Perícias, Talentos e Combate") {
                CreatureInfoField("Perícias", creature.skills)
                CreatureInfoField("Talentos", creature.feats)
                CreatureInfoField("Combate", creature.combat)
            } }
            item { CreatureInfoSection("Informações gerais") {
                CreatureInfoField("Ambiente", creature.environment)
                CreatureInfoField("Organização", creature.organization)
                CreatureInfoField("Tesouro", creature.treasure)
                CreatureInfoField("Tendência", creature.alignment)
                CreatureInfoField("Progressão", creature.advancement)
                CreatureInfoField("Ajuste de Nível", creature.levelAdjustment)
                CreatureInfoField("Fonte", creature.source)
            } }
        }
    }
}

@Composable
private fun CreatureInfoSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun CreatureInfoField(label: String, value: String) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun Int.creatureSigned(): String = if (this > 0) "+$this" else toString()
