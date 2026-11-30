package com.example.ui.components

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.SensitiveActionRequest
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyberGold
import com.example.ui.theme.DeepPurpleSurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElevatedPurple
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Central Sensitive Action Confirmation Gate.
 * Never executes sensitive actions (messages, calls, location share, emergency alerts,
 * memory/data wipe, cloud uploads, smart-home toggles) without explicit user approval.
 */
@Composable
fun SensitiveActionDialog(
    request: SensitiveActionRequest,
    isPersian: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = DeepPurpleSurface,
            border = BorderStroke(1.5.dp, CyberGold.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = CyberGold,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (isPersian) "تایید عملیات حساس" else "Sensitive Action Confirmation",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedPurple,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isPersian) "نوع اقدام: ${request.type.titleFa}" else "Action: ${request.type.titleEn}",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyberGold
                        )
                        Text(
                            text = if (isPersian) request.actionDescriptionFa else request.actionDescriptionEn,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary
                        )
                        if (request.recipient.isNotBlank()) {
                            Text(
                                text = if (isPersian) "گیرنده / مقصد: ${request.recipient}" else "Recipient: ${request.recipient}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        if (request.sharedDataSummary.isNotBlank()) {
                            Text(
                                text = if (isPersian) "اطلاعات ارسالی: ${request.sharedDataSummary}" else "Data shared: ${request.sharedDataSummary}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = CrimsonAlert,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isPersian) request.impactNoteFa else request.impactNoteEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("sensitive_cancel_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.4f))
                    ) {
                        Text(if (isPersian) "لغو" else "Cancel", color = TextSecondary)
                    }
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("sensitive_confirm_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                    ) {
                        Text(if (isPersian) "تایید و اجرا" else "Confirm", color = TextPrimary)
                    }
                }
            }
        }
    }
}
