package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CardBorder
import com.example.ui.theme.DeepBlack
import com.example.ui.theme.DarkGray
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.LightGray
import com.example.ui.theme.GhostWhite

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

@Composable
fun PremiumUpsellDialog(
    onDismiss: () -> Unit,
    onUnlock: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth()
                .border(1.dp, NeonCrimson, RoundedCornerShape(32.dp))
                .clip(RoundedCornerShape(32.dp))
                .background(DarkGray)
                .testTag("premium_upsell_dialog"),
            color = DarkGray
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Drag Handle/Indicator
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(4.dp)
                        .background(NeonCrimson.copy(alpha = 0.3f), RoundedCornerShape(50))
                )
                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "LIMIT REACHED",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "UNLOCK UNLIMITED SYNTHESIS",
                    color = NeonCrimson,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Free tier nodes allow exactly 4 matrix image generations per day. Overclock your core to access infinite operations.",
                    color = Color.Gray,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Benefit List
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BenefitRow(text = "Unlimited text model inquiries")
                    BenefitRow(text = "Infinite high-res image operations")
                    BenefitRow(text = "Priority GPU generation queues")
                    BenefitRow(text = "No prompt size restrictions")
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Action Button
                Button(
                    onClick = onUnlock,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("unlock_premium_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCrimson,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "OVERCLOCK CORE",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        letterSpacing = 2.sp
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "DISMISS",
                    color = Color.Gray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(8.dp)
                )
            }
        }
    }
}

@Composable
fun SubscriptionStoreOverlay(
    onDismiss: () -> Unit,
    onPurchase: (months: Int, price: Int) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.9f))
            .clickable(enabled = true, onClick = onDismiss)
            .testTag("subscription_store_overlay"),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {} // Prevent click-through
                .background(
                    color = DarkGray,
                    shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
                )
                .border(
                    width = 1.dp,
                    color = NeonCrimson,
                    shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
                )
                .padding(top = 16.dp, start = 24.dp, end = 24.dp, bottom = 32.dp)
        ) {
            // Drag Handle
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(4.dp)
                    .background(NeonCrimson.copy(alpha = 0.3f), RoundedCornerShape(50))
                    .align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(24.dp))

            // Header Section
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "LIMIT REACHED",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "UNLOCK UNLIMITED SYNTHESIS",
                    color = NeonCrimson,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Pricing Grid (2 columns)
            var selectedTier by remember { mutableStateOf(12) }
            var selectedPrice by remember { mutableStateOf(799) }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PricingCard2(
                        title = "1 Month Access",
                        price = "₹99",
                        isSelected = selectedTier == 1,
                        isPopular = false,
                        modifier = Modifier.weight(1f),
                        onSelect = {
                            selectedTier = 1
                            selectedPrice = 99
                        }
                    )
                    PricingCard2(
                        title = "1 Year Complete",
                        price = "₹799",
                        isSelected = selectedTier == 12,
                        isPopular = true,
                        modifier = Modifier.weight(1f),
                        onSelect = {
                            selectedTier = 12
                            selectedPrice = 799
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PricingCard2(
                        title = "3 Months Access",
                        price = "₹199",
                        isSelected = selectedTier == 3,
                        isPopular = false,
                        modifier = Modifier.weight(1f),
                        onSelect = {
                            selectedTier = 3
                            selectedPrice = 199
                        }
                    )
                    PricingCard2(
                        title = "6 Months Access",
                        price = "₹499",
                        isSelected = selectedTier == 6,
                        isPopular = false,
                        modifier = Modifier.weight(1f),
                        onSelect = {
                            selectedTier = 6
                            selectedPrice = 499
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Purchase Button
            Button(
                onClick = { onPurchase(selectedTier, selectedPrice) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("initiate_membership_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonCrimson,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = "INITIATE MEMBERSHIP",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    letterSpacing = 2.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Dismiss Button
            Text(
                text = "DISMISS",
                color = Color.Gray,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onDismiss() }
                    .padding(vertical = 8.dp)
                    .testTag("dismiss_store_text")
            )
        }
    }
}

@Composable
private fun BenefitRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Icon(
            imageVector = Icons.Default.ElectricBolt,
            contentDescription = null,
            tint = NeonCrimson,
            modifier = Modifier.height(18.dp).width(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            fontFamily = FontFamily.SansSerif,
            fontSize = 14.sp,
            color = GhostWhite
        )
    }
}

@Composable
private fun PricingCard2(
    title: String,
    price: String,
    isSelected: Boolean,
    isPopular: Boolean,
    modifier: Modifier = Modifier,
    onSelect: () -> Unit
) {
    val borderColor = if (isSelected) NeonCrimson else if (isPopular) NeonCrimson.copy(alpha = 0.5f) else Color.DarkGray
    val containerBg = if (isSelected) Color.Black else DeepBlack

    Box(
        modifier = modifier
            .background(containerBg, RoundedCornerShape(16.dp))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(16.dp)
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable { onSelect() }
            .padding(16.dp)
            .testTag("pricing_card_${title.replace(" ", "_")}")
    ) {
        if (isPopular) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(NeonCrimson, RoundedCornerShape(bottomStart = 8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "BEST",
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = Color.Black
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) NeonCrimson else Color.Gray,
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = price,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 20.sp
            )
        }
    }
}
