package com.senorita.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.senorita.app.R
import com.senorita.app.data.model.MenuItem

@DrawableRes
fun menuDrawableResOrNull(menuId: String): Int? = when (menuId) {
    "menu_1" -> R.drawable.menu_1
    "menu_2" -> R.drawable.menu_2
    "menu_3" -> R.drawable.menu_3
    "menu_4" -> R.drawable.menu_4
    "menu_5" -> R.drawable.menu_5
    "menu_6" -> R.drawable.menu_6
    "menu_7" -> R.drawable.menu_7
    "menu_8" -> R.drawable.menu_8
    "menu_9" -> R.drawable.menu_9
    "menu_10" -> R.drawable.menu_10
    "menu_11" -> R.drawable.menu_11
    "menu_12" -> R.drawable.menu_12
    "menu_13" -> R.drawable.menu_13
    "menu_14" -> R.drawable.menu_14
    "menu_15" -> R.drawable.menu_15
    "menu_16" -> R.drawable.menu_16
    "menu_17" -> R.drawable.menu_17
    "menu_18" -> R.drawable.menu_18
    "menu_19" -> R.drawable.menu_19
    "menu_20" -> R.drawable.menu_20
    "menu_21" -> R.drawable.menu_21
    "menu_22" -> R.drawable.menu_22
    "menu_23" -> R.drawable.menu_23
    "menu_24" -> R.drawable.menu_24
    "menu_25" -> R.drawable.menu_25
    "menu_26" -> R.drawable.menu_26
    "menu_27" -> R.drawable.menu_27
    "menu_28" -> R.drawable.menu_28
    "menu_29" -> R.drawable.menu_29
    "menu_30" -> R.drawable.menu_30
    else -> null
}

@Composable
fun MenuItemImage(
    item: MenuItem,
    modifier: Modifier = Modifier,
    fallbackEmojiSize: TextUnit = 40.sp,
    contentScale: ContentScale = ContentScale.Crop
) {
    val drawableRes = menuDrawableResOrNull(item.id)
    if (drawableRes != null) {
        if (LocalInspectionMode.current) {
            Image(
                painter = painterResource(id = drawableRes),
                contentDescription = item.name,
                modifier = modifier,
                contentScale = contentScale
            )
        } else {
            val context = LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(drawableRes)
                    .crossfade(true)
                    .build(),
                contentDescription = item.name,
                modifier = modifier,
                contentScale = contentScale
            )
        }
    } else {
        Text(
            text = item.iconEmoji,
            fontSize = fallbackEmojiSize
        )
    }
}
