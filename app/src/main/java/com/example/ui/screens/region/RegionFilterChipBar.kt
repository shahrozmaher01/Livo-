package com.example.ui.screens.region

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MiloRegion
import com.example.data.model.RegionCountry
import com.example.data.model.RegionCountryCatalog
import com.example.ui.theme.LivoGold
import com.example.ui.theme.LivoViolet
import com.example.ui.theme.TextSecondary

/**
 * Reusable compact region + country filter bar.
 * When [lockedRegionCode] is supplied (e.g. Home screen), shows ONLY "All" and countries
 * belonging to the user's own assigned region — hiding other regions and the Regions button.
 */
@Composable
fun RegionFilterChipBar(
  selectedRegionCode: String,
  selectedCountryCode: String,
  onSelectRegion: (String) -> Unit,
  onSelectCountry: (String) -> Unit,
  onOpenRegionCenter: (() -> Unit)? = null,
  lockedRegionCode: String = "",
  modifier: Modifier = Modifier
) {
  Column(modifier = modifier.fillMaxWidth()) {
    if (lockedRegionCode.isNotBlank()) {
      val countries = RegionCountryCatalog.countriesInRegion(lockedRegionCode)
      val regionAccent = RegionCountryCatalog.findRegion(lockedRegionCode)?.let { Color(it.accentColorHex) } ?: LivoViolet
      LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        item {
          val isAll = selectedCountryCode.isBlank()
          FilterChip(
            selected = isAll,
            onClick = {
              onSelectRegion(lockedRegionCode)
              onSelectCountry("")
            },
            label = { Text("All", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = LivoViolet,
              selectedLabelColor = Color.White,
              containerColor = Color(0xFF171329),
              labelColor = TextSecondary
            ),
            border = FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = isAll,
              borderColor = Color.White.copy(alpha = 0.1f),
              selectedBorderColor = LivoViolet
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("filter_region_ALL")
          )
        }

        items(countries, key = { it.code }) { c: RegionCountry ->
          val isSel = selectedCountryCode.equals(c.code, ignoreCase = true)
          FilterChip(
            selected = isSel,
            onClick = {
              onSelectRegion(lockedRegionCode)
              onSelectCountry(if (isSel) "" else c.code)
            },
            label = { Text("${c.flag} ${c.name}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = regionAccent.copy(alpha = 0.28f),
              selectedLabelColor = Color.White,
              containerColor = Color(0xFF171329),
              labelColor = TextSecondary
            ),
            border = FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = isSel,
              borderColor = Color.White.copy(alpha = 0.1f),
              selectedBorderColor = regionAccent
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("filter_country_${c.code}")
          )
        }
      }
      return@Column
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (onOpenRegionCenter != null) {
        item {
          AssistChip(
            onClick = onOpenRegionCenter,
            leadingIcon = {
              Icon(Icons.Default.Public, contentDescription = null, tint = LivoGold, modifier = Modifier.size(16.dp))
            },
            label = { Text("Regions", color = LivoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1E1736)),
            border = BorderStroke(1.dp, LivoGold.copy(alpha = 0.45f)),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .testTag("open_region_center_chip")
          )
        }
      }

      item {
        val isAll = selectedRegionCode.isBlank()
        FilterChip(
          selected = isAll,
          onClick = {
            onSelectRegion("")
            onSelectCountry("")
          },
          label = { Text("All", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = LivoViolet,
            selectedLabelColor = Color.White,
            containerColor = Color(0xFF171329),
            labelColor = TextSecondary
          ),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("filter_region_ALL")
        )
      }

      items(RegionCountryCatalog.REGIONS, key = { it.code }) { region: MiloRegion ->
        val isSelected = selectedRegionCode.equals(region.code, ignoreCase = true)
        val accent = Color(region.accentColorHex)
        FilterChip(
          selected = isSelected,
          onClick = {
            if (isSelected) {
              onSelectRegion("")
              onSelectCountry("")
            } else {
              onSelectRegion(region.code)
              onSelectCountry("")
            }
          },
          label = { Text("${region.emoji} ${region.shortName}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.25f),
            selectedLabelColor = Color.White,
            containerColor = Color(0xFF171329),
            labelColor = TextSecondary
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = isSelected,
            borderColor = Color.White.copy(alpha = 0.1f),
            selectedBorderColor = accent
          ),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("filter_region_${region.code}")
        )
      }
    }

    if (selectedRegionCode.isNotBlank()) {
      val countries = RegionCountryCatalog.countriesInRegion(selectedRegionCode)
      if (countries.isNotEmpty()) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(top = 4.dp)
        ) {
          item {
            FilterChip(
              selected = selectedCountryCode.isBlank(),
              onClick = { onSelectCountry("") },
              label = { Text("All Countries", fontSize = 10.sp) },
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier.heightIn(min = 48.dp)
            )
          }
          items(countries, key = { it.code }) { c: RegionCountry ->
            val isSel = selectedCountryCode.equals(c.code, ignoreCase = true)
            FilterChip(
              selected = isSel,
              onClick = { onSelectCountry(if (isSel) "" else c.code) },
              label = { Text("${c.flag} ${c.name}", fontSize = 10.sp) },
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("filter_country_${c.code}")
            )
          }
        }
      }
    }
  }
}
