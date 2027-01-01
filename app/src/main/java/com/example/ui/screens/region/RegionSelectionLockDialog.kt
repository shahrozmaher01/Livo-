package com.example.ui.screens.region

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.RegionCountry
import com.example.data.model.RegionCountryCatalog
import com.example.data.repository.LivoRepository
import com.example.ui.theme.*
import kotlinx.coroutines.launch

/**
 * One-time country selection & permanent lock flow for newly created accounts.
 * Selecting a country automatically assigns and locks its corresponding single region.
 */
@Composable
fun RegionSelectionLockDialog(
  repository: LivoRepository,
  preselectedCountryCode: String = "",
  onLocked: (RegionCountry) -> Unit
) {
  val scope = rememberCoroutineScope()
  var selectedCountry by remember {
    mutableStateOf<RegionCountry?>(RegionCountryCatalog.findCountry(preselectedCountryCode))
  }
  var searchQuery by remember { mutableStateOf("") }
  var isSubmitting by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  val filteredCountries = remember(searchQuery) {
    val q = searchQuery.trim()
    if (q.isBlank()) {
      RegionCountryCatalog.COUNTRIES.sortedBy { it.name }
    } else {
      RegionCountryCatalog.searchCountries(q, regionCodeFilter = null).sortedBy { it.name }
    }
  }

  // Mandatory one-time country selection during account creation.
  BackHandler(enabled = true) { /* Prevent dismissal before selection */ }

  Dialog(
    onDismissRequest = { /* Mandatory one-time setup */ },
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
          .padding(horizontal = 16.dp, vertical = 14.dp)
      ) {
        // Header
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .background(LivoViolet.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Default.Public, contentDescription = "Country", tint = LivoGold)
          }
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Select Your Country",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = Color.White
            )
            Text(
              text = "Choose once — your country auto-joins its region",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
          }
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
              text = "Selected once on account setup. Only the Official Owner can change it later.",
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

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search your country...", color = TextSecondary) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search country", tint = TextSecondary) },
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
            .testTag("region_lock_country_search")
        )

        Spacer(Modifier.height(10.dp))

        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f)
        ) {
          items(filteredCountries, key = { it.code }) { country ->
            val isSelected = selectedCountry?.code == country.code
            val accent = Color(country.region.accentColorHex)
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (isSelected) accent.copy(alpha = 0.22f) else Color(0xFF18142A),
              border = BorderStroke(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) accent else Color.White.copy(alpha = 0.08f)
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
                  Text(
                    text = country.name,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = country.code,
                    color = TextSecondary,
                    fontSize = 11.sp
                  )
                }
                if (isSelected) {
                  Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = accent)
                }
              }
            }
          }
        }

        Spacer(Modifier.height(12.dp))

        Button(
          onClick = {
            val country = selectedCountry ?: return@Button
            if (isSubmitting) return@Button
            isSubmitting = true
            errorMessage = null
            scope.launch {
              val res = repository.regionEngine.confirmInitialRegionAndCountry(
                regionCode = country.region.code,
                countryCode = country.code
              )
              isSubmitting = false
              res.onSuccess {
                onLocked(country)
              }.onFailure { err ->
                errorMessage = err.message ?: "Failed to save country. Please try again."
              }
            }
          },
          enabled = selectedCountry != null && !isSubmitting,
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
            Text(
              text = selectedCountry?.let { "Confirm ${it.flag} ${it.name}" } ?: "Select a Country",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }
  }
}
