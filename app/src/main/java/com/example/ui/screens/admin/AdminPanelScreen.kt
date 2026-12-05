package com.example.ui.screens.admin

import androidx.compose.runtime.Composable
import com.example.data.repository.LivoRepository
import com.example.ui.screens.enterprise.EnterpriseHubScreen

/**
 * Unified 12-Level Enterprise Management Hub entry point.
 * Enforces strict RBAC per panel level (L1 Official Owner down to L12 Super Coin Reseller)
 * and restricts standard users to application submission only.
 */
@Composable
fun AdminPanelScreen(
  repository: LivoRepository,
  onBackClick: () -> Unit
) {
  EnterpriseHubScreen(
    repository = repository,
    onBackClick = onBackClick
  )
}
