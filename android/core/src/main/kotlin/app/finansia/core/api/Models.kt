package app.finansia.core.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Postgres numerics arrive as "120.50", computed ones sometimes as 120.5. Both are exact here. */
object MoneySerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("Money", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: BigDecimal) = encoder.encodeString(value.toPlainString())
    override fun deserialize(decoder: Decoder): BigDecimal =
        BigDecimal((decoder as JsonDecoder).decodeJsonElement().jsonPrimitive.content)
}

object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
}

object DaySerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("Day", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

typealias Money = @Serializable(MoneySerializer::class) BigDecimal
typealias Moment = @Serializable(InstantSerializer::class) Instant
typealias Day = @Serializable(DaySerializer::class) LocalDate

@Serializable
enum class MovementType {
    @SerialName("expense") EXPENSE,
    @SerialName("income") INCOME,
    @SerialName("transfer") TRANSFER,
}

@Serializable
data class Movement(
    val id: String,
    val description: String? = null,
    val amount: Money,
    val date: Moment,
    val type: MovementType,
    val categoryName: String? = null,
    val sourceAccountId: String? = null,
    val targetAccountId: String? = null,
    val sourceAccountName: String? = null,
    val targetAccountName: String? = null,
)

@Serializable
data class Account(val id: String, val name: String, val balance: Money)

@Serializable
data class Category(
    val id: String,
    val name: String,
    val type: MovementType,
    val budget: Money? = null,
)

@Serializable
data class Goal(
    val id: String,
    val name: String,
    val targetAmount: Money,
    val currentAmount: Money,
    val targetDate: String? = null,
    /** Finansia opens an account with every goal; its balance is what the goal has saved. */
    val accountId: String? = null,
)

@Serializable
data class Tip(
    val id: String,
    val title: String,
    val fullText: String,
    val category: String? = null,
)

/** How often a recurring movement repeats. BIWEEKLY is a quincena: the 15th and the last day of the month. */
@Serializable
enum class Frequency {
    @SerialName("daily") DAILY,
    @SerialName("weekly") WEEKLY,
    @SerialName("biweekly") BIWEEKLY,
    @SerialName("monthly") MONTHLY,
    @SerialName("quarterly") QUARTERLY,
    @SerialName("semi-annually") SEMIANNUALLY,
    @SerialName("yearly") YEARLY,
}

/** A movement Finansia adds by itself on [nextRunDate]. */
@Serializable
data class Recurring(
    val id: String,
    val description: String,
    val amount: Money,
    val type: MovementType,
    val frequency: Frequency,
    val startDate: Day,
    val endDate: Day? = null,
    val nextRunDate: Day,
    val isActive: Boolean,
    val categoryName: String? = null,
    val sourceAccountId: String? = null,
    val targetAccountId: String? = null,
    val sourceAccountName: String? = null,
    val targetAccountName: String? = null,
)

data class RecurringDraft(
    val description: String,
    val amount: BigDecimal,
    val type: MovementType,
    val frequency: Frequency,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val categoryName: String?,
    val sourceAccountId: String?,
    val targetAccountId: String?,
)

@Serializable
data class TelegramStatus(
    val linked: Boolean,
    val telegramUsername: String? = null,
    val linkedAt: Moment? = null,
)

/** The bot links the chat that sends [code], by opening [url] or by hand. */
@Serializable
data class TelegramCode(
    val url: String,
    val code: String,
    val displayCode: String,
    val botUsername: String,
    val expiresAt: Moment,
)

/** What the server did with each notification the phone sent. */
@Serializable
data class ImportEvent(
    val id: String,
    val app: String? = null,
    val status: String,
    val reason: String? = null,
    val receivedAt: Moment,
    val description: String? = null,
    val amount: Money? = null,
    val type: MovementType? = null,
)

/** What the add and edit forms produce. Categories go by name because the API resolves them that way. */
data class MovementDraft(
    val description: String,
    val amount: BigDecimal,
    val date: Instant,
    val type: MovementType,
    val categoryName: String?,
    val sourceAccountId: String?,
    val targetAccountId: String?,
)

/** [budget] is per month and only for expenses. */
data class CategoryDraft(val name: String, val type: MovementType, val budget: BigDecimal?)

data class GoalDraft(val name: String, val targetAmount: BigDecimal, val targetDate: LocalDate?)

/** A bank statement the server reads into movements. */
class StatementUpload(
    val pdf: ByteArray,
    val accountId: String,
    val isCredit: Boolean,
    val comments: String?,
)
