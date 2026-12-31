package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.CopyrightFooter
import com.example.ui.components.PinDotsRow
import com.example.ui.components.PinKeypad
import com.example.ui.components.VaultShieldBadge
import com.example.ui.theme.YukTubeTheme

@Composable
fun PinSetupScreen(
    isChangingPin: Boolean,
    onPinConfirmed: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var step by remember { mutableIntStateOf(1) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    val mismatchMsg = stringResource(R.string.pin_setup_error_mismatch)

    val currentPin = if (step == 1) firstPin else confirmPin

    YukTubeTheme(darkVaultMode = true) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = stringResource(
                                if (step == 1) R.string.pin_setup_step_one else R.string.pin_setup_step_two
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(modifier = Modifier.padding(24.dp))
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    VaultShieldBadge(size = 56.dp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            when {
                                step == 2 -> R.string.pin_setup_title_confirm
                                isChangingPin -> R.string.pin_change_title
                                else -> R.string.pin_setup_title_create
                            }
                        ),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(
                            when {
                                step == 2 -> R.string.pin_setup_subtitle_confirm
                                isChangingPin -> R.string.pin_change_subtitle
                                else -> R.string.pin_setup_subtitle_create
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    PinDotsRow(
                        filledCount = currentPin.length,
                        isError = errorText != null,
                        shakeTrigger = shakeTrigger,
                    )

                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.height(20.dp),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    PinKeypad(
                        onDigit = { digit ->
                            errorText = null
                            if (step == 1) {
                                if (firstPin.length < 4) {
                                    firstPin += digit
                                    if (firstPin.length == 4) {
                                        step = 2
                                    }
                                }
                            } else {
                                if (confirmPin.length < 4) {
                                    confirmPin += digit
                                    if (confirmPin.length == 4) {
                                        if (confirmPin == firstPin) {
                                            onPinConfirmed(confirmPin)
                                        } else {
                                            firstPin = ""
                                            confirmPin = ""
                                            step = 1
                                            errorText = mismatchMsg
                                            shakeTrigger += 1
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = {
                            errorText = null
                            if (step == 1) {
                                firstPin = firstPin.dropLast(1)
                            } else {
                                confirmPin = confirmPin.dropLast(1)
                            }
                        },
                    )
                    CopyrightFooter()
                }
            }
        }
    }
}
