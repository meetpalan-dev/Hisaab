package com.palan.hisaab.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.palan.hisaab.R
import com.palan.hisaab.util.upiProviderOf

/** The UPI account's avatar: the UPI mark on a white disc (the logo is designed for a light background, so it reads in every theme). */
@Composable
fun UpiAvatar(modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Image(painterResource(R.drawable.ic_upi), contentDescription = "UPI", contentScale = ContentScale.Fit, modifier = Modifier.size(size).padding(size * 0.12f))
    }
}

/** A round badge with the app icon of an import source (Google Pay…), or the UPI mark if the provider isn't known. */
@Composable
fun UpiSourceBadge(sourceKey: String?, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    val provider = upiProviderOf(sourceKey)
    if (provider == null) {
        UpiAvatar(modifier, size)
        return
    }
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Image(painterResource(provider.iconRes), contentDescription = provider.label, contentScale = ContentScale.Fit, modifier = Modifier.size(size).padding(size * 0.14f))
    }
}
