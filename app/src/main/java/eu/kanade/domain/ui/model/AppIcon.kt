package eu.kanade.domain.ui.model

import androidx.annotation.DrawableRes
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.MR

enum class AppIcon(
    val aliasSuffix: String,
    val titleRes: StringResource,
    @DrawableRes val mipmapRes: Int,
) {
    DEFAULT(
        aliasSuffix = "DEFAULT",
        titleRes = MR.strings.app_icon_default,
        mipmapRes = R.mipmap.ic_launcher,
    ),
    LIGHT(
        aliasSuffix = "LIGHT",
        titleRes = MR.strings.app_icon_light,
        mipmapRes = R.mipmap.ic_launcher_light,
    ),
    DARK(
        aliasSuffix = "DARK",
        titleRes = MR.strings.app_icon_dark,
        mipmapRes = R.mipmap.ic_launcher_dark,
    ),
    MONOCHROME(
        aliasSuffix = "MONOCHROME",
        titleRes = MR.strings.app_icon_monochrome,
        mipmapRes = R.mipmap.ic_launcher_mono,
    ),
    MINIMAL_WHITE(
        aliasSuffix = "MINIMAL_WHITE",
        titleRes = MR.strings.app_icon_minimal_white,
        mipmapRes = R.mipmap.ic_launcher_minimal_white,
    ),
    MINIMAL_BLACK(
        aliasSuffix = "MINIMAL_BLACK",
        titleRes = MR.strings.app_icon_minimal_black,
        mipmapRes = R.mipmap.ic_launcher_minimal_black,
    ),
    DROPSAUCE(
        aliasSuffix = "DROPSAUCE",
        titleRes = MR.strings.app_icon_dropsauce,
        mipmapRes = R.mipmap.ic_launcher_dropsauce,
    ),
}
