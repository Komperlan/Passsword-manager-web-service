package passwordmanager.model

import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder

import java.time.Instant
import java.util.UUID
import scala.util.Try

final case class PasswordEntry(
    id: UUID,
    service: String,
    username: String,
    password: String,
    url: Option[String],
    notes: Option[String],
    createdAt: Instant,
    updatedAt: Instant
)

final case class PasswordHistory(
    id: UUID,
    entryId: UUID,
    oldPassword: String,
    newPassword: String,
    changedAt: Instant
)

final case class CreatePasswordRequest(
    service: String,
    username: String,
    password: String,
    url: Option[String],
    notes: Option[String]
)

final case class UpdatePasswordRequest(
    service: String,
    username: String,
    password: String,
    url: Option[String],
    notes: Option[String]
)

final case class ErrorResponse(error: String)

final case class ImportResponse(imported: Int, entries: List[PasswordEntry])

final case class OldPasswordEntry(
    id: UUID,
    service: String,
    username: String,
    lastChangedAt: Instant
)

final case class StatsResponse(
    totalEntries: Int,
    uniquePasswordValues: Int,
    reusedPasswordValues: Int,
    entriesWithReusedPasswords: Int,
    oldestPasswords: List[OldPasswordEntry]
)

object JsonCodecs:
  given Encoder[Instant] = Encoder.encodeString.contramap(_.toString)

  given Decoder[Instant] =
    Decoder.decodeString.emap(value => Try(Instant.parse(value)).toEither.left.map(_.getMessage))

  given Encoder[UUID] = Encoder.encodeString.contramap(_.toString)

  given Decoder[UUID] =
    Decoder.decodeString.emap(value => Try(UUID.fromString(value)).toEither.left.map(_.getMessage))

  given Encoder[PasswordEntry] = deriveEncoder[PasswordEntry]
  given Decoder[PasswordEntry] = deriveDecoder[PasswordEntry]
  given Encoder[PasswordHistory] = deriveEncoder[PasswordHistory]
  given Decoder[PasswordHistory] = deriveDecoder[PasswordHistory]
  given Encoder[CreatePasswordRequest] = deriveEncoder[CreatePasswordRequest]
  given Decoder[CreatePasswordRequest] = deriveDecoder[CreatePasswordRequest]
  given Encoder[UpdatePasswordRequest] = deriveEncoder[UpdatePasswordRequest]
  given Decoder[UpdatePasswordRequest] = deriveDecoder[UpdatePasswordRequest]
  given Encoder[ErrorResponse] = deriveEncoder[ErrorResponse]
  given Decoder[ErrorResponse] = deriveDecoder[ErrorResponse]
  given Encoder[ImportResponse] = deriveEncoder[ImportResponse]
  given Decoder[ImportResponse] = deriveDecoder[ImportResponse]
  given Encoder[OldPasswordEntry] = deriveEncoder[OldPasswordEntry]
  given Decoder[OldPasswordEntry] = deriveDecoder[OldPasswordEntry]
  given Encoder[StatsResponse] = deriveEncoder[StatsResponse]
  given Decoder[StatsResponse] = deriveDecoder[StatsResponse]
