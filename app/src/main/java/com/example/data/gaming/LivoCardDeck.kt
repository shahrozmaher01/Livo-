package com.example.data.gaming

import kotlin.random.Random

enum class CardSuit(val symbol: String, val isRed: Boolean, val displayName: String) {
  SPADES("♠", false, "Spades"),
  HEARTS("♥", true, "Hearts"),
  DIAMONDS("♦", true, "Diamonds"),
  CLUBS("♣", false, "Clubs")
}

enum class CardRank(
  val label: String,
  val dragonTigerValue: Int,
  val teenPattiValue: Int,
  val blackjackValue: Int
) {
  TWO("2", 2, 2, 2),
  THREE("3", 3, 3, 3),
  FOUR("4", 4, 4, 4),
  FIVE("5", 5, 5, 5),
  SIX("6", 6, 6, 6),
  SEVEN("7", 7, 7, 7),
  EIGHT("8", 8, 8, 8),
  NINE("9", 9, 9, 9),
  TEN("10", 10, 10, 10),
  JACK("J", 11, 11, 10),
  QUEEN("Q", 12, 12, 10),
  KING("K", 13, 13, 10),
  ACE("A", 1, 14, 11)
}

data class PlayingCard(
  val rank: CardRank,
  val suit: CardSuit
) {
  val id: String get() = "${rank.label}${suit.name.first()}"
  val displayLabel: String get() = "${rank.label}${suit.symbol}"
  val isRed: Boolean get() = suit.isRed
}

fun createShuffledDeck(random: Random = Random.Default): List<PlayingCard> =
  buildList {
    for (suit in CardSuit.entries) {
      for (rank in CardRank.entries) {
        add(PlayingCard(rank, suit))
      }
    }
  }.shuffled(random)

// ============================================================================
// DRAGON TIGER RULES
// Standard casino rules: Ace = 1 (lowest) ... King = 13 (highest). Suits ignored.
// Dragon/Tiger win pays 2x total (1:1 profit). Tie pays 9x total (8:1 profit).
// On Tie, Dragon/Tiger bets lose 50% (half returned).
// ============================================================================
enum class DragonTigerBet(val label: String, val payoutMultiplier: String) {
  DRAGON("DRAGON", "1:1"),
  TIE("TIE", "8:1"),
  TIGER("TIGER", "1:1")
}

fun evaluateDragonTiger(dragonCard: PlayingCard, tigerCard: PlayingCard): DragonTigerBet {
  val dVal = dragonCard.rank.dragonTigerValue
  val tVal = tigerCard.rank.dragonTigerValue
  return when {
    dVal > tVal -> DragonTigerBet.DRAGON
    tVal > dVal -> DragonTigerBet.TIGER
    else -> DragonTigerBet.TIE
  }
}

fun calculateDragonTigerPayout(
  selectedSide: DragonTigerBet,
  betAmount: Long,
  outcome: DragonTigerBet
): Long = when {
  outcome == DragonTigerBet.TIE && selectedSide == DragonTigerBet.TIE -> betAmount * 9L
  outcome == DragonTigerBet.TIE -> betAmount / 2L // standard half-refund on Tie
  outcome == selectedSide -> betAmount * 2L
  else -> 0L
}

// ============================================================================
// TEEN PATTI (3-CARD) HAND EVALUATOR
// Standard Indian Teen Patti Ranking:
// 1. Trail / Trio (Three of a kind)
// 2. Pure Sequence (Straight Flush)  — A-K-Q > A-2-3 > K-Q-J ... > 4-3-2
// 3. Sequence (Straight)             — A-K-Q > A-2-3 > K-Q-J ... > 4-3-2
// 4. Color (Flush)
// 5. Pair
// 6. High Card
// ============================================================================
enum class TeenPattiHandRank(val power: Int, val displayName: String) {
  HIGH_CARD(1, "High Card"),
  PAIR(2, "Pair"),
  COLOR(3, "Color"),
  SEQUENCE(4, "Sequence"),
  PURE_SEQUENCE(5, "Pure Sequence"),
  TRAIL(6, "Trail (Trio)")
}

data class TeenPattiEvaluation(
  val rank: TeenPattiHandRank,
  val tieBreakers: List<Int>,
  val label: String
) : Comparable<TeenPattiEvaluation> {
  override fun compareTo(other: TeenPattiEvaluation): Int {
    if (rank.power != other.rank.power) {
      return rank.power.compareTo(other.rank.power)
    }
    val maxLen = maxOf(tieBreakers.size, other.tieBreakers.size)
    for (i in 0 until maxLen) {
      val a = tieBreakers.getOrElse(i) { 0 }
      val b = other.tieBreakers.getOrElse(i) { 0 }
      if (a != b) return a.compareTo(b)
    }
    return 0
  }
}

fun evaluateTeenPattiHand(cards: List<PlayingCard>): TeenPattiEvaluation {
  require(cards.size == 3) { "Teen Patti requires exactly 3 cards" }
  val sorted = cards.sortedByDescending { it.rank.teenPattiValue }
  val values = sorted.map { it.rank.teenPattiValue }
  val isFlush = cards.map { it.suit }.distinct().size == 1

  // Sequence detection (A-K-Q = 14 highest, A-2-3 = 13 second highest, K-Q-J = 12 ... 4-3-2 = 2)
  val sequenceStrength: Int? = when {
    values == listOf(14, 13, 12) -> 14 // A-K-Q
    values == listOf(14, 3, 2) -> 13   // A-2-3 (second highest in Teen Patti!)
    values[0] - values[1] == 1 && values[1] - values[2] == 1 -> values[0] - 1 // K-Q-J=12 .. 4-3-2=3
    else -> null
  }

  val counts = values.groupingBy { it }.eachCount()
  val topCardName = sorted.first().rank.label

  return when {
    counts.size == 1 -> TeenPattiEvaluation(
      rank = TeenPattiHandRank.TRAIL,
      tieBreakers = listOf(values[0]),
      label = "Trail of ${sorted[0].rank.label}s"
    )
    isFlush && sequenceStrength != null -> TeenPattiEvaluation(
      rank = TeenPattiHandRank.PURE_SEQUENCE,
      tieBreakers = listOf(sequenceStrength),
      label = "Pure Seq (${sorted.joinToString("-") { it.rank.label }})"
    )
    sequenceStrength != null -> TeenPattiEvaluation(
      rank = TeenPattiHandRank.SEQUENCE,
      tieBreakers = listOf(sequenceStrength),
      label = "Sequence (${sorted.joinToString("-") { it.rank.label }})"
    )
    isFlush -> TeenPattiEvaluation(
      rank = TeenPattiHandRank.COLOR,
      tieBreakers = values,
      label = "Color • $topCardName High"
    )
    counts.size == 2 -> {
      val pairVal = counts.entries.first { it.value == 2 }.key
      val kickerVal = counts.entries.first { it.value == 1 }.key
      val pairLabel = sorted.first { it.rank.teenPattiValue == pairVal }.rank.label
      TeenPattiEvaluation(
        rank = TeenPattiHandRank.PAIR,
        tieBreakers = listOf(pairVal, kickerVal),
        label = "Pair of ${pairLabel}s"
      )
    }
    else -> TeenPattiEvaluation(
      rank = TeenPattiHandRank.HIGH_CARD,
      tieBreakers = values,
      label = "$topCardName High"
    )
  }
}

// ============================================================================
// BLACKJACK RULES
// ============================================================================
fun evaluateBlackjackTotal(hand: List<PlayingCard>): Int {
  var total = hand.sumOf { it.rank.blackjackValue }
  var aces = hand.count { it.rank == CardRank.ACE }
  while (total > 21 && aces > 0) {
    total -= 10
    aces--
  }
  return total
}

fun isBlackjack(hand: List<PlayingCard>): Boolean =
  hand.size == 2 && evaluateBlackjackTotal(hand) == 21

// ============================================================================
// ROULETTE (EUROPEAN SINGLE-ZERO)
// ============================================================================
object RouletteRules {
  val WHEEL_NUMBERS = listOf(
    0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
    5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
  )

  val RED_NUMBERS = setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)

  fun isRed(number: Int): Boolean = number in RED_NUMBERS
  fun isBlack(number: Int): Boolean = number != 0 && number !in RED_NUMBERS

  enum class BetType(val label: String, val payoutMultiplier: Int) {
    RED("RED", 2),
    BLACK("BLACK", 2),
    EVEN("EVEN", 2),
    ODD("ODD", 2),
    LOW("1–18", 2),
    HIGH("19–36", 2),
    DOZEN_1("1st 12", 3),
    DOZEN_2("2nd 12", 3),
    DOZEN_3("3rd 12", 3),
    ZERO("0", 36),
    SINGLE("NUMBER", 36)
  }

  fun calculatePayout(
    betType: BetType,
    singleNumber: Int?,
    betAmount: Long,
    winningNumber: Int
  ): Long {
    val hit = when (betType) {
      BetType.RED -> isRed(winningNumber)
      BetType.BLACK -> isBlack(winningNumber)
      BetType.EVEN -> winningNumber != 0 && winningNumber % 2 == 0
      BetType.ODD -> winningNumber % 2 == 1
      BetType.LOW -> winningNumber in 1..18
      BetType.HIGH -> winningNumber in 19..36
      BetType.DOZEN_1 -> winningNumber in 1..12
      BetType.DOZEN_2 -> winningNumber in 13..24
      BetType.DOZEN_3 -> winningNumber in 25..36
      BetType.ZERO -> winningNumber == 0
      BetType.SINGLE -> singleNumber != null && winningNumber == singleNumber
    }
    return if (hit) betAmount * betType.payoutMultiplier else 0L
  }
}

// ============================================================================
// SLOT MACHINE & LUCKY WHEEL
// ============================================================================
enum class SlotSymbol(val glyph: String, val label: String, val tripleMultiplier: Double) {
  CROWN("👑", "Crown", 15.0),
  SEVEN("7️⃣", "Lucky 7", 10.0),
  DIAMOND("💎", "Diamond", 6.0),
  BELL("🔔", "Bell", 4.0),
  STAR("⭐", "Star", 3.0),
  CHERRY("🍒", "Cherry", 2.5)
}

fun spinSlotSymbol(random: Random = Random.Default): SlotSymbol {
  val roll = random.nextInt(100)
  return when {
    roll < 6 -> SlotSymbol.CROWN
    roll < 15 -> SlotSymbol.SEVEN
    roll < 28 -> SlotSymbol.DIAMOND
    roll < 48 -> SlotSymbol.BELL
    roll < 72 -> SlotSymbol.STAR
    else -> SlotSymbol.CHERRY
  }
}

fun evaluateSlotCenterPayline(line: List<SlotSymbol>, betAmount: Long): Pair<Long, String> {
  if (line.size < 3) return 0L to "No Match"
  val (a, b, c) = line
  return when {
    a == b && b == c -> {
      val win = (betAmount * a.tripleMultiplier).toLong()
      win to "JACKPOT! 3× ${a.label} (${a.tripleMultiplier}x)"
    }
    a == b || b == c || a == c -> {
      val matched = if (a == b || a == c) a else b
      val win = (betAmount * 1.5).toLong()
      win to "WIN! Pair of ${matched.label} (1.5x)"
    }
    else -> 0L to "Try Again!"
  }
}

data class WheelSector(
  val label: String,
  val multiplier: Double,
  val colorHex: Long,
  val weight: Int
)

object LuckyWheelRules {
  val SECTORS = listOf(
    WheelSector("0x", 0.0, 0xFF1F1B2E, 18),
    WheelSector("1.5x", 1.5, 0xFF7C3AED, 16),
    WheelSector("0.5x", 0.5, 0xFF311B4F, 15),
    WheelSector("2x", 2.0, 0xFFB91C1C, 14),
    WheelSector("1x", 1.0, 0xFF4C1D95, 14),
    WheelSector("3x", 3.0, 0xFFD97706, 9),
    WheelSector("0.5x", 0.5, 0xFF2E1065, 10),
    WheelSector("5x", 5.0, 0xFFDC2626, 6),
    WheelSector("10x", 10.0, 0xFFF59E0B, 3),
    WheelSector("20x", 20.0, 0xFF9333EA, 1)
  )

  fun pickSectorIndex(random: Random = Random.Default): Int {
    val totalWeight = SECTORS.sumOf { it.weight }
    var target = random.nextInt(totalWeight)
    SECTORS.forEachIndexed { idx, sector ->
      target -= sector.weight
      if (target < 0) return idx
    }
    return 0
  }
}
