package cz.mares.cbdispecer

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

@Preview(
    name = "CB Dispecer Light",
    widthDp = 412,
    heightDp = 915,
    showBackground = true
)
@Composable
fun AppLightPreview() {
    App(isPreview = true, forceDarkPreview = false)
}

@Preview(
    name = "CB Dispecer Dark",
    widthDp = 412,
    heightDp = 915,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
fun AppDarkPreview() {
    App(isPreview = true, forceDarkPreview = true)
}
