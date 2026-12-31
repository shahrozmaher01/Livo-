package com.example.ui.screens.region

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.MiloRegion
import com.example.data.model.RegionCountry
import com.example.data.model.RegionCountryCatalog
import com.example.data.repository.LivoRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * Mandatory first-time Region & Country selection & permanent lock flow.
 * Users cannot dismiss or bypass until they confirm one valid (Region, Country) pair.
 */
@Composable
fun RegionSelectionLockDialog(
  repository: LivoRepository,
  preselectedCountryCode: String = "",
  onLocked: (RegionCountry) -> Unit
) {
  val scope = rememberCoroutineScope()
  var selectedRegion by remember {
    mutableStateOf<MiloRegion?>(RegionCountryCatalog.regionForCountry(preselectedCountryCode))
  }
  var selectedCountry by remember {
    mutableStateOf<RegionCountry?>(RegionCountryCatalog.findCountry(preselectedCountryCode))
  }
  var searchQuery by remember { mutableStateOf("") }
  var showConfirmStep by remember { mutableStateOf(false) }
  var isSubmitting by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  // Prevent hardware back dismissal before permanent region selection is confirmed.
  BackHandler(enabled = true) {
    when {
      showConfirmStep -> showConfirmStep = false
      selectedRegion != null -> {
        selectedRegion = null
        selectedCountry = null
        searchQuery = ""
      }
      else -> Unit
    }
  }

  Dialog(
    onDismissRequest = { /* Mandatory lock gate */ },
    properties = DialogProperties(
      dismissOnBackPress = false,
      dismissOnClickOutside = false,
      usePlatformDefaultWidth = false
    )
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xFF0A0816), Color(0xFF130F28), Color(0xFF0A0816))
          )
        )
        .windowInsetsPadding(WindowInsets.systemBars)
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp)
          .align(Alignment.Center)
          .padding(horizontal = 16.dp, vertical = 12.dp)
      ) {
        // Header
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          if (selectedRegion != null || showConfirmStep) {
            IconButton(
              onClick = {
                errorMessage = null
                if (showConfirmStep) {
                  showConfirmStep = false
                } else {
                  selectedRegion = null
                  selectedCountry = null
                  searchQuery = ""
                }
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("region_lock_back_btn")
            ) {
              Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White
              )
            }
          } else {
            Box(
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(LivoViolet.copy(alpha = 0.25f)),
              contentAlignment = Alignment.Center
            ) {
              Icon(Icons.Default.Public, contentDescription = null, tint = LivoGold)
            }
            Spacer(Modifier.width(12.dp))
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = when {
                showConfirmStep -> "Confirm & Lock Region"
                selectedRegion != null -> "Select Your Country"
                else -> "Choose Your Region"
              },
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = Color.White
            )
            Text(
              text = when {
                showConfirmStep -> "Permanent selection • Official-only changes"
                selectedRegion != null -> "${selectedRegion?.emoji} ${selectedRegion?.displayName}"
                else -> "Select 1 of 8 regions to join your community"
              },
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        // Step Indicator
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          StepPill(label = "1. Region", active = selectedRegion == null, done = selectedRegion != null, modifier = Modifier.weight(1f))
          StepPill(label = "2. Country", active = selectedRegion != null && !showConfirmStep, done = showConfirmStep, modifier = Modifier.weight(1f))
          StepPill(label = "3. Lock", active = showConfirmStep, done = false, modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))

        // Permanent lock notice banner
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFF2B1C0E),
          border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = LivoGold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
              text = "Your region & country are permanently locked after confirmation. Only the Official Owner can change it later.",
              color = Color(0xFFFFE5B4),
              fontSize = 12.sp,
              lineHeight = 16.sp
            )
          }
        }

        if (errorMessage != null) {
          Spacer(Modifier.height(8.dp))
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF3A1219),
            border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = errorMessage.orEmpty(),
              color = Color(0xFFFFB3B3),
              fontSize = 12.sp,
              modifier = Modifier.padding(10.dp)
            )
          }
        }

        Spacer(Modifier.height(12.dp))

        when {
          // Step 3: Confirmation
          showConfirmStep && selectedRegion != null && selectedCountry != null -> {
            val region = selectedRegion!!
            val country = selectedCountry!!
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1A1530),
                border = BorderStroke(1.5.dp, Color(region.accentColorHex).copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(
                  modifier = Modifier.padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally
                ) {
                  Text(country.flag, fontSize = 56.sp)
                  Spacer(Modifier.height(8.dp))
                  Text(
                    country.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                  )
                  Spacer(Modifier.height(4.dp))
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(region.accentColorHex).copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, Color(region.accentColorHex).copy(alpha = 0.55f))
                  ) {
                    Text(
                      "${region.emoji} ${region.displayName}",
                      color = Color(region.accentColorHex),
                      fontSize = 13.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                  }
                  Spacer(Modifier.height(20.dp))
                  Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .background(Color(0xFF2B1418))
                      .padding(12.dp)
                  ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF7043), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                      "Once locked, you cannot change your region or country from profile, settings, logout, reinstall, or another device.",
                      color = Color(0xFFFFD6CE),
                      fontSize = 12.sp,
                      lineHeight = 16.sp
                    )
                  }
                }
              }

              Spacer(Modifier.height(24.dp))

              Button(
                onClick = {
                  if (isSubmitting) return@Button
                  isSubmitting = true
                  errorMessage = null
                  scope.launch {
                    val res = repository.regionEngine.confirmInitialRegionAndCountry(
                      regionCode = region.code,
                      countryCode = country.code
                    )
                    isSubmitting = false
                    res.onSuccess {
                      onLocked(country)
                    }.onFailure { err ->
                      errorMessage = err.message ?: "Failed to lock region. Please try again."
                    }
                  }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LivoViolet),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(54.dp)
                  .testTag("region_lock_confirm_button")
              ) {
                if (isSubmitting) {
                  CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                  Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(8.dp))
                  Text("Confirm & Permanently Lock", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
              }
            }
          }

          // Step 2: Country list inside selected Region
          selectedRegion != null -> {
            val region = selectedRegion!!
            val filteredCountries = remember(region, searchQuery) {
              RegionCountryCatalog.searchCountries(searchQuery, region.code)
            }

            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = { Text("Search country in ${region.shortName}...", color = TextSecondary) },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF19142B),
                unfocusedContainerColor = Color(0xFF19142B),
                focusedBorderColor = Color(region.accentColorHex),
                unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("region_lock_country_search")
            )

            Spacer(Modifier.height(10.dp))

            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f)
            ) {
              items(filteredCountries, key = { it.code }) { country ->
                val isSelected = selectedCountry?.code == country.code
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = if (isSelected) Color(region.accentColorHex).copy(alpha = 0.22f) else Color(0xFF18142A),
                  border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) Color(region.accentColorHex) else Color.White.copy(alpha = 0.08f)
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable {
                      selectedCountry = country
                      errorMessage = null
                    }
                    .testTag("region_lock_country_${country.code}")
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(country.flag, fontSize = 26.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(country.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                      Text("${country.code} • ${region.displayName}", color = TextSecondary, fontSize = 11.sp)
                    }
                    if (isSelected) {
                      Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = Color(region.accentColorHex))
                    }
                  }
                }
              }
            }

            Spacer(Modifier.height(10.dp))

            Button(
              onClick = {
                if (selectedCountry != null) {
                  showConfirmStep = true
                }
              },
              enabled = selectedCountry != null,
              shape = RoundedCornerShape(16.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(region.accentColorHex)),
              modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("region_lock_continue_btn")
            ) {
              Text(
                text = selectedCountry?.let { "Continue with ${it.flag} ${it.name}" } ?: "Select a Country",
                color = Color(0xFF110D1C),
                fontWeight = FontWeight.Bold
              )
            }
          }

          // Step 1: 8 Regional Cards
          else -> {
            OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              placeholder = { Text("Search region or country (e.g. Turkey, Pakistan)...", color = TextSecondary) },
              leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF19142B),
                unfocusedContainerColor = Color(0xFF19142B),
                focusedBorderColor = LivoViolet,
                unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("region_lock_search_input")
            )

            Spacer(Modifier.height(12.dp))

            val matchingRegions = remember(searchQuery) {
              RegionCountryCatalog.searchRegions(searchQuery)
            }

            LazyVerticalGrid(
              columns = GridCells.Fixed(2),
              verticalArrangement = Arrangement.spacedBy(10.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f)
            ) {
              items(matchingRegions, key = { it.code }) { region ->
                val count = RegionCountryCatalog.countriesInRegion(region.code).size
                val accent = Color(region.accentColorHex)
                Surface(
                  shape = RoundedCornerShape(18.dp),
                  color = Color(0xFF18132B),
                  border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 124.dp)
                    .clickable {
                      selectedRegion = region
                      selectedCountry = null
                      searchQuery = ""
                      errorMessage = null
                    }
                    .testTag("region_lock_card_${region.code}")
                ) {
                  Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text(region.emoji, fontSize = 26.sp)
                      Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accent.copy(alpha = 0.18f)
                      ) {
                        Text(
                          "$count countries",
                          color = accent,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.SemiBold,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                      }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                      region.displayName,
                      color = Color.White,
                      fontWeight = FontWeight.Bold,
                      fontSize = 14.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      region.description,
                      color = TextSecondary,
                      fontSize = 11.sp,
                      lineHeight = 14.sp,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StepPill(
  label: String,
  active: Boolean,
  done: Boolean,
  modifier: Modifier = Modifier
) {
  val bg = when {
    active -> LivoViolet
    done -> Color(0xFF1F4E3D)
    else -> Color(0xFF1D1831)
  }
  val txt = when {
    active -> Color.White
    done -> Color(0xFF7AF0B8)
    else -> TextSecondary
  }
  Box(
    modifier = modifier
      .height(30.dp)
      .clip(RoundedCornerShape(999.dp))
      .background(bg),
    contentAlignment = Alignment.Center
  ) {
    Text(label, color = txt, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
  }
}
