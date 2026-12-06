package com.example.ui.screens.admin

import androidx.compose.runtime.Composable
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseHubScreen

/**
 * Unified 12-Level Enterprise Management Hub entry point.
 * Supports jumping directly to a specific assigned panel via initialPanelId.
 */
@Composable
fun AdminPanelScreen(
  repository: LivoRepository,
  initialPanelId: String? = null,
  onBackClick: () -> Unit
) {
  EnterpriseHubScreen(
    repository = repository,
    initialPanelId = initialPanelId,
    onBackClick = onBackClick
  )
}
