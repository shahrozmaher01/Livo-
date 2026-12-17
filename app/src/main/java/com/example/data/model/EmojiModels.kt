package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class EmojiCategory(
  val key: String,
  val label: String,
  val iconEmoji: String
) {
  RECENT("RECENT", "Recent", "🕘"),
  FREQUENT("FREQUENT", "Frequent", "🔥"),
  SMILEYS("SMILEYS", "Smileys", "😀"),
  HEARTS("HEARTS", "Hearts", "❤️"),
  LOVE("LOVE", "Love", "😍"),
  HANDS("HANDS", "Hands", "👏"),
  ANIMALS("ANIMALS", "Animals", "🐱"),
  FOOD("FOOD", "Food", "🍓"),
  CELEBRATION("CELEBRATION", "Party", "🎉"),
  FLOWERS("FLOWERS", "Flowers", "🌹"),
  SPECIAL("SPECIAL", "Special", "✨"),
  CUSTOM("CUSTOM", "Custom", "💎");

  companion object {
    val pickerTabs: List<EmojiCategory> = entries.toList()
    val adminCategories: List<String> = listOf(
      "SMILEYS", "HEARTS", "LOVE", "HANDS", "ANIMALS",
      "FOOD", "CELEBRATION", "FLOWERS", "SPECIAL", "CUSTOM", "VIP", "ANIMATED"
    )
  }
}

enum class EmojiAnimationStyle {
  HEART_BURST,
  LAUGH_BOUNCE,
  LOVE_FLOATING,
  CUTE_PULSE,
  LIKE_POP,
  CLAP_SHAKE,
  KISS_SPARK,
  CELEBRATION_CONFETTI,
  FIRE_WAVE,
  SPRING_POP;

  companion object {
    fun fromRaw(raw: String?): EmojiAnimationStyle =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SPRING_POP
  }
}

/**
 * Cute kawaii animated character stickers inspired by the reference sticker pack.
 * Rendered on 100% transparent backgrounds via hardware-accelerated Compose Canvas + Lottie overlays.
 */
enum class EmojiCharacterType {
  BLOSSOM_CAT_CLAP,      // Peach-cheek mochi cat clapping amidst pink blossoms
  IDEA_MOCHI,            // Mochi character with glowing lightbulb idea above head
  CONFUSED_MOCHI,        // Head-tilting mochi with bouncing '?' marks
  COUPLE_HUG,            // Two cute mochi buddies hugging with floating hearts
  PUPPY_HEART,           // Floppy-ear white puppy holding a bouncing heart
  KITTY_PEW_HEARTS,      // Winking kitty shooting pink hearts ('pew pew')
  CRYING_MOUSE,          // Grey mouse with gushing blue waterfall tears
  PANDA_WAVE,            // Cheerful black-and-white panda waving paw
  DJ_BEAR_HEADPHONES,    // Caramel bear with headphones grooving with musical notes
  BLOW_KISS_MOCHI,       // Shy mochi blowing floating kisses
  POUT_STEAM_MOCHI,      // Puffy-cheek mochi huffing cute cartoon steam puffs
  PARTY_SKIRT_KITTY,     // Twirling white kitty in a pastel pink party skirt
  GOLDEN_PUPPY_BOUNCE,   // Happy bouncing golden puppy wagging ears
  SWEAT_AWKWARD_MOCHI,   // Awkward smile mochi with comical sweat/spiral cloud
  CHEER_JUMP_MOCHI,      // Excited jumping mochi cheering with sparkles
  PINK_HEADPHONE_KITTY   // Kitty in pastel pink cat-ear headphones vibing to music
}

data class LivoBuiltInEmojiItem(
  val emojiId: String,
  val symbol: String,
  val name: String,
  val category: EmojiCategory,
  val keywords: List<String> = emptyList(),
  val isLargeReactionSupported: Boolean = true,
  val animationStyle: EmojiAnimationStyle = EmojiAnimationStyle.SPRING_POP,
  val characterType: EmojiCharacterType? = null,
  val animationUrl: String = ""
)

@Entity(tableName = "emoji_usage_stats", primaryKeys = ["userId", "emojiId"])
data class EmojiUsageStatEntity(
  val userId: String,
  val emojiId: String,
  val emojiSymbol: String,
  val emojiName: String,
  val category: String = EmojiCategory.SMILEYS.key,
  val useCount: Int = 1,
  val lastUsedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_emoji_events")
data class RoomEmojiEventEntity(
  @PrimaryKey val eventId: String = "ee_${UUID.randomUUID().toString().replace("-", "").take(16)}",
  val roomId: String,
  val userId: String,
  val userName: String,
  val userAvatar: String = "",
  val seatIndex: Int = -1,
  val emojiId: String,
  val emojiSymbol: String,
  val emojiName: String,
  val mediaUrl: String = "",
  val animationUrl: String = "",
  val mimeType: String = "image/png",
  val isAnimated: Boolean = true,
  val animationStyle: String = EmojiAnimationStyle.SPRING_POP.name,
  val eventType: String = "ROOM_REACTION", // SEAT_REACTION, ROOM_REACTION, CHAT_EMOJI
  val eventStatus: String = "ACTIVE",       // ACTIVE, EXPIRED
  val timestamp: Long = System.currentTimeMillis(),
  val durationMs: Long = 2400L
)

object LivoEmojiCatalog {
  private const val LOTTIE_HEART_BURST = "asset://emojis/heart_burst.json"
  private const val LOTTIE_CELEBRATION = "asset://emojis/celebration_stars.json"
  private const val LOTTIE_LOVE_FLOAT = "asset://emojis/love_float.json"
  private const val LOTTIE_LAUGH_BOUNCE = "asset://emojis/laugh_bounce.json"
  private const val LOTTIE_CRY_TEARS = "asset://emojis/cry_tears.json"

  val builtInEmojis: List<LivoBuiltInEmojiItem> = listOf(
    // Cute Video-Inspired Stickers + Smileys
    LivoBuiltInEmojiItem("cute_mochi_blossom", "🌸", "Blossom Clap", EmojiCategory.SMILEYS, listOf("cute", "cat", "blossom", "clap", "mochi", "happy"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("cute_mochi_cheer", "🥳", "Cheer Jump", EmojiCategory.SMILEYS, listOf("cute", "cheer", "jump", "happy", "mochi"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("cute_mochi_idea", "💡", "Aha Idea", EmojiCategory.SMILEYS, listOf("idea", "lightbulb", "smart", "cute", "mochi"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.IDEA_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("cute_mochi_confused", "❓", "Confused?", EmojiCategory.SMILEYS, listOf("confused", "question", "hmm", "cute", "mochi"), true, EmojiAnimationStyle.CLAP_SHAKE, EmojiCharacterType.CONFUSED_MOCHI, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("cute_mochi_pout", "😤", "Hmph Pout", EmojiCategory.SMILEYS, listOf("pout", "angry", "steam", "cute", "mochi"), true, EmojiAnimationStyle.CLAP_SHAKE, EmojiCharacterType.POUT_STEAM_MOCHI, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("cute_mochi_sweat", "😅", "Awkward", EmojiCategory.SMILEYS, listOf("awkward", "sweat", "oops", "funny", "mochi"), true, EmojiAnimationStyle.LAUGH_BOUNCE, EmojiCharacterType.SWEAT_AWKWARD_MOCHI, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_laugh", "😂", "Laugh", EmojiCategory.SMILEYS, listOf("lol", "funny", "tears", "haha"), true, EmojiAnimationStyle.LAUGH_BOUNCE, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_rofl", "🤣", "ROFL", EmojiCategory.SMILEYS, listOf("rolling", "laugh", "haha"), true, EmojiAnimationStyle.LAUGH_BOUNCE, EmojiCharacterType.GOLDEN_PUPPY_BOUNCE, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_grin", "😀", "Grin", EmojiCategory.SMILEYS, listOf("happy", "smile"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.PANDA_WAVE, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_joy_smile", "😄", "Smile", EmojiCategory.SMILEYS, listOf("happy", "cheerful"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_wink", "😉", "Wink", EmojiCategory.SMILEYS, listOf("flirt", "playful"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.KITTY_PEW_HEARTS, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_cool", "😎", "Cool", EmojiCategory.SMILEYS, listOf("sunglasses", "swag", "boss"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.DJ_BEAR_HEADPHONES, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_angel", "😇", "Angel", EmojiCategory.SMILEYS, listOf("halo", "sweet"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_star_struck", "🤩", "Star Struck", EmojiCategory.SMILEYS, listOf("wow", "amazed"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_pleading", "🥺", "Pleading", EmojiCategory.SMILEYS, listOf("cute", "please", "puppy"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.PUPPY_HEART, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_teary", "🥹", "Holding Tears", EmojiCategory.SMILEYS, listOf("touched", "emotional"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.CRYING_MOUSE, LOTTIE_CRY_TEARS),
    LivoBuiltInEmojiItem("emoji_cry", "😭", "Sobbing", EmojiCategory.SMILEYS, listOf("cry", "sad", "tears", "mouse"), true, EmojiAnimationStyle.LAUGH_BOUNCE, EmojiCharacterType.CRYING_MOUSE, LOTTIE_CRY_TEARS),
    LivoBuiltInEmojiItem("emoji_shock", "😱", "OMG", EmojiCategory.SMILEYS, listOf("shock", "scream"), true, EmojiAnimationStyle.CLAP_SHAKE, EmojiCharacterType.CONFUSED_MOCHI, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_mind_blown", "🤯", "Mind Blown", EmojiCategory.SMILEYS, listOf("boom", "wow"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.IDEA_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_sleepy", "😴", "Sleepy", EmojiCategory.SMILEYS, listOf("sleep", "night"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.SWEAT_AWKWARD_MOCHI, ""),
    LivoBuiltInEmojiItem("emoji_smirk", "😏", "Smirk", EmojiCategory.SMILEYS, listOf("confident", "cool"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.POUT_STEAM_MOCHI, ""),

    // Hearts
    LivoBuiltInEmojiItem("emoji_heart", "❤️", "Heart", EmojiCategory.HEARTS, listOf("red", "love", "heart", "puppy"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.PUPPY_HEART, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_spark_heart", "💖", "Sparkling Heart", EmojiCategory.HEARTS, listOf("sparkle", "pink", "love", "kitty"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.KITTY_PEW_HEARTS, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_beating_heart", "💓", "Beating Heart", EmojiCategory.HEARTS, listOf("pulse", "heartbeat"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.PUPPY_HEART, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_two_hearts", "💕", "Two Hearts", EmojiCategory.HEARTS, listOf("double", "sweet", "couple"), true, EmojiAnimationStyle.LOVE_FLOATING, EmojiCharacterType.COUPLE_HUG, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_growing_heart", "💗", "Growing Heart", EmojiCategory.HEARTS, listOf("big", "pink"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.BLOW_KISS_MOCHI, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_arrow_heart", "💘", "Cupid Heart", EmojiCategory.HEARTS, listOf("cupid", "crush", "pew"), true, EmojiAnimationStyle.KISS_SPARK, EmojiCharacterType.KITTY_PEW_HEARTS, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_purple_heart", "💜", "Purple Heart", EmojiCategory.HEARTS, listOf("violet", "livo"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.PINK_HEADPHONE_KITTY, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_blue_heart", "💙", "Blue Heart", EmojiCategory.HEARTS, listOf("cyan", "blue"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.PUPPY_HEART, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_white_heart", "🤍", "Pure Heart", EmojiCategory.HEARTS, listOf("white", "pure"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_fire_heart", "❤️‍🔥", "Heart on Fire", EmojiCategory.HEARTS, listOf("passion", "fire"), true, EmojiAnimationStyle.FIRE_WAVE, EmojiCharacterType.KITTY_PEW_HEARTS, LOTTIE_HEART_BURST),

    // Love
    LivoBuiltInEmojiItem("emoji_love", "😍", "Love", EmojiCategory.LOVE, listOf("heart eyes", "adore", "love"), true, EmojiAnimationStyle.LOVE_FLOATING, EmojiCharacterType.KITTY_PEW_HEARTS, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_cute", "🥰", "Cute", EmojiCategory.LOVE, listOf("warm", "cute", "hearts", "blush"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_kiss", "😘", "Kiss", EmojiCategory.LOVE, listOf("kiss", "mwah", "wink"), true, EmojiAnimationStyle.KISS_SPARK, EmojiCharacterType.BLOW_KISS_MOCHI, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_hugging", "🤗", "Hug", EmojiCategory.LOVE, listOf("hug", "warm", "couple"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.COUPLE_HUG, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_kiss_mark", "💋", "Kiss Mark", EmojiCategory.LOVE, listOf("lips", "kiss"), true, EmojiAnimationStyle.KISS_SPARK, EmojiCharacterType.BLOW_KISS_MOCHI, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_blush", "😊", "Blush", EmojiCategory.LOVE, listOf("shy", "sweet"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.PARTY_SKIRT_KITTY, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_couple", "💑", "Couple Hug", EmojiCategory.LOVE, listOf("cp", "partner", "hug"), true, EmojiAnimationStyle.LOVE_FLOATING, EmojiCharacterType.COUPLE_HUG, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_love_letter", "💌", "Love Letter", EmojiCategory.LOVE, listOf("message", "romance"), true, EmojiAnimationStyle.LOVE_FLOATING, EmojiCharacterType.PUPPY_HEART, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_ring", "💍", "Ring", EmojiCategory.LOVE, listOf("marry", "diamond"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.COUPLE_HUG, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_cat_love", "😻", "Heart Cat", EmojiCategory.LOVE, listOf("cat", "love"), true, EmojiAnimationStyle.LOVE_FLOATING, EmojiCharacterType.KITTY_PEW_HEARTS, LOTTIE_HEART_BURST),

    // Hands
    LivoBuiltInEmojiItem("emoji_like", "👍", "Like", EmojiCategory.HANDS, listOf("thumbs up", "yes", "good", "like"), true, EmojiAnimationStyle.LIKE_POP, EmojiCharacterType.PANDA_WAVE, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_clap", "👏", "Clap", EmojiCategory.HANDS, listOf("applause", "bravo", "clap"), true, EmojiAnimationStyle.CLAP_SHAKE, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_heart_hands", "🫶", "Heart Hands", EmojiCategory.HANDS, listOf("love", "hands", "support"), true, EmojiAnimationStyle.HEART_BURST, EmojiCharacterType.PUPPY_HEART, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_pray", "🙏", "Thank You", EmojiCategory.HANDS, listOf("please", "thanks", "namaste"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_raised_hands", "🙌", "Hooray", EmojiCategory.HANDS, listOf("celebrate", "praise"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_ok", "👌", "OK", EmojiCategory.HANDS, listOf("perfect", "nice"), true, EmojiAnimationStyle.LIKE_POP, EmojiCharacterType.PANDA_WAVE, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_peace", "✌️", "Peace", EmojiCategory.HANDS, listOf("victory", "hi"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.PARTY_SKIRT_KITTY, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_wave", "👋", "Panda Wave", EmojiCategory.HANDS, listOf("hello", "welcome", "hi", "panda"), true, EmojiAnimationStyle.CLAP_SHAKE, EmojiCharacterType.PANDA_WAVE, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_muscle", "💪", "Strong", EmojiCategory.HANDS, listOf("power", "flex"), true, EmojiAnimationStyle.LIKE_POP, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_handshake", "🤝", "Handshake", EmojiCategory.HANDS, listOf("deal", "friend"), true, EmojiAnimationStyle.CLAP_SHAKE, EmojiCharacterType.COUPLE_HUG, LOTTIE_LOVE_FLOAT),

    // Animals (Directly Inspired by Reference Video Characters)
    LivoBuiltInEmojiItem("emoji_cat", "🐱", "Kitty Pew", EmojiCategory.ANIMALS, listOf("cat", "meow", "cute", "hearts"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.KITTY_PEW_HEARTS, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_panda", "🐼", "Waving Panda", EmojiCategory.ANIMALS, listOf("panda", "bear", "wave"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.PANDA_WAVE, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("emoji_puppy", "🐶", "Heart Puppy", EmojiCategory.ANIMALS, listOf("dog", "cute", "puppy", "heart"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.PUPPY_HEART, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("cute_golden_puppy", "🐕", "Golden Pup", EmojiCategory.ANIMALS, listOf("puppy", "dog", "bounce", "golden"), true, EmojiAnimationStyle.LAUGH_BOUNCE, EmojiCharacterType.GOLDEN_PUPPY_BOUNCE, LOTTIE_LAUGH_BOUNCE),
    LivoBuiltInEmojiItem("cute_crying_mouse", "🐭", "Cry Mouse", EmojiCategory.ANIMALS, listOf("mouse", "cry", "tears", "cute"), true, EmojiAnimationStyle.LAUGH_BOUNCE, EmojiCharacterType.CRYING_MOUSE, LOTTIE_CRY_TEARS),
    LivoBuiltInEmojiItem("cute_dj_bear", "🎧", "DJ Bear", EmojiCategory.ANIMALS, listOf("bear", "music", "headphones", "dance"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.DJ_BEAR_HEADPHONES, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("cute_pink_kitty", "🎀", "Music Kitty", EmojiCategory.ANIMALS, listOf("cat", "headphones", "pink", "music"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.PINK_HEADPHONE_KITTY, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("cute_skirt_kitty", "💃", "Party Kitty", EmojiCategory.ANIMALS, listOf("cat", "dance", "skirt", "party"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.PARTY_SKIRT_KITTY, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_bunny", "🐰", "Bunny", EmojiCategory.ANIMALS, listOf("rabbit", "cute"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_fox", "🦊", "Fox", EmojiCategory.ANIMALS, listOf("clever", "fox"), true, EmojiAnimationStyle.SPRING_POP, null, ""),
    LivoBuiltInEmojiItem("emoji_lion", "🦁", "Lion", EmojiCategory.ANIMALS, listOf("king", "lion"), true, EmojiAnimationStyle.FIRE_WAVE, null, ""),
    LivoBuiltInEmojiItem("emoji_unicorn", "🦄", "Unicorn", EmojiCategory.ANIMALS, listOf("magic", "unicorn"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_butterfly", "🦋", "Butterfly", EmojiCategory.ANIMALS, listOf("fly", "pretty"), true, EmojiAnimationStyle.LOVE_FLOATING, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_bear", "🐻", "Teddy", EmojiCategory.ANIMALS, listOf("bear", "hug"), true, EmojiAnimationStyle.CUTE_PULSE, EmojiCharacterType.DJ_BEAR_HEADPHONES, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_frog", "🐸", "Frog", EmojiCategory.ANIMALS, listOf("funny", "frog"), true, EmojiAnimationStyle.LAUGH_BOUNCE, null, LOTTIE_LAUGH_BOUNCE),

    // Food
    LivoBuiltInEmojiItem("emoji_strawberry", "🍓", "Strawberry", EmojiCategory.FOOD, listOf("berry", "sweet"), true, EmojiAnimationStyle.CUTE_PULSE, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_cake", "🍰", "Cake", EmojiCategory.FOOD, listOf("birthday", "sweet"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_coffee", "☕", "Coffee", EmojiCategory.FOOD, listOf("tea", "chai", "morning"), true, EmojiAnimationStyle.SPRING_POP, null, ""),
    LivoBuiltInEmojiItem("emoji_pizza", "🍕", "Pizza", EmojiCategory.FOOD, listOf("snack", "party"), true, EmojiAnimationStyle.SPRING_POP, null, ""),
    LivoBuiltInEmojiItem("emoji_icecream", "🍦", "Ice Cream", EmojiCategory.FOOD, listOf("cold", "sweet"), true, EmojiAnimationStyle.CUTE_PULSE, null, ""),
    LivoBuiltInEmojiItem("emoji_lollipop", "🍭", "Lollipop", EmojiCategory.FOOD, listOf("candy", "sweet"), true, EmojiAnimationStyle.CUTE_PULSE, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_chocolate", "🍫", "Chocolate", EmojiCategory.FOOD, listOf("choco", "gift"), true, EmojiAnimationStyle.HEART_BURST, null, LOTTIE_HEART_BURST),
    LivoBuiltInEmojiItem("emoji_cherries", "🍒", "Cherries", EmojiCategory.FOOD, listOf("fruit", "red"), true, EmojiAnimationStyle.SPRING_POP, null, ""),
    LivoBuiltInEmojiItem("emoji_boba", "🧋", "Bubble Tea", EmojiCategory.FOOD, listOf("boba", "drink"), true, EmojiAnimationStyle.SPRING_POP, null, ""),
    LivoBuiltInEmojiItem("emoji_watermelon", "🍉", "Watermelon", EmojiCategory.FOOD, listOf("summer", "fruit"), true, EmojiAnimationStyle.SPRING_POP, null, ""),

    // Celebration
    LivoBuiltInEmojiItem("emoji_party", "🥳", "Party Face", EmojiCategory.CELEBRATION, listOf("party", "celebrate", "birthday"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.PARTY_SKIRT_KITTY, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_confetti", "🎉", "Party Popper", EmojiCategory.CELEBRATION, listOf("congrats", "win", "celebration"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_sparkles_party", "🎊", "Confetti Ball", EmojiCategory.CELEBRATION, listOf("festive", "win"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_trophy", "🏆", "Trophy", EmojiCategory.CELEBRATION, listOf("winner", "champion", "1st"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_crown", "👑", "Crown", EmojiCategory.CELEBRATION, listOf("king", "queen", "vip"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_fireworks", "🎆", "Fireworks", EmojiCategory.CELEBRATION, listOf("boom", "night"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_balloon", "🎈", "Balloon", EmojiCategory.CELEBRATION, listOf("party", "float"), true, EmojiAnimationStyle.LOVE_FLOATING, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_gift", "🎁", "Gift Box", EmojiCategory.CELEBRATION, listOf("present", "surprise"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_medal", "🥇", "Gold Medal", EmojiCategory.CELEBRATION, listOf("first", "top"), true, EmojiAnimationStyle.LIKE_POP, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_champagne", "🥂", "Cheers", EmojiCategory.CELEBRATION, listOf("toast", "cheers"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),

    // Flowers
    LivoBuiltInEmojiItem("emoji_rose", "🌹", "Rose", EmojiCategory.FLOWERS, listOf("flower", "love", "romance"), true, EmojiAnimationStyle.LOVE_FLOATING, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_bouquet", "💐", "Bouquet", EmojiCategory.FLOWERS, listOf("flowers", "gift"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_tulip", "🌷", "Tulip", EmojiCategory.FLOWERS, listOf("pink", "spring"), true, EmojiAnimationStyle.CUTE_PULSE, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_cherry_blossom", "🌸", "Blossom", EmojiCategory.FLOWERS, listOf("sakura", "pink"), true, EmojiAnimationStyle.LOVE_FLOATING, EmojiCharacterType.BLOSSOM_CAT_CLAP, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_sunflower", "🌻", "Sunflower", EmojiCategory.FLOWERS, listOf("sun", "bright"), true, EmojiAnimationStyle.SPRING_POP, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_hibiscus", "🌺", "Hibiscus", EmojiCategory.FLOWERS, listOf("tropical", "pink"), true, EmojiAnimationStyle.CUTE_PULSE, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_lotus", "🪷", "Lotus", EmojiCategory.FLOWERS, listOf("calm", "beauty"), true, EmojiAnimationStyle.LOVE_FLOATING, null, LOTTIE_LOVE_FLOAT),
    LivoBuiltInEmojiItem("emoji_clover", "🍀", "Lucky Clover", EmojiCategory.FLOWERS, listOf("luck", "green"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),

    // Special
    LivoBuiltInEmojiItem("emoji_fire", "🔥", "Fire", EmojiCategory.SPECIAL, listOf("lit", "hot", "hype"), true, EmojiAnimationStyle.FIRE_WAVE, EmojiCharacterType.POUT_STEAM_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_sparkles", "✨", "Sparkles", EmojiCategory.SPECIAL, listOf("shine", "magic"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.IDEA_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_100", "💯", "100%", EmojiCategory.SPECIAL, listOf("perfect", "real", "top"), true, EmojiAnimationStyle.LIKE_POP, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_rocket", "🚀", "Rocket", EmojiCategory.SPECIAL, listOf("boost", "moon", "fast"), true, EmojiAnimationStyle.FIRE_WAVE, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_diamond", "💎", "Diamond", EmojiCategory.SPECIAL, listOf("luxury", "gem", "vip"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, null, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_music", "🎶", "Music Vibe", EmojiCategory.SPECIAL, listOf("song", "sing", "vibe", "dj"), true, EmojiAnimationStyle.SPRING_POP, EmojiCharacterType.DJ_BEAR_HEADPHONES, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_mic", "🎤", "Singer", EmojiCategory.SPECIAL, listOf("mic", "voice"), true, EmojiAnimationStyle.CLAP_SHAKE, EmojiCharacterType.PINK_HEADPHONE_KITTY, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_lightning", "⚡", "Lightning", EmojiCategory.SPECIAL, listOf("fast", "energy"), true, EmojiAnimationStyle.FIRE_WAVE, EmojiCharacterType.IDEA_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_star", "🌟", "Star", EmojiCategory.SPECIAL, listOf("superstar", "glow"), true, EmojiAnimationStyle.CELEBRATION_CONFETTI, EmojiCharacterType.CHEER_JUMP_MOCHI, LOTTIE_CELEBRATION),
    LivoBuiltInEmojiItem("emoji_rainbow", "🌈", "Rainbow", EmojiCategory.SPECIAL, listOf("color", "happy"), true, EmojiAnimationStyle.LOVE_FLOATING, EmojiCharacterType.COUPLE_HUG, LOTTIE_LOVE_FLOAT)
  )

  val cuteAnimatedShowcase: List<LivoBuiltInEmojiItem> by lazy {
    builtInEmojis.filter { it.characterType != null }.distinctBy { it.characterType }
  }

  fun findByIdOrSymbol(emojiId: String?, symbol: String? = null): LivoBuiltInEmojiItem? {
    if (!emojiId.isNullOrBlank()) {
      builtInEmojis.firstOrNull { it.emojiId == emojiId }?.let { return it }
    }
    if (!symbol.isNullOrBlank()) {
      builtInEmojis.firstOrNull { it.symbol == symbol.trim() }?.let { return it }
    }
    return null
  }

  fun characterTypeFor(emojiId: String?, symbol: String? = null): EmojiCharacterType? =
    findByIdOrSymbol(emojiId, symbol)?.characterType

  fun inferAnimationStyle(symbol: String, category: String = "", isAnimated: Boolean = false): EmojiAnimationStyle {
    builtInEmojis.firstOrNull { it.symbol == symbol.trim() }?.let { return it.animationStyle }
    return when (category.uppercase()) {
      "HEARTS" -> EmojiAnimationStyle.HEART_BURST
      "LOVE" -> EmojiAnimationStyle.LOVE_FLOATING
      "HANDS" -> EmojiAnimationStyle.CLAP_SHAKE
      "CELEBRATION", "SPECIAL", "VIP" -> EmojiAnimationStyle.CELEBRATION_CONFETTI
      "FUNNY", "HAPPY" -> EmojiAnimationStyle.LAUGH_BOUNCE
      else -> if (isAnimated) EmojiAnimationStyle.CELEBRATION_CONFETTI else EmojiAnimationStyle.SPRING_POP
    }
  }
}
