package com.maknoon.mizan.ui.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.maknoon.mizan.R
import com.maknoon.mizan.core.designsystem.theme.MizanPalette
import com.maknoon.mizan.core.designsystem.theme.MizanTheme
import com.maknoon.mizan.core.domain.format.isolateLtr

private val SupportCardShape = RoundedCornerShape(20.dp)
private val WalletChipShape = RoundedCornerShape(12.dp)
private val WalletIconShape = RoundedCornerShape(9.dp)

/**
 * A quiet note at the very end of the dashboard's scroll, not a prompt: it never appears on top
 * of the figures, never interrupts, and never comes back as a notification. The wording carries
 * the identity from the About screen (Al-Salam, built from scratch, free, local) and the two
 * wallet marks are the real launcher icons of Jaib and Jawali, shipped as local bitmaps — the
 * app neither queries installed packages nor has an Internet permission to fetch them.
 *
 * The only action is copy-the-number on demand, so supporting the projects stays one deliberate
 * tap away and never one accidental tap away.
 */
@Composable
internal fun SupportCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // The one number the app already uses for the team; kept ASCII so a wallet accepts it when
    // pasted. Arabic-Indic digits would look right but risk being rejected by a transfer field.
    val number = stringResource(R.string.about_team_phone_number)
    val clipboardLabel = stringResource(R.string.support_number_label)
    val copiedMessage = stringResource(R.string.support_number_copied)
    val primary = MaterialTheme.colorScheme.primary

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = SupportCardShape,
        colors = CardDefaults.cardColors(
            // Quieter than a data card: a translucent panel rather than a solid surface, so the
            // eye lands on the measurements first and on this card only when scrolling down.
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        ),
    ) {
        Column {
            // A hairline in the two data colours — cyan down, pink up — is the whole decoration.
            // It echoes the budget bar without ever competing with it for attention.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                MizanPalette.DataDown.copy(alpha = 0.60f),
                                MizanPalette.DataUp.copy(alpha = 0.50f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // A hollow heart holding the brand's pearl: the same centre dot as the
                    // launcher icon, so the card belongs to Mizan rather than to a generic cause.
                    Icon(
                        painter = painterResource(R.drawable.ic_support_heart),
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.support_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Text(
                    text = stringResource(R.string.support_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.support_footer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )

                Text(
                    text = stringResource(R.string.support_wallets_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WalletChip(
                        icon = R.drawable.ic_wallet_jaib,
                        name = stringResource(R.string.support_wallet_jaib),
                        modifier = Modifier.weight(1f),
                    )
                    WalletChip(
                        icon = R.drawable.ic_wallet_jawali,
                        name = stringResource(R.string.support_wallet_jawali),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.support_number_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = isolateLtr(number),
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDirection = TextDirection.Ltr,
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = primary,
                        )
                    }
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(
                                Context.CLIPBOARD_SERVICE,
                            ) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText(clipboardLabel, number),
                            )
                            Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Text(text = stringResource(R.string.support_number_copy))
                    }
                }
            }
        }
    }
}

/** One wallet: its real icon immediately beside its name, as the brief asks. */
@Composable
private fun WalletChip(icon: Int, name: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(WalletChipShape)
            // onSurface at 5% reads as a soft recess in both the dark and the light scheme.
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            painter = painterResource(icon),
            // Decorative: the wallet name beside it is the accessible label.
            contentDescription = null,
            modifier = Modifier
                .size(36.dp)
                .clip(WalletIconShape),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
        )
    }
}

@Preview(name = "Support card — Arabic RTL", locale = "ar", showBackground = true)
@Composable
private fun SupportCardArabicPreview() {
    MizanTheme(darkTheme = true, dynamicColor = false) {
        SupportCard(modifier = Modifier.padding(16.dp))
    }
}

@Preview(name = "Support card — English", locale = "en", showBackground = true)
@Composable
private fun SupportCardEnglishPreview() {
    MizanTheme(darkTheme = true, dynamicColor = false) {
        SupportCard(modifier = Modifier.padding(16.dp))
    }
}
