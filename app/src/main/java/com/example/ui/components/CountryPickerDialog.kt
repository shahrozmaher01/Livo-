package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.LivoCountries
import com.example.data.model.LivoCountry
import com.example.ui.theme.LivoViolet

@Composable
fun CountryPickerDialog(
  selectedCountryCode: String?,
  onSelectCountry: (LivoCountry) -> Unit,
  onDismiss: () -> Unit,
  showDialCode: Boolean = false
) {
  var searchQuery by remember { mutableStateOf("") }
  val filtered = remember(searchQuery) {
    LivoCountries.findByDialCodeOrQuery(searchQuery)
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .fillMaxHeight(0.78f)
        .testTag("country_picker_dialog")
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(16.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = if (showDialCode) "Select Country Code" else "Select Country",
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
          )
          IconButton(onClick = onDismiss) {
            Icon(
              Icons.Default.Close,
              contentDescription = "Close",
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search country, code, or +dial...") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("country_search_input")
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
          ) {
            Text(
              "No countries match \"$searchQuery\"",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.sp
            )
          }
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
          ) {
            items(filtered, key = { it.code }) { country ->
              val isSelected = selectedCountryCode.equals(country.code, ignoreCase = true)
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) LivoViolet.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = if (isSelected) BorderStroke(1.dp, LivoViolet) else null,
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onSelectCountry(country) }
                  .testTag("country_item_${country.code}")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                  Text(country.flag, fontSize = 22.sp)
                  Spacer(modifier = Modifier.width(12.dp))
                  Text(
                    country.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                  )
                  Text(
                    text = if (showDialCode) "${country.dialCode} (${country.code})" else country.code,
                    color = if (showDialCode) LivoViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (showDialCode) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 12.sp
                  )
                  if (isSelected) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                      Icons.Default.CheckCircle,
                      contentDescription = "Selected",
                      tint = LivoViolet,
                      modifier = Modifier.size(18.dp)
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
