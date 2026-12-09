package com.lowlauncher.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.lowlauncher.app.data.model.AppItem
import com.lowlauncher.app.ui.theme.DarkSurface
import com.lowlauncher.app.ui.theme.DarkSurfaceElevated
import com.lowlauncher.app.ui.theme.PureWhite
import com.lowlauncher.app.ui.theme.SoftWhite
import com.lowlauncher.app.ui.theme.SubtleGray

private val DestructiveRed = Color(0xFFFF5C5C)

@Composable
fun AppActionsDialog(
    app: AppItem,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleFriction: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = DarkSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp)
            ) {
                // Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = PureWhite
                    )
                    if (app.isSystemApp) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Aplicativo do sistema",
                            style = MaterialTheme.typography.labelSmall,
                            color = SubtleGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = DarkSurfaceElevated)
                Spacer(modifier = Modifier.height(6.dp))

                ActionItemRow(
                    icon = if (app.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    label = if (app.isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                    tint = SoftWhite,
                    onClick = {
                        onToggleFavorite()
                        onDismiss()
                    }
                )

                if (!app.isWhatsApp) {
                    ActionItemRow(
                        icon = Icons.Default.Timer,
                        label = if (app.hasFrictionDelay) "Desativar pausa reflexiva" else "Ativar pausa reflexiva",
                        tint = SoftWhite,
                        onClick = {
                            onToggleFriction()
                            onDismiss()
                        }
                    )
                }

                ActionItemRow(
                    icon = Icons.Default.Info,
                    label = "Informações do aplicativo",
                    tint = SoftWhite,
                    onClick = {
                        onDismiss()
                        onOpenAppInfo()
                    }
                )

                if (!app.isSystemApp) {
                    Spacer(modifier = Modifier.height(4.dp))
                    HorizontalDivider(color = DarkSurfaceElevated)
                    Spacer(modifier = Modifier.height(4.dp))

                    ActionItemRow(
                        icon = Icons.Default.DeleteOutline,
                        label = "Desinstalar aplicativo",
                        tint = DestructiveRed,
                        onClick = {
                            onDismiss()
                            onUninstall()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionItemRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint
        )
    }
}
