package com.sift.gallery.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sift.gallery.R
import com.sift.gallery.domain.model.PermissionAccessState
import com.sift.gallery.ui.theme.LocalSiftColors

@Composable
fun PermissionRequestCard(
    accessState: PermissionAccessState,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    val isDenied = accessState == PermissionAccessState.DENIED

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.heroCardBackground,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = colors.heroCardContent,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (isDenied) {
                    "Gallery access is turned off"
                } else {
                    "Allow access to your gallery"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = colors.heroCardContent
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isDenied) {
                    "SIFT needs photo and video permission to load your albums. Nothing ever leaves your device."
                } else {
                    "SIFT reads photos and videos straight from your phone using Android MediaStore. Processing stays offline and deletions always ask Android first."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.heroCardMuted
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = if (isDenied) onOpenSettings else onRequestPermission,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = if (isDenied) "Open App Settings" else "Grant Gallery Access",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
            if (isDenied) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Request Permission Again",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.heroCardContent,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PartialAccessBanner(
    onManageAccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalSiftColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.heroCardBackground,
        border = BorderStroke(1.dp, colors.subtleDivider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    tint = colors.heroCardContent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Selected media access only",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.heroCardContent
                    )
                    Text(
                        text = "Allow full access in settings to sort all albums.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroCardMuted
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
                onClick = onManageAccess,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = "Manage",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
