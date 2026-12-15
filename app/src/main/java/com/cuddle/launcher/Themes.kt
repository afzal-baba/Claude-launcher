package com.cuddle.launcher

data class CuddleTheme(
    val name: String,
    val bgTop: Int,
    val bgBottom: Int,
    val accent: Int,
    val text: Int,
    val card: Int,
    val iconBg: Int,
    val drawerBg: Int,
    val dots: Int,
    val labelShadow: Int,
    val character: Int,
    /** 0 = circle, 1 = squircle, 2 = rounded square */
    val shape: Int,
    val dark: Boolean,
    val charAlpha: Int,
)

object Themes {
    private fun c(v: Long) = v.toInt()

    val all = listOf(
        CuddleTheme(
            "Peach Bunny", c(0xFFFFE3EC), c(0xFFFFC2D4), c(0xFFFF7A9A), c(0xFF5A3B4A), c(0xB3FFFFFF),
            c(0xFFFFFFFF), c(0xF2FFEAF1), c(0x80FFFFFF), c(0x40FFFFFF), CharacterArt.BUNNY, 0, false, 90
        ),
        CuddleTheme(
            "Honey Bear", c(0xFFFFF1D6), c(0xFFF2CFA0), c(0xFFC98F65), c(0xFF5B4030), c(0xB3FFFFFF),
            c(0xFFFFFAF0), c(0xF2FFF4E2), c(0x80FFFFFF), c(0x40FFFFFF), CharacterArt.BEAR, 1, false, 80
        ),
        CuddleTheme(
            "Lemon Chick", c(0xFFFFFBD6), c(0xFFFFE98A), c(0xFFF2A900), c(0xFF5A4A10), c(0xB3FFFFFF),
            c(0xFFFFFFFF), c(0xF2FFFBE0), c(0x80FFFFFF), c(0x40FFFFFF), CharacterArt.CHICK, 2, false, 90
        ),
        CuddleTheme(
            "Midnight Kitty", c(0xFF2A2F4F), c(0xFF4B3F72), c(0xFFFFB37A), c(0xFFF5EEFF), c(0x33FFFFFF),
            c(0x40FFFFFF), c(0xF2302A4F), c(0x40FFFFFF), c(0x80000000), CharacterArt.KITTY, 0, true, 70
        ),
        CuddleTheme(
            "Mint Cloud", c(0xFFDFF7EF), c(0xFFB5E8D5), c(0xFF3FB68B), c(0xFF24584A), c(0xB3FFFFFF),
            c(0xFFFFFFFF), c(0xF2E8FAF3), c(0x80FFFFFF), c(0x40FFFFFF), CharacterArt.CLOUD, 1, false, 90
        ),
    )
}
