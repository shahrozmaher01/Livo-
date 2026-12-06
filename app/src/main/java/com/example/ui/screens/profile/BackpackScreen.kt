package com.example.ui.screens.profile

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FrameItem
import com.example.data.repository.LivoRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun BackpackScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val currentUser by repository.currentUser.collectAsState()
  val vipInventory by repository.vip.observeVipInventory(currentUser?.id ?: "").collectAsState(initial = emptyList())
  var selectedFrameId by remember(currentUser?.equippedFrameId) { mutableStateOf(currentUser?.equippedFrameId ?: "frame_none") }
  val now = System.currentTimeMillis()

  Scaffold(
    topBar = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
      ) {
        LivoTopBar(
          title = "Backpack & VIP Items",
          onBackClick = onBackClick,
          actions = {
            LivoBrandLogo(size = 30.dp, showGlow = false)
            Spacer(modifier = Modifier.width(12.dp))
          }
        )
      }
    },
    containerColor = DarkBackground
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(14.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
        ) {
          AvatarWithFrame(
            avatarUrl = currentUser?.avatarUrl ?: "",
            frameId = if (selectedFrameId == "frame_none") null else selectedFrameId,
            size = 80.dp
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text("Active Frame Preview", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Text("Equip VIP & standard frames for rooms and rankings", color = TextTertiary, fontSize = 11.sp)
        }
      }

      if (vipInventory.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
          text = "Unlocked VIP Perks & Decorations",
          color = LivoGold,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          modifier = Modifier.align(Alignment.Start)
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          rowItems(vipInventory, key = { it.itemId }) { vipItem ->
            val expired = vipItem.expiresAt <= now
            val daysLeft = ((vipItem.expiresAt - now) / 86_400_000L).coerceAtLeast(0L)
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (vipItem.isEquipped && !expired) LivoViolet.copy(alpha = 0.25f) else DarkSurfaceCard
              ),
              border = if (vipItem.isEquipped && !expired) androidx.compose.foundation.BorderStroke(1.2.dp, LivoGold) else null,
              modifier = Modifier
                .width(134.dp)
                .clickable(enabled = !expired) {
                  coroutineScope.launch {
                    val res = repository.vip.equipVipInventoryItem(vipItem.itemId)
                    res.onSuccess {
                      if (vipItem.itemCategory == "VIP_FRAME") selectedFrameId = vipItem.itemId
                      Toast.makeText(context, "Equipped ${vipItem.itemName}", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                      Toast.makeText(context, err.message ?: "Failed", Toast.LENGTH_SHORT).show()
                    }
                  }
                }
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(10.dp)
              ) {
                Text(vipItem.previewEmoji, fontSize = 24.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(vipItem.itemName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                Text(
                  text = if (expired) "Expired" else "${daysLeft}d left",
                  color = if (expired) LivoRose else SpeakingGreen,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = if (vipItem.isEquipped && !expired) SpeakingGreen else DarkSurfaceBorder
                ) {
                  Text(
                    text = if (expired) "Locked" else if (vipItem.isEquipped) "Equipped" else "Equip",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                  )
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Text(
        text = "Standard Avatar Frames",
        color = TextPrimary,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier = Modifier.align(Alignment.Start)
      )

      Spacer(modifier = Modifier.height(8.dp))

      LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f)
      ) {
        items(repository.availableFrames) { frame ->
          val isEquipped = selectedFrameId == frame.id
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
              containerColor = if (isEquipped) LivoViolet.copy(alpha = 0.25f) else DarkSurfaceCard
            ),
            border = if (isEquipped) androidx.compose.foundation.BorderStroke(1.5.dp, LivoViolet) else null,
            modifier = Modifier
              .fillMaxWidth()
              .clickable {
                selectedFrameId = frame.id
                coroutineScope.launch {
                  repository.equipFrame(frame.id)
                  Toast.makeText(context, "Equipped ${frame.name}", Toast.LENGTH_SHORT).show()
                }
              }
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              modifier = Modifier.padding(12.dp)
            ) {
              AvatarWithFrame(
                avatarUrl = currentUser?.avatarUrl ?: "",
                frameId = if (frame.id == "frame_none") null else frame.id,
                size = 52.dp
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = frame.name,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
              )
              Text(
                text = frame.description,
                color = TextTertiary,
                fontSize = 10.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
              )
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isEquipped) SpeakingGreen else DarkSurfaceBorder
              ) {
                Text(
                  text = if (isEquipped) "Equipped" else "Equip",
                  color = if (isEquipped) Color.White else TextSecondary,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}
