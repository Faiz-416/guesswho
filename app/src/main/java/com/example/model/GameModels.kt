package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class HairStyle(val key: String, val label: String) {
    BOB("bob", "Bob"),
    SHORT("short", "Short"),
    BUN("bun", "Bun"),
    BALD("bald", "Bald"),
    LONG("long", "Long"),
    CURLY("curly", "Curly");

    companion object {
        fun fromKey(raw: String?): HairStyle =
            entries.firstOrNull { it.key == raw } ?: SHORT
    }
}

@Keep
@IgnoreExtraProperties
data class CharacterCard(
    val id: String = "",
    val name: String = "",
    val skinHex: String = "#E8B89A",
    val hairHex: String = "#2C2826",
    val hairStyle: String = "short",
    val glasses: Boolean = false,
    val hat: Boolean = false,
    val beard: Boolean = false,
    val smile: Boolean = true,
    val earrings: Boolean = false,
    val bgHex: String = "#ECEAE3",
    val photoPath: String = "",
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "name" to name,
        "skinHex" to skinHex,
        "hairHex" to hairHex,
        "hairStyle" to hairStyle,
        "glasses" to glasses,
        "hat" to hat,
        "beard" to beard,
        "smile" to smile,
        "earrings" to earrings,
        "bgHex" to bgHex,
        "photoPath" to photoPath,
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): CharacterCard = CharacterCard(
            id = map["id"] as? String ?: "",
            name = map["name"] as? String ?: "",
            skinHex = map["skinHex"] as? String ?: "#E8B89A",
            hairHex = map["hairHex"] as? String ?: "#2C2826",
            hairStyle = map["hairStyle"] as? String ?: "short",
            glasses = map["glasses"] as? Boolean ?: false,
            hat = map["hat"] as? Boolean ?: false,
            beard = map["beard"] as? Boolean ?: false,
            smile = map["smile"] as? Boolean ?: true,
            earrings = map["earrings"] as? Boolean ?: false,
            bgHex = map["bgHex"] as? String ?: "#ECEAE3",
            photoPath = map["photoPath"] as? String ?: "",
        )
    }
}

@Keep
@IgnoreExtraProperties
data class Deck(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorUid: String = "",
    val name: String = "",
    val characters: List<CharacterCard> = emptyList(),
    val visibility: String = "private",
    val builtIn: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val isPlayable: Boolean get() = characters.size in 12..24
    val isPublic: Boolean get() = visibility == "public"
}

enum class RoomStatus(val wire: String) {
    WAITING("waiting"),
    PICKING("picking"),
    PLAYING("playing"),
    FINISHED("finished"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): RoomStatus =
            entries.firstOrNull { it.wire == raw } ?: WAITING
    }
}

enum class WinReason(val wire: String) {
    CORRECT_GUESS("correct_guess"),
    WRONG_GUESS("wrong_guess");

    companion object {
        fun fromWire(raw: String?): WinReason? =
            entries.firstOrNull { it.wire == raw }
    }
}

@Keep
@IgnoreExtraProperties
data class OnlineRoom(
    @DocumentId val roomCode: String = "",
    val p1Uid: String = "",
    val p2Uid: String? = null,
    val memberUids: List<String> = emptyList(),
    val deckName: String = "Classic",
    val characters: List<CharacterCard> = emptyList(),
    val p1SecretId: String? = null,
    val p2SecretId: String? = null,
    val p1FlippedIds: List<String> = emptyList(),
    val p2FlippedIds: List<String> = emptyList(),
    val turnUid: String = "",
    val turnCount: Int = 1,
    val status: String = "waiting",
    val voiceChatEnabled: Boolean = true,
    val p1Muted: Boolean = false,
    val p2Muted: Boolean = false,
    val p1Speaking: Boolean = false,
    val p2Speaking: Boolean = false,
    val winnerUid: String? = null,
    val winReason: String? = null,
    val guessedCharacterId: String? = null,
    val closedByUid: String? = null,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val statusEnum: RoomStatus get() = RoomStatus.fromWire(status)
    val winReasonEnum: WinReason? get() = WinReason.fromWire(winReason)
}

@Keep
@IgnoreExtraProperties
data class RoomQuestion(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val memberUids: List<String> = emptyList(),
    val senderUid: String = "",
    val text: String = "",
    val answer: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RtcSignal(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val memberUids: List<String> = emptyList(),
    val senderUid: String = "",
    val type: String = "",
    val sdp: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class MicMode(val label: String) {
    OPEN("Open"),
    PUSH("Push");

    companion object {
        fun fromName(raw: String?): MicMode =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class AudioOutputDevice(val label: String) {
    SPEAKER("Speaker"),
    EARPIECE("Earpiece");

    companion object {
        fun fromName(raw: String?): AudioOutputDevice =
            entries.firstOrNull { it.name == raw } ?: SPEAKER
    }
}

data class SettingsState(
    val soundEffects: Boolean = true,
    val hapticFeedback: Boolean = true,
    val defaultGridColumns: Int = 3,
    val startMatchesMuted: Boolean = false,
    val micMode: MicMode = MicMode.OPEN,
    val audioOutput: AudioOutputDevice = AudioOutputDevice.SPEAKER,
    val selectedDeckId: String = ClassicDeck.ID,
)

enum class PassPlayStage {
    NONE,
    P1_PICK_SECRET,
    CURTAIN_TO_P2_PICK,
    P2_PICK_SECRET,
    CURTAIN_TO_P1_TURN,
    CURTAIN_TO_P2_TURN,
    BOARD_ACTIVE,
    RESULT,
}

data class PassPlayState(
    val stage: PassPlayStage = PassPlayStage.NONE,
    val deck: Deck = ClassicDeck.deck,
    val activePlayer: Int = 1,
    val turnCount: Int = 1,
    val p1SecretId: String = "",
    val p2SecretId: String = "",
    val p1FlippedIds: Set<String> = emptySet(),
    val p2FlippedIds: Set<String> = emptySet(),
    val guessMode: Boolean = false,
    val winnerPlayer: Int? = null,
    val winReason: WinReason? = null,
    val guessedCharacterId: String? = null,
)

object ClassicDeck {
    const val ID = "classic_builtin"

    val characters: List<CharacterCard> = listOf(
        CharacterCard("maya", "Maya", "#E8B89A", "#2C2826", "bob", glasses = false, hat = false, beard = false, smile = true, earrings = true, bgHex = "#FFEDE8"),
        CharacterCard("leo", "Leo", "#D4956A", "#3B281E", "short", glasses = true, hat = false, beard = false, smile = true, earrings = false, bgHex = "#E4F3FF"),
        CharacterCard("nora", "Nora", "#F2CCB0", "#B85432", "bun", glasses = true, hat = false, beard = false, smile = false, earrings = true, bgHex = "#ECEAE3"),
        CharacterCard("hugo", "Hugo", "#A66E4E", "#1E2022", "bald", glasses = false, hat = true, beard = true, smile = true, earrings = false, bgHex = "#E6F2EC"),
        CharacterCard("iris", "Iris", "#F5D5BE", "#D9A74A", "long", glasses = false, hat = true, beard = false, smile = true, earrings = false, bgHex = "#FFEDE8"),
        CharacterCard("omar", "Omar", "#8D583B", "#1E2022", "curly", glasses = true, hat = false, beard = true, smile = false, earrings = false, bgHex = "#E4F3FF"),
        CharacterCard("cleo", "Cleo", "#C98A63", "#2C2826", "bun", glasses = false, hat = false, beard = false, smile = true, earrings = true, bgHex = "#ECEAE3"),
        CharacterCard("jude", "Jude", "#ECC4A8", "#6A4B35", "short", glasses = false, hat = true, beard = false, smile = false, earrings = false, bgHex = "#E6F2EC"),
        CharacterCard("zara", "Zara", "#9C6444", "#1E2022", "bob", glasses = true, hat = false, beard = false, smile = true, earrings = true, bgHex = "#FFEDE8"),
        CharacterCard("milo", "Milo", "#F0C8AE", "#C85A32", "curly", glasses = false, hat = false, beard = true, smile = true, earrings = false, bgHex = "#E4F3FF"),
        CharacterCard("tessa", "Tessa", "#DDA682", "#4A3222", "long", glasses = false, hat = false, beard = false, smile = false, earrings = false, bgHex = "#ECEAE3"),
        CharacterCard("bram", "Bram", "#B57B56", "#D8D4CC", "short", glasses = true, hat = false, beard = true, smile = true, earrings = false, bgHex = "#E6F2EC"),
        CharacterCard("ruby", "Ruby", "#F4CEB6", "#C85A32", "long", glasses = true, hat = false, beard = false, smile = true, earrings = true, bgHex = "#FFEDE8"),
        CharacterCard("finn", "Finn", "#D9A07C", "#D9A74A", "short", glasses = false, hat = false, beard = false, smile = true, earrings = false, bgHex = "#E4F3FF"),
        CharacterCard("aria", "Aria", "#B27A58", "#2C2826", "curly", glasses = false, hat = true, beard = false, smile = true, earrings = true, bgHex = "#ECEAE3"),
        CharacterCard("cole", "Cole", "#E2B28E", "#1E2022", "bald", glasses = true, hat = false, beard = true, smile = false, earrings = false, bgHex = "#E6F2EC"),
        CharacterCard("ivy", "Ivy", "#F3D3BC", "#3B281E", "bob", glasses = false, hat = true, beard = false, smile = false, earrings = true, bgHex = "#FFEDE8"),
        CharacterCard("kai", "Kai", "#C78D68", "#1E2022", "short", glasses = true, hat = true, beard = false, smile = true, earrings = false, bgHex = "#E4F3FF"),
        CharacterCard("sage", "Sage", "#9E6A4B", "#D8D4CC", "bun", glasses = true, hat = false, beard = false, smile = true, earrings = false, bgHex = "#ECEAE3"),
        CharacterCard("eli", "Eli", "#EAC0A2", "#6A4B35", "curly", glasses = false, hat = false, beard = true, smile = false, earrings = false, bgHex = "#E6F2EC"),
        CharacterCard("ava", "Ava", "#A9714F", "#2C2826", "long", glasses = false, hat = false, beard = false, smile = true, earrings = true, bgHex = "#FFEDE8"),
        CharacterCard("max", "Max", "#D49B74", "#C85A32", "bald", glasses = false, hat = false, beard = true, smile = true, earrings = false, bgHex = "#E4F3FF"),
        CharacterCard("zoe", "Zoe", "#F0C9B0", "#D9A74A", "bob", glasses = true, hat = false, beard = false, smile = false, earrings = false, bgHex = "#ECEAE3"),
        CharacterCard("ben", "Ben", "#8C583A", "#1E2022", "short", glasses = false, hat = true, beard = true, smile = false, earrings = false, bgHex = "#E6F2EC"),
    )

    val deck = Deck(
        id = ID,
        userId = "builtin",
        name = "Classic",
        characters = characters,
        builtIn = true,
    )
}
