package dev.patrickgold.florisboard.app.settings

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import org.florisboard.lib.compose.stringRes // 🔥 QUAN TRỌNG: Dùng cái này để đa ngôn ngữ chạy chuẩn

@Composable
fun getTierDisplayName(tier: UserTier): String {
    return stringRes(when(tier) {
        UserTier.PHEN -> R.string.tier_guest
        UserTier.THUONG -> R.string.tier_standard
        UserTier.PLUS -> R.string.tier_plus
        UserTier.PRO -> R.string.tier_pro
    })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VStuSubscriptionScreen(onBack: () -> Unit) {
    val currentTier = VStuUserManager.currentTier
    val tiers = listOf(UserTier.PHEN, UserTier.THUONG, UserTier.PLUS, UserTier.PRO)
    val context = LocalContext.current

    // 🔥 GỌI KHỞI TẠO BILLING NGAY KHI VÀO MÀN HÌNH
    LaunchedEffect(Unit) {
        VStuBillingManager.initialize(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringRes(R.string.sub_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            // Card trạng thái hiện tại
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
                        )
                    )
                    .padding(24.dp)
            ) {
                Column {
                    Text(stringRes(R.string.sub_current_plan), color = Color.White, fontSize = 14.sp)
                    Text(getTierDisplayName(currentTier), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)

                    val limitText = if (currentTier.stickerLimit > 1000) stringRes(R.string.sub_unlimited) else currentTier.stickerLimit.toString()
                    val limitLabelTemplate = stringRes(R.string.sub_limit_label)
                    Text(
                        text = limitLabelTemplate.format(VStuUserManager.currentStickerCount, limitText),
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            Text(
                stringRes(R.string.sub_choose_plan),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                fontWeight = FontWeight.Bold
            )

            LazyRow(
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(tiers) { tier ->
                    TierCard(tier = tier, currentTier = currentTier)
                }
            }
        }
    }
}

@Composable
fun TierCard(tier: UserTier, currentTier: UserTier) {
    val context = LocalContext.current
    val activity = context as? Activity // 🔥 CẦN ÉP KIỂU SANG ACTIVITY ĐỂ GỌI GOOGLE PLAY

    val isCurrent = tier == currentTier
    val isDowngrade = tier.ordinal < currentTier.ordinal
    val isUpgrade = tier.ordinal > currentTier.ordinal

    // ==============================================================
    // 🔥 VSTU FIX: THAY ĐỔI HIỂN THỊ GIÁ DỰA TRÊN TRẠNG THÁI NÂNG CẤP
    // ==============================================================
    val isUpgradingPlusToPro = currentTier == UserTier.PLUS && tier == UserTier.PRO

    val price = when {
        isUpgradingPlusToPro -> stringRes(R.string.sub_price_upgrade_to_pro)
        tier == UserTier.PHEN -> stringRes(R.string.sub_price_free)
        tier == UserTier.THUONG -> stringRes(R.string.sub_price_standard)
        tier == UserTier.PLUS -> stringRes(R.string.sub_price_plus)
        tier == UserTier.PRO -> stringRes(R.string.sub_price_pro)
        else -> ""
    }

    Card(
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
            .border(
                width = if (isCurrent) 2.dp else 0.dp,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(16.dp)
            ),
        colors = CardDefaults.cardColors(
            containerColor = if(tier == UserTier.PRO) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(getTierDisplayName(tier), fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)

            // Xử lý vẽ UI giá tiền (Có thể vẽ gạch ngang giá gốc nếu cần)
            if (isUpgradingPlusToPro) {
                Text(
                    text = stringRes(R.string.sub_price_pro), // Gạch ngang giá 199k
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                    color = Color.Gray,
                    fontSize = 14.sp
                )
            }
            Text(price, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 18.sp)

            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), thickness = 0.5.dp)

            val limitDisplay = if (tier.stickerLimit > 1000) stringRes(R.string.sub_unlimited) else tier.stickerLimit.toString()
            val limitTemplate = stringRes(R.string.feature_limit)
            FeatureItem(limitTemplate.format(limitDisplay))
            FeatureItem(stringRes(if (tier == UserTier.PHEN) R.string.feature_cloud_no else R.string.feature_cloud_yes))
            FeatureItem(stringRes(if (tier.adDuration == 0 && tier != UserTier.PHEN) R.string.feature_ads_no else R.string.feature_ads_yes))
            FeatureItem(stringRes(if (tier == UserTier.PRO) R.string.feature_support_pro else R.string.feature_support_std))

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = {
                    if (isUpgrade && activity != null) {
                        val productId = when {
                            isUpgradingPlusToPro -> "upgrade_plus_to_pro"
                            tier == UserTier.PLUS -> VStuBillingManager.ID_PLUS_LIFETIME
                            tier == UserTier.PRO -> VStuBillingManager.ID_PRO_LIFETIME
                            else -> null
                        }

                        if (productId != null) {
                            VStuBillingManager.launchBillingFlow(activity, productId)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = isUpgrade,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isUpgrade) MaterialTheme.colorScheme.primary else Color.Gray
                )
            ) {
                val buttonText = when {
                    isCurrent -> stringRes(R.string.sub_action_current)
                    isDowngrade -> stringRes(R.string.sub_action_downgrade)
                    else -> stringRes(R.string.sub_action_upgrade)
                }
                Text(buttonText)
            }
        }
    }
}

@Composable
fun FeatureItem(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
