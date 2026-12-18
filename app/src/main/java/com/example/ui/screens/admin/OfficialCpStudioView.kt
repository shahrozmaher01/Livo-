package com.example.ui.screens.admin

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.media.LivoImageProcessor
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import com.example.ui.components.AnimatedCosmeticImage
import com.example.ui.components.CompactCpProfileBadge
import com.example.ui.components.FullCpRelationshipCard
import com.example.ui.screens.enterprise.EnterpriseColors
import com.example.ui.screens.enterprise.enterpriseTextFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CP_STUDIO_SECTIONS = listOf(
  "1. Design Studio",
  "2. Levels",
  "3. Hearts",
  "4. Colors",
  "5. Backgrounds",
  "6. Frames",
  "7. Animation",
  "8. Duration",
  "9. Badges",
  "10. AI Studio"
)

@Composable
fun OfficialCpStudioView(repository: LivoRepository) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()

  val allDesigns by repository.cp.observeAllCpLevelDesigns().collectAsState(initial = emptyList())
  val allHearts by repository.cp.observeAllCpHearts().collectAsState(initial = emptyList())
  val allDrafts by repository.cp.observeAllCpCardDesigns().collectAsState(initial = emptyList())

  var selectedLevel by remember { mutableIntStateOf(1) }
  var selectedSection by remember { mutableIntStateOf(0) }

  val persistedDesign = remember(allDesigns, selectedLevel) {
    allDesigns.firstOrNull { it.level == selectedLevel }
      ?: CpLevelDesignEntity(level = selectedLevel, levelTitle = "Soulmates Lv.$selectedLevel")
  }
  var editorDesign by remember(persistedDesign) { mutableStateOf(persistedDesign) }
  val activeHeart = remember(allHearts, editorDesign.heartId) {
    allHearts.firstOrNull { it.heartId == editorDesign.heartId }
  }

  val sampleRel = remember(selectedLevel, currentUser) {
    val meName = currentUser?.nickname?.ifBlank { "Partner A" } ?: "Partner A"
    val meAvatar = currentUser?.avatarUrl.orEmpty()
    CoupleRelationshipEntity(
      relationshipId = "preview_cp_rel",
      partnerOneId = currentUser?.id ?: "p1",
      partnerOneLivoId = currentUser?.livoId ?: 10001001L,
      partnerOneName = meName,
      partnerOneAvatar = meAvatar,
      partnerTwoId = "p2",
      partnerTwoLivoId = 10001002L,
      partnerTwoName = "Partner B",
      partnerTwoAvatar = "",
      relationshipTitle = "Soulmates",
      status = "ACTIVE",
      coupleLevel = selectedLevel,
      anniversaryAt = System.currentTimeMillis() - (166L * 86_400_000L)
    )
  }

  var newHeartName by remember { mutableStateOf("") }
  var newHeartAnim by remember { mutableStateOf("HEARTBEAT_GLOW") }
  var newHeartGlow by remember { mutableStateOf(true) }
  var aiPrompt by remember { mutableStateOf("") }
  var aiUpdateColors by remember { mutableStateOf(true) }
  var aiUpdateAnim by remember { mutableStateOf(true) }
  var aiUpdateHeart by remember { mutableStateOf(true) }
  var isBusy by remember { mutableStateOf(false) }
  var aiStatusText by remember { mutableStateOf<String?>(null) }

  val heartPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      isBusy = true
      val encoded = withContext(Dispatchers.IO) {
        LivoImageProcessor.processTransparentAssetToBase64(context, uri, 256, 256, 380_000, true)
      }
      isBusy = false
      encoded.onSuccess { asset ->
        val h = CpHeartEntity(
          name = newHeartName.trim().ifBlank { "Heart ${allHearts.size + 1}" },
          mediaUrl = asset.dataUri,
          mimeType = asset.mimeType,
          isAnimated = asset.isAnimated,
          glowEnabled = newHeartGlow,
          animationStyle = newHeartAnim,
          createdBy = currentUser?.nickname ?: "OFFICIAL"
        )
        val res = repository.cp.saveCpHeart(h)
        newHeartName = ""
        Toast.makeText(context, res.getOrDefault("Heart saved"), Toast.LENGTH_SHORT).show()
      }.onFailure { Toast.makeText(context, it.message ?: "Heart upload failed", Toast.LENGTH_SHORT).show() }
    }
  }

  val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val encoded = withContext(Dispatchers.IO) {
        LivoImageProcessor.processTransparentAssetToBase64(context, uri, 640, 360, 420_000, true)
      }
      encoded.onSuccess {
        editorDesign = editorDesign.copy(backgroundImageUrl = it.dataUri)
        Toast.makeText(context, "Background attached. Tap Save Level Design.", Toast.LENGTH_SHORT).show()
      }.onFailure { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_SHORT).show() }
    }
  }

  val framePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val encoded = withContext(Dispatchers.IO) {
        LivoImageProcessor.processTransparentAssetToBase64(context, uri, 320, 320, 380_000, true)
      }
      encoded.onSuccess {
        editorDesign = editorDesign.copy(frameImageUrl = it.dataUri, leftFrameUrl = it.dataUri, rightFrameUrl = it.dataUri)
        Toast.makeText(context, "Frame attached. Tap Save Level Design.", Toast.LENGTH_SHORT).show()
      }.onFailure { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_SHORT).show() }
    }
  }

  val badgeIconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      val encoded = withContext(Dispatchers.IO) {
        LivoImageProcessor.processTransparentAssetToBase64(context, uri, 200, 200, 240_000, true)
      }
      encoded.onSuccess {
        editorDesign = editorDesign.copy(badgeIconUrl = it.dataUri)
      }.onFailure { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_SHORT).show() }
    }
  }

  val aiRefPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    scope.launch {
      isBusy = true
      aiStatusText = "Analyzing reference image with Gemini..."
      val bmp = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
      }
      if (bmp == null) {
        isBusy = false
        aiStatusText = "Could not decode selected reference image."
        return@launch
      }
      val res = repository.aiStudioService.analyzeCpReferenceImage(bmp)
      bmp.recycle()
      isBusy = false
      res.onSuccess { ins ->
        val draft = CpCardDesignEntity(
          name = "${ins.name} (Lv.$selectedLevel AI)",
          targetLevel = selectedLevel,
          status = "DRAFT",
          primaryColorHex = ins.primaryColorHex,
          secondaryColorHex = ins.secondaryColorHex,
          borderColorHex = ins.borderColorHex,
          heartColorHex = ins.heartColorHex,
          glowColorHex = ins.glowColorHex,
          textColorHex = ins.textColorHex,
          backgroundColorHex = ins.backgroundColorHex,
          gradientStartHex = ins.gradientStartHex,
          gradientEndHex = ins.gradientEndHex,
          animationStyle = ins.animationStyle,
          aiPrompt = "Reference image extraction",
          aiSummary = ins.summary,
          createdBy = currentUser?.nickname ?: "OFFICIAL"
        )
        repository.cp.saveCpCardDesignDraft(draft)
        aiStatusText = "Saved AI DRAFT: ${ins.summary}"
      }.onFailure { aiStatusText = it.message ?: "AI analysis failed" }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    Text("Official CP Card Studio (Lv.1–10)", color = EnterpriseColors.GoldBright, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)

    // Level Selector Lv.1..10
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items((1..10).toList()) { lv ->
        FilterChip(
          selected = selectedLevel == lv,
          onClick = { selectedLevel = lv },
          label = { Text("Lv.$lv", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
          modifier = Modifier.testTag("cp_studio_level_chip_$lv")
        )
      }
    }

    // Live Preview Card + Compact Badge
    FullCpRelationshipCard(
      relationship = sampleRel,
      levelDesign = editorDesign,
      customHeart = activeHeart
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Compact Badge Preview:", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
      CompactCpProfileBadge(relationship = sampleRel, levelDesign = editorDesign)
    }

    // 10 Section Tabs
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(CP_STUDIO_SECTIONS.indices.toList()) { idx ->
        FilterChip(
          selected = selectedSection == idx,
          onClick = { selectedSection = idx },
          label = { Text(CP_STUDIO_SECTIONS[idx], fontSize = 11.sp) },
          modifier = Modifier.testTag("cp_studio_section_tab_$idx")
        )
      }
    }

    Card(
      colors = CardDefaults.cardColors(containerColor = EnterpriseColors.SurfaceCard),
      border = BorderStroke(0.9.dp, EnterpriseColors.GoldBorder),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (selectedSection) {
          0, 1 -> { // Design Studio & Level Management
            OutlinedTextField(
              value = editorDesign.levelTitle,
              onValueChange = { editorDesign = editorDesign.copy(levelTitle = it) },
              label = { Text("Lv.$selectedLevel Title") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            Text("Editing only CP Level $selectedLevel. Other levels stay untouched.", color = EnterpriseColors.TextMuted, fontSize = 11.sp)
          }
          2 -> { // Heart Management
            OutlinedTextField(
              value = newHeartName,
              onValueChange = { newHeartName = it },
              label = { Text("New Heart Name") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            AdminSwitchRow("Heart Glow Enabled", newHeartGlow) { newHeartGlow = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = { heartPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Upload PNG/GIF Heart", fontSize = 11.5.sp) }
              if (editorDesign.heartId.isNotBlank()) {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      repository.cp.removeHeartFromLevel(selectedLevel)
                      editorDesign = editorDesign.copy(heartId = "")
                    }
                  },
                  modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Clear Lv.$selectedLevel Heart", fontSize = 11.sp) }
              }
            }
            Text("Heart Scale: ${String.format("%.2fx", editorDesign.heartScale)}", color = EnterpriseColors.TextMain, fontSize = 11.sp)
            Slider(value = editorDesign.heartScale.coerceIn(0.6f, 1.6f), onValueChange = { editorDesign = editorDesign.copy(heartScale = it) }, valueRange = 0.6f..1.6f)
            allHearts.forEach { h ->
              Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                  AnimatedCosmeticImage(mediaUrl = h.mediaUrl, contentDescription = h.name, modifier = Modifier.size(32.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(h.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                  TextButton(onClick = {
                    scope.launch {
                      repository.cp.assignHeartToLevel(h.heartId, selectedLevel, editorDesign.heartScale, editorDesign.heartOffsetY, editorDesign.heartGlowEnabled)
                      editorDesign = editorDesign.copy(heartId = h.heartId)
                    }
                  }) { Text("Assign Lv.$selectedLevel", fontSize = 10.5.sp, color = EnterpriseColors.GoldBright) }
                  TextButton(onClick = { scope.launch { repository.cp.deleteCpHeart(h.heartId) } }) {
                    Text("Del", fontSize = 10.5.sp, color = EnterpriseColors.Crimson)
                  }
                }
              }
            }
          }
          3 -> { // Color Management
            HexColorField("Primary Hex", editorDesign.primaryColorHex) { editorDesign = editorDesign.copy(primaryColorHex = it) }
            HexColorField("Secondary Hex", editorDesign.secondaryColorHex) { editorDesign = editorDesign.copy(secondaryColorHex = it) }
            HexColorField("Border Hex", editorDesign.borderColorHex) { editorDesign = editorDesign.copy(borderColorHex = it) }
            HexColorField("Heart Hex", editorDesign.heartColorHex) { editorDesign = editorDesign.copy(heartColorHex = it) }
            HexColorField("Glow Hex", editorDesign.glowColorHex) { editorDesign = editorDesign.copy(glowColorHex = it) }
            HexColorField("Gradient Start Hex", editorDesign.gradientStartHex) { editorDesign = editorDesign.copy(gradientStartHex = it) }
            HexColorField("Gradient End Hex", editorDesign.gradientEndHex) { editorDesign = editorDesign.copy(gradientEndHex = it) }
          }
          4 -> { // Background Management
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Upload Lv.$selectedLevel Background") }
              if (editorDesign.backgroundImageUrl.isNotBlank()) {
                OutlinedButton(
                  onClick = { editorDesign = editorDesign.copy(backgroundImageUrl = "") },
                  modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Clear BG") }
              }
            }
          }
          5 -> { // Frame Management
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { framePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Upload Dual CP Frame PNG/GIF") }
              if (editorDesign.frameImageUrl.isNotBlank()) {
                OutlinedButton(
                  onClick = { editorDesign = editorDesign.copy(frameImageUrl = "", leftFrameUrl = "", rightFrameUrl = "") },
                  modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Clear") }
              }
            }
          }
          6 -> { // Animation Management
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf("NONE", "SPARKLE_GLOW", "PULSE_AURA", "GOLDEN_SHIMMER", "FLOATING_HEARTS")) { style ->
                FilterChip(
                  selected = editorDesign.animationStyle == style,
                  onClick = { editorDesign = editorDesign.copy(animationStyle = style) },
                  label = { Text(style, fontSize = 10.sp) }
                )
              }
            }
            AdminSwitchRow("Sparkle Particles Enabled", editorDesign.sparkleEnabled) { editorDesign = editorDesign.copy(sparkleEnabled = it) }
            AdminSwitchRow("Heart Glow Enabled", editorDesign.heartGlowEnabled) { editorDesign = editorDesign.copy(heartGlowEnabled = it) }
          }
          7 -> { // Duration Settings
            AdminSwitchRow("Show Duration Badge", editorDesign.showDurationBadge) { editorDesign = editorDesign.copy(showDurationBadge = it) }
            OutlinedTextField(
              value = editorDesign.durationLabelPrefix,
              onValueChange = { editorDesign = editorDesign.copy(durationLabelPrefix = it) },
              label = { Text("Prefix (optional)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
              value = editorDesign.durationLabelSuffix,
              onValueChange = { editorDesign = editorDesign.copy(durationLabelSuffix = it) },
              label = { Text("Suffix (e.g. Days)") },
              colors = enterpriseTextFieldColors(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth()
            )
          }
          8 -> { // Badge Management
            AdminSwitchRow("Enable Compact Profile DP Badge", editorDesign.compactBadgeEnabled) { editorDesign = editorDesign.copy(compactBadgeEnabled = it) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(listOf("GOLD_PILL", "HEART_CREST", "ROYAL_RIBBON")) { style ->
                FilterChip(
                  selected = editorDesign.compactBadgeStyle == style,
                  onClick = { editorDesign = editorDesign.copy(compactBadgeStyle = style) },
                  label = { Text(style, fontSize = 10.sp) }
                )
              }
            }
            Button(
              onClick = { badgeIconPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text("Upload Custom Compact Badge Icon") }
          }
          else -> { // 10. AI Design Studio & Draft Publishing
            OutlinedTextField(
              value = aiPrompt,
              onValueChange = { aiPrompt = it },
              label = { Text("AI CP Prompt (creates DRAFT only)") },
              colors = enterpriseTextFieldColors(),
              modifier = Modifier.fillMaxWidth().testTag("cp_ai_prompt_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(selected = aiUpdateColors, onClick = { aiUpdateColors = !aiUpdateColors }, label = { Text("Colors", fontSize = 10.sp) })
              FilterChip(selected = aiUpdateAnim, onClick = { aiUpdateAnim = !aiUpdateAnim }, label = { Text("Animation", fontSize = 10.sp) })
              FilterChip(selected = aiUpdateHeart, onClick = { aiUpdateHeart = !aiUpdateHeart }, label = { Text("Heart", fontSize = 10.sp) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = {
                  scope.launch {
                    isBusy = true
                    val res = repository.aiStudioService.generateCpDesignInstructions(
                      prompt = aiPrompt,
                      targetLevel = selectedLevel,
                      currentDesign = editorDesign,
                      updateColors = aiUpdateColors,
                      updateAnimation = aiUpdateAnim,
                      updateHeartStyle = aiUpdateHeart
                    )
                    isBusy = false
                    res.onSuccess { ins ->
                      val draft = CpCardDesignEntity(
                        name = ins.name,
                        targetLevel = selectedLevel,
                        status = "DRAFT",
                        primaryColorHex = ins.primaryColorHex,
                        secondaryColorHex = ins.secondaryColorHex,
                        borderColorHex = ins.borderColorHex,
                        heartColorHex = ins.heartColorHex,
                        glowColorHex = ins.glowColorHex,
                        textColorHex = ins.textColorHex,
                        backgroundColorHex = ins.backgroundColorHex,
                        gradientStartHex = ins.gradientStartHex,
                        gradientEndHex = ins.gradientEndHex,
                        animationStyle = ins.animationStyle,
                        aiPrompt = aiPrompt,
                        aiSummary = ins.summary,
                        createdBy = currentUser?.nickname ?: "OFFICIAL"
                      )
                      repository.cp.saveCpCardDesignDraft(draft)
                      aiStatusText = "Generated DRAFT '${draft.name}'. Publish below when ready."
                    }.onFailure { aiStatusText = it.message ?: "AI error" }
                  }
                },
                enabled = !isBusy && aiPrompt.isNotBlank(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Generate AI Draft", fontSize = 11.5.sp) }

              OutlinedButton(
                onClick = { aiRefPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
              ) { Text("Analyze Reference", fontSize = 11.5.sp) }
            }
            aiStatusText?.let { Text(it, color = EnterpriseColors.Sky, fontSize = 11.sp) }
            allDrafts.forEach { d ->
              Surface(shape = RoundedCornerShape(10.dp), color = EnterpriseColors.SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("${d.name} (${d.status})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("Target Lv.${d.targetLevel} • ${d.animationStyle}", color = EnterpriseColors.TextMuted, fontSize = 10.sp)
                  }
                  Button(
                    onClick = {
                      scope.launch {
                        val res = repository.cp.publishCpDesignToLevel(d.designId, selectedLevel)
                        Toast.makeText(context, res.getOrDefault("Published"), Toast.LENGTH_SHORT).show()
                      }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) { Text("Publish Lv.$selectedLevel", fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                  IconButton(onClick = { scope.launch { repository.cp.deleteCpCardDesign(d.designId) } }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete draft", tint = EnterpriseColors.Crimson)
                  }
                }
              }
            }
          }
        }

        Button(
          onClick = {
            scope.launch {
              val res = repository.cp.saveCpLevelDesign(editorDesign)
              Toast.makeText(context, res.fold({ it }, { it.message ?: "Save error" }), Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = EnterpriseColors.GoldPrimary, contentColor = Color.Black),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("cp_studio_save_level_button")
        ) {
          Text("Save CP Lv.$selectedLevel Design", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun HexColorField(
  label: String,
  colorHex: Long,
  onColorParsed: (Long) -> Unit
) {
  var text by remember(colorHex) { mutableStateOf(String.format("#%08X", colorHex)) }
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(
      modifier = Modifier
        .size(28.dp)
        .background(Color(colorHex), RoundedCornerShape(6.dp))
    )
    OutlinedTextField(
      value = text,
      onValueChange = { raw ->
        text = raw.uppercase()
        val clean = raw.trim().removePrefix("#").removePrefix("0X").removePrefix("0x")
        if (clean.length == 6 || clean.length == 8) {
          val parsed = clean.toLongOrNull(16)
          if (parsed != null) {
            onColorParsed(if (clean.length == 6) (0xFF000000L or parsed) else parsed)
          }
        }
      },
      label = { Text(label, fontSize = 11.sp) },
      colors = enterpriseTextFieldColors(),
      singleLine = true,
      modifier = Modifier.weight(1f)
    )
  }
}
