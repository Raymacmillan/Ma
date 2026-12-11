package dev.ma.app.content

/** A line to rest the eyes on. Originals are public domain; translations are plain and literal. */
data class Verse(val original: String, val translation: String?, val author: String)

object Verses {
    val all: List<Verse> = listOf(
        // 日本語
        Verse("古池や\n蛙飛び込む\n水の音", "An old pond.\nA frog leaps in.\nThe sound of water.", "Matsuo Bashō"),
        Verse("閑さや\n岩にしみ入る\n蝉の声", "Such stillness.\nThe cicada's voice\nsinks into the rock.", "Matsuo Bashō"),
        Verse("夏草や\n兵どもが\n夢の跡", "Summer grass.\nAll that remains\nof warriors' dreams.", "Matsuo Bashō"),
        Verse("露の世は\n露の世ながら\nさりながら", "This world of dew\nis a world of dew,\nand yet, and yet.", "Kobayashi Issa"),
        Verse("雪とけて\n村いっぱいの\n子どもかな", "The snow melts,\nand the village fills\nwith children.", "Kobayashi Issa"),
        Verse("菜の花や\n月は東に\n日は西に", "Fields of rapeseed.\nThe moon in the east,\nthe sun in the west.", "Yosa Buson"),
        Verse("春の海\n終日のたり\nのたりかな", "The spring sea,\nall day long, rising\nand falling, slowly.", "Yosa Buson"),

        // Русский
        Verse("Молчи, скрывайся и таи\nИ чувства и мечты свои.", "Be silent, keep hidden,\nyour feelings and your dreams.", "Фёдор Тютчев"),
        Verse("Мысль изречённая есть ложь.", "A thought, once spoken, is a lie.", "Фёдор Тютчев"),
        Verse("Выхожу один я на дорогу;\nСквозь туман кремнистый путь блестит.", "I walk out alone onto the road;\nthrough the mist the stony path gleams.", "Михаил Лермонтов"),
        Verse("На свете счастья нет, но есть покой и воля.", "There is no happiness in this world,\nbut there is peace, and freedom.", "Александр Пушкин"),

        // Español
        Verse("Caminante, no hay camino,\nse hace camino al andar.", "Walker, there is no road;\nthe road is made by walking.", "Antonio Machado"),
        Verse("Todo pasa y todo queda,\npero lo nuestro es pasar.", "Everything passes and everything stays,\nbut ours is to pass.", "Antonio Machado"),
        Verse("¿Qué es poesía?, dices mientras clavas\nen mi pupila tu pupila azul.", "What is poetry? you ask,\nyour blue eyes fixed on mine.", "Gustavo Adolfo Bécquer"),
        Verse("Volverán las oscuras golondrinas\nen tu balcón sus nidos a colgar.", "The dark swallows will return\nto hang their nests on your balcony.", "Gustavo Adolfo Bécquer"),

        // 棋 chess
        Verse("When you see a good move,\nlook for a better one.", null, "Emanuel Lasker"),
        Verse("Zugzwang: the position in which\nevery move makes things worse.\nSometimes the strongest move is to wait.", null, "On chess"),
        Verse("Help your pieces,\nso they can help you.", null, "Paul Morphy"),
    )

    fun random(): Verse = all.random()
}
