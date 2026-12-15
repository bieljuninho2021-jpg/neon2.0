package com.asfaltoneon.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asfaltoneon.game.engine.GameRenderer
import com.asfaltoneon.game.engine.HudState
import com.asfaltoneon.game.entities.CharacterId
import com.asfaltoneon.game.entities.PartnerCommand
import com.asfaltoneon.game.physics.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun GameHudOverlay(renderer: GameRenderer) {
    val hud by renderer.hudState.collectAsState()
    var showPartnerMenu by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Camera orbit drag layer in background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        renderer.input.orbitDeltaX -= dragAmount.x * 0.006f
                        renderer.input.orbitDeltaY += dragAmount.y * 0.005f
                    }
                }
        )

        // Shader error banner if any
        if (hud.shaderError != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
                    .background(Color(0xCC990000), RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text(text = hud.shaderError!!, color = Color.White, fontSize = 12.sp)
            }
        }

        // Top-Left: Circular Minimap + Mission Objective
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Minimap(
                hud = hud,
                roads = renderer.world.roadSegments,
                modifier = Modifier.size(110.dp)
            )
            Column(
                modifier = Modifier
                    .background(Color(0xAA0A0D16), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(hud.missionTitle, color = Color(0xFFFFB14A), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text(hud.missionObjective, color = Color.White, fontSize = 10.sp)
            }
        }

        // Top-Right: Portraits, Money, Clock, Pause & Camera buttons
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            horizontalAlignment = Alignment.End
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Gabriel Portrait
                CharacterPortrait(
                    name = "Gabriel",
                    isActive = hud.activeChar == CharacterId.GABRIEL,
                    health = hud.gabrielHealth,
                    hasGlasses = false,
                    accentColor = Color(0xFF19E6FF),
                    onClick = {
                        if (hud.activeChar != CharacterId.GABRIEL) {
                            renderer.input.postAction { renderer.switchCharacter() }
                        }
                    },
                    onLongClick = { showPartnerMenu = true }
                )
                // Ana Clara Portrait
                CharacterPortrait(
                    name = "Ana Clara",
                    isActive = hud.activeChar == CharacterId.ANA_CLARA,
                    health = hud.anaHealth,
                    hasGlasses = true,
                    accentColor = Color(0xFFFF2D95),
                    onClick = {
                        if (hud.activeChar != CharacterId.ANA_CLARA) {
                            renderer.input.postAction { renderer.switchCharacter() }
                        }
                    },
                    onLongClick = { showPartnerMenu = true }
                )

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "R$ ${hud.money}",
                        color = Color(0xFF39FF6A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "${hud.clock}  |  ${hud.fps} FPS",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "📻 ${hud.radioName}",
                        color = Color(0xFF19E6FF),
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { renderer.input.postAction { renderer.audio.nextStation() } }
                    )
                    if (hud.wantedLevel > 0) {
                        Text(
                            text = "🚨".repeat(hud.wantedLevel),
                            fontSize = 14.sp
                        )
                    }
                }

                IconButton(
                    onClick = { renderer.input.postAction { renderer.camera.toggleDistance() } },
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0x88000000), CircleShape)
                ) {
                    Text("CAM", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                IconButton(
                    onClick = { renderer.input.postAction { renderer.paused = !renderer.paused } },
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0x88000000), CircleShape)
                ) {
                    Text("II", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (showPartnerMenu) {
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .background(Color(0xCC11141E), RoundedCornerShape(8.dp))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmallActionChip("Seguir", hud.partnerCommand == PartnerCommand.FOLLOW) {
                        renderer.input.postAction { renderer.setPartnerCommand(PartnerCommand.FOLLOW) }
                        showPartnerMenu = false
                    }
                    SmallActionChip("Esperar", hud.partnerCommand == PartnerCommand.WAIT) {
                        renderer.input.postAction { renderer.setPartnerCommand(PartnerCommand.WAIT) }
                        showPartnerMenu = false
                    }
                    SmallActionChip("Fechar", false) { showPartnerMenu = false }
                }
            }
        }

        // Dialogue box
        if (hud.dialogueText != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
                    .background(Color(0xCC0D101A), RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFF19E6FF), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(text = hud.dialogueText!!, color = Color.White, fontSize = 13.sp)
            }
        }

        // Paint shop prompt near Tonho's Oficina
        if (hud.nearPaintShop && !hud.paintShopOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Procurado (${hud.wantedLevel})", color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (lvl in 0..5) {
                        SmallActionChip("$lvl", hud.wantedLevel == lvl) {
                            renderer.input.postAction { renderer.police.setWantedLevel(lvl) }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Volume", color = Color.White)
                Slider(
                    value = hud.masterVolume,
                    onValueChange = { v -> renderer.audio.masterVolume = v },
                    valueRange = 0f..1f,
                    modifier = Modifier.width(200.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.saveGame() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Salvar", color = Color.White) }
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.loadGame() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Carregar", color = Color.White) }
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.paused = false; renderer.clueBoardOpen = true } },
                    modifier = Modifier.weight(1f)
                ) { Text("Pistas", color = Color(0xFF19E6FF)) }
            }

            Button(
                onClick = { renderer.input.postAction { renderer.paintShopOpen = true } },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF39FF6A), contentColor = Color.Black),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 90.dp)
            ) {
                Text("Oficina do Tonho — Pintura", fontWeight = FontWeight.Bold)
            }
        }

        // Vehicle Speedometer
        if (hud.inVehicle) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .background(Color(0x99000000), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("${hud.speedKmh} km/h", color = Color(0xFF19E6FF), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("${hud.vehicleName}  •  Integridade ${hud.vehicleHealth.toInt()}%", color = Color.LightGray, fontSize = 11.sp)
            }
        }

        // Left: Virtual Joystick
        VirtualJoystick(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(18.dp)
                .size(130.dp),
            onMove = { x, y ->
                renderer.input.moveX = x
                renderer.input.moveY = y
            }
        )

        // Right: Action Buttons (On Foot vs Driving)
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            if (hud.activeChar == CharacterId.GABRIEL) {
                val cd = hud.deductionCooldown
                HoldButton(
                    label = if (hud.deductionActive) "DEDUÇÃO" else if (cd > 0f) "${cd.toInt()}s" else "DEDUÇÃO",
                    color = if (hud.deductionActive) Color(0xFF19E6FF) else Color(0xFF6A4CFF),
                    onPress = { renderer.input.postAction { renderer.activateDeduction() } },
                    onRelease = {}
                )
            }

            if (hud.inVehicle) {
                HoldButton("SAIR", Color(0xFF555B6E), { renderer.input.postAction { renderer.toggleVehicle() } }, {})
                if (hud.isPassenger) {
                    HoldButton("ATIRAR", Color(0xFFFF2D95), { renderer.input.postAction { renderer.fireWeapon() } }, {})
                }
                HoldButton("DRIFT", Color(0xFFFFB14A), { renderer.input.handbrake = true }, { renderer.input.handbrake = false })
                HoldButton("FREIO", Color(0xFFFF4C4C), { renderer.input.brake = 1f }, { renderer.input.brake = 0f })
                HoldButton("ACEL", Color(0xFF39FF6A), { renderer.input.throttle = 1f }, { renderer.input.throttle = 0f })
            } else {
                HoldButton("ATIRAR", Color(0xFFFF2D95), { renderer.input.postAction { renderer.fireWeapon() } }, {})
                HoldButton("ENTRAR", Color(0xFF19E6FF), { renderer.input.postAction { renderer.toggleVehicle() } }, {})
                HoldButton("CORRER", Color(0xFFFFB14A), { renderer.input.sprint = true }, { renderer.input.sprint = false })
            }
        }

        // Paint Shop Modal
        if (hud.paintShopOpen) {
            PaintShopDialog(hud, renderer)
        }

        // Clue Board Modal
        if (hud.clueBoardOpen) {
            ClueBoardDialog(renderer)
        }

        // Pause & Test Panel Modal
        if (hud.paused) {
            PauseTestPanelDialog(hud, renderer)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CharacterPortrait(
    name: String,
    isActive: Boolean,
    health: Float,
    hasGlasses: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isActive) Color(0xCC182032) else Color(0x880B0E17))
            .border(if (isActive) 2.dp else 1.dp, if (isActive) accentColor else Color.Gray, RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.size(32.dp)) {
            drawCircle(color = Color(0xFFD9AE8E), radius = size.minDimension * 0.42f)
            if (hasGlasses) {
                // Draw Ana Clara's glasses clearly
                drawRect(Color.Black, topLeft = Offset(size.width * 0.2f, size.height * 0.4f), size = androidx.compose.ui.geometry.Size(size.width * 0.24f, size.height * 0.16f))
                drawRect(Color.Black, topLeft = Offset(size.width * 0.56f, size.height * 0.4f), size = androidx.compose.ui.geometry.Size(size.width * 0.24f, size.height * 0.16f))
            }
        }
        Text(name, color = Color.White, fontSize = 10.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal)
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(4.dp)
                .background(Color.DarkGray)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth((health / 100f).coerceIn(0f, 1f))
                    .background(Color(0xFF39FF6A))
            )
        }
    }
}

@Composable
private fun Minimap(hud: HudState, roads: List<FloatArray>, modifier: Modifier) {
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xCC0A0D16))
            .border(2.dp, Color(0xFF19E6FF), CircleShape)
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val scale = 0.45f

        for (seg in roads) {
            val x1 = cx + (seg[0] - hud.playerX) * scale
            val y1 = cy + (seg[1] - hud.playerZ) * scale
            val x2 = cx + (seg[2] - hud.playerX) * scale
            val y2 = cy + (seg[3] - hud.playerZ) * scale
            drawLine(Color(0xFF3A4258), Offset(x1, y1), Offset(x2, y2), strokeWidth = 4f)
        }

        // Tonho's Oficina marker
        val ox = cx + (hud.oficinaX - hud.playerX) * scale
        val oy = cy + (hud.oficinaZ - hud.playerZ) * scale
        drawCircle(Color(0xFF39FF6A), radius = 5f, center = Offset(ox, oy))

        // Partner marker
        val px = cx + (hud.partnerX - hud.playerX) * scale
        val py = cy + (hud.partnerZ - hud.playerZ) * scale
        drawCircle(Color(0xFFFF2D95), radius = 5f, center = Offset(px, py))

        // Player arrow at center
        val dirX = sin(hud.playerYaw)
        val dirY = cos(hud.playerYaw)
        val path = Path().apply {
            moveTo(cx + dirX * 9f, cy + dirY * 9f)
            lineTo(cx - dirY * 5f - dirX * 5f, cy + dirX * 5f - dirY * 5f)
            lineTo(cx + dirY * 5f - dirX * 5f, cy - dirX * 5f - dirY * 5f)
            close()
        }
        drawPath(path, Color(0xFF19E6FF))
    }
}

@Composable
private fun VirtualJoystick(modifier: Modifier, onMove: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { knob = Offset.Zero; onMove(0f, 0f) },
                    onDragCancel = { knob = Offset.Zero; onMove(0f, 0f) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val maxR = size.width * 0.38f
                        val next = knob + dragAmount
                        val dist = sqrt(next.x * next.x + next.y * next.y)
                        knob = if (dist > maxR) next * (maxR / dist) else next
                        onMove((knob.x / maxR).coerceIn(-1f, 1f), (-knob.y / maxR).coerceIn(-1f, 1f))
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.5f, size.height * 0.5f)
            drawCircle(Color(0x55FFFFFF), radius = size.minDimension * 0.45f, center = c)
            drawCircle(Color(0xCC19E6FF), radius = size.minDimension * 0.18f, center = c + knob)
        }
    }
}

@Composable
private fun HoldButton(label: String, color: Color, onPress: () -> Unit, onRelease: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.8f))
            .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape)
            .pointerInput(label) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.any { it.pressed }
                        if (pressed) {
                            onPress()
                        } else {
                            onRelease()
                        }
                    }
                }
            }
    ) {
        Text(label, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }
}

@Composable
private fun SmallActionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF19E6FF) else Color(0xFF282E42))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = if (selected) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PaintShopDialog(hud: HudState, renderer: GameRenderer) {
    val isAna = hud.activeChar == CharacterId.ANA_CLARA
    val basePrice = 800
    val finalPrice = if (isAna) (basePrice * 0.7f).toInt() else basePrice

    val colors = listOf(
        "Neon Rosa" to Vec3(1.0f, 0.18f, 0.58f),
        "Ciano Elétrico" to Vec3(0.10f, 0.90f, 1.0f),
        "Verde Tático" to Vec3(0.22f, 0.85f, 0.42f),
        "Preto Fosco" to Vec3(0.10f, 0.10f, 0.12f),
        "Laranja Aurora" to Vec3(1.0f, 0.50f, 0.15f)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xAA000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .background(Color(0xFF141824), RoundedCornerShape(14.dp))
                .border(2.dp, Color(0xFF39FF6A), RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Oficina do Tonho — Pintura", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preço:", color = Color.LightGray, fontSize = 14.sp)
                if (isAna) {
                    Text(
                        "R$ $basePrice",
                        color = Color.Gray,
                        fontSize = 14.sp,
                        textDecoration = TextDecoration.LineThrough
                    )
                    Text("R$ $finalPrice (Desconto Ana Clara -30%)", color = Color(0xFF39FF6A), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                } else {
                    Text("R$ $basePrice", color = Color(0xFF39FF6A), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            colors.forEach { (name, vec) ->
                Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Procurado (${hud.wantedLevel})", color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (lvl in 0..5) {
                        SmallActionChip("$lvl", hud.wantedLevel == lvl) {
                            renderer.input.postAction { renderer.police.setWantedLevel(lvl) }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Volume", color = Color.White)
                Slider(
                    value = hud.masterVolume,
                    onValueChange = { v -> renderer.audio.masterVolume = v },
                    valueRange = 0f..1f,
                    modifier = Modifier.width(200.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.saveGame() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Salvar", color = Color.White) }
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.loadGame() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Carregar", color = Color.White) }
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.paused = false; renderer.clueBoardOpen = true } },
                    modifier = Modifier.weight(1f)
                ) { Text("Pistas", color = Color(0xFF19E6FF)) }
            }

            Button(
                    onClick = { renderer.input.postAction { renderer.paintCurrentVehicle(vec, basePrice) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(vec.x, vec.y, vec.z), contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(name, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = { renderer.input.postAction { renderer.paintShopOpen = false } },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Fechar", color = Color.White)
            }
        }
    }
}

@Composable
private fun ClueBoardDialog(renderer: GameRenderer) {
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var resultText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .background(Color(0xFF141824), RoundedCornerShape(14.dp))
                .border(2.dp, Color(0xFF19E6FF), RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Quadro de Pistas — Gabriel", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Selecione as 2 pistas que ligam o esquema ao culpado:", color = Color.LightGray, fontSize = 12.sp)

            renderer.missions.clues.forEach { clue ->
                val isSel = selectedIds.contains(clue.id)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) Color(0xFF1D354A) else Color(0xFF1E2434))
                        .border(1.dp, if (isSel) Color(0xFF19E6FF) else Color.Gray, RoundedCornerShape(8.dp))
                        .clickable {
                            selectedIds = if (isSel) selectedIds - clue.id else selectedIds + clue.id
                        }
                        .padding(10.dp)
                ) {
                    Text(clue.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(clue.detail, color = Color.LightGray, fontSize = 11.sp)
                }
            }

            if (resultText != null) {
                Text(resultText!!, color = Color(0xFF39FF6A), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Volume", color = Color.White)
                Slider(
                    value = renderer.audio.masterVolume,
                    onValueChange = { v -> renderer.audio.masterVolume = v },
                    valueRange = 0f..1f,
                    modifier = Modifier.width(200.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val correct = selectedIds.contains("c1") && selectedIds.contains("c2") && selectedIds.size == 2
                        resultText = if (correct) "Conexão confirmada: Augusto Valença (Grupo Meridiano)!" else "Pistas insuficientes ou incorretas."
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Conectar Pistas") }
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.clueBoardOpen = false } },
                    modifier = Modifier.weight(1f)
                ) { Text("Fechar", color = Color.White) }
            }
        }
    }
}

@Composable
private fun PauseTestPanelDialog(hud: HudState, renderer: GameRenderer) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBB000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .background(Color(0xFF141824), RoundedCornerShape(14.dp))
                .border(2.dp, Color(0xFF19E6FF), RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Pausa & Painel de Teste (Fase 5)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Hora do dia: ${hud.clock}  |  FPS: ${hud.fps}  |  Umidade: ${(hud.wetness * 100).toInt()}%", color = Color(0xFF19E6FF), fontSize = 13.sp)

            Slider(
                value = hud.timeOfDayHours,
                onValueChange = { h -> renderer.input.postAction { renderer.dayNight.setHour(h) } },
                valueRange = 0f..23.9f
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Neblina leve", color = Color.White)
                Switch(
                    checked = hud.fogEnabled,
                    onCheckedChange = { enabled -> renderer.input.postAction { renderer.dayNight.fogEnabled = enabled } }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Chuva", color = Color.White)
                Switch(
                    checked = hud.isRaining,
                    onCheckedChange = { enabled -> renderer.input.postAction { renderer.isRaining = enabled } }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Procurado (${hud.wantedLevel})", color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (lvl in 0..5) {
                        SmallActionChip("$lvl", hud.wantedLevel == lvl) {
                            renderer.input.postAction { renderer.police.setWantedLevel(lvl) }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Volume", color = Color.White)
                Slider(
                    value = hud.masterVolume,
                    onValueChange = { v -> renderer.audio.masterVolume = v },
                    valueRange = 0f..1f,
                    modifier = Modifier.width(200.dp)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.saveGame() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Salvar", color = Color.White) }
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.loadGame() } },
                    modifier = Modifier.weight(1f)
                ) { Text("Carregar", color = Color.White) }
                OutlinedButton(
                    onClick = { renderer.input.postAction { renderer.paused = false; renderer.clueBoardOpen = true } },
                    modifier = Modifier.weight(1f)
                ) { Text("Pistas", color = Color(0xFF19E6FF)) }
            }

            Button(
                onClick = { renderer.input.postAction { renderer.paused = false } },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF39FF6A), contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Continuar", fontWeight = FontWeight.Bold)
            }
        }
    }
}
