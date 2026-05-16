package passwordmanager.service

import cats.effect.Clock
import cats.effect.Sync
import cats.syntax.either.*
import cats.syntax.flatMap.*
import cats.syntax.functor.*
import cats.syntax.traverse.*
import passwordmanager.csv.CsvCodec
import passwordmanager.model.AppError
import passwordmanager.model.CreatePasswordRequest
import passwordmanager.model.ImportResponse
import passwordmanager.model.OldPasswordEntry
import passwordmanager.model.PasswordEntry
import passwordmanager.model.PasswordHistory
import passwordmanager.model.SearchCriteria
import passwordmanager.model.SearchField
import passwordmanager.model.SearchMode
import passwordmanager.model.StatsResponse
import passwordmanager.model.UpdatePasswordRequest
import passwordmanager.storage.PasswordRepository

import java.time.Instant
import java.util.Locale
import java.util.UUID

final class PasswordService[F[_]: Sync: Clock](repository: PasswordRepository[F]):
  import PasswordService.NormalizedInput

  def create(request: CreatePasswordRequest): F[Either[AppError, PasswordEntry]] =
    normalize(request) match
      case Left(error) => Sync[F].pure(error.asLeft)
      case Right(input) =>
        for
          now <- Clock[F].realTimeInstant
          id <- Sync[F].delay(UUID.randomUUID())
          entry <- repository.create(toEntry(id, input, now, now))
        yield entry.asRight

  def get(id: UUID): F[Either[AppError, PasswordEntry]] =
    repository.get(id).map(_.toRight(AppError.NotFound(id)))

  def list(criteria: SearchCriteria): F[Either[AppError, List[PasswordEntry]]] =
    repository.list.map(entries => entries.filter(matches(_, criteria)).asRight)

  def update(id: UUID, request: UpdatePasswordRequest): F[Either[AppError, PasswordEntry]] =
    normalize(request) match
      case Left(error) => Sync[F].pure(error.asLeft)
      case Right(input) =>
        repository.get(id).flatMap {
          case None => Sync[F].pure(AppError.NotFound(id).asLeft)
          case Some(existing) =>
            for
              now <- Clock[F].realTimeInstant
              historyId <- Sync[F].delay(UUID.randomUUID())
              history =
                Option.when(existing.password != input.password)(
                  PasswordHistory(historyId, id, existing.password, input.password, now)
                )
              updated = toEntry(id, input, existing.createdAt, now)
              saved <- repository.update(updated, history)
            yield saved.toRight(AppError.NotFound(id))
        }

  def delete(id: UUID): F[Either[AppError, Unit]] =
    repository.delete(id).map {
      case true  => ().asRight
      case false => AppError.NotFound(id).asLeft
    }

  def history(id: UUID): F[Either[AppError, List[PasswordHistory]]] =
    repository.get(id).flatMap {
      case None    => Sync[F].pure(AppError.NotFound(id).asLeft)
      case Some(_) => repository.history(id).map(_.asRight)
    }

  def stats(oldestLimit: Int): F[Either[AppError, StatsResponse]] =
    repository.list.map { entries =>
      val groups = entries.groupBy(_.password)
      val reusedGroups = groups.values.filter(_.size > 1).toList
      val safeLimit = oldestLimit.max(0).min(100)
      val oldest = entries
        .sortBy(_.updatedAt.toEpochMilli)
        .take(safeLimit)
        .map(entry => OldPasswordEntry(entry.id, entry.service, entry.username, entry.updatedAt))

      StatsResponse(
        totalEntries = entries.size,
        uniquePasswordValues = groups.size,
        reusedPasswordValues = reusedGroups.size,
        entriesWithReusedPasswords = reusedGroups.map(_.size).sum,
        oldestPasswords = oldest
      ).asRight
    }

  def importCsv(csv: String): F[Either[AppError, ImportResponse]] =
    CsvCodec.decode(csv) match
      case Left(error) => Sync[F].pure(AppError.Csv(error).asLeft)
      case Right(requests) =>
        requests.traverse(request => normalize(request)) match
          case Left(error) => Sync[F].pure(error.asLeft)
          case Right(inputs) =>
            for
              now <- Clock[F].realTimeInstant
              entries <- inputs.traverse { input =>
                Sync[F].delay(UUID.randomUUID()).map(id => toEntry(id, input, now, now))
              }
              saved <- repository.createMany(entries)
            yield ImportResponse(saved.size, saved).asRight

  def exportCsv: F[String] =
    repository.list.map(CsvCodec.encode)

  private def normalize(request: CreatePasswordRequest): Either[AppError, NormalizedInput] =
    normalize(request.service, request.username, request.password, request.url, request.notes)

  private def normalize(request: UpdatePasswordRequest): Either[AppError, NormalizedInput] =
    normalize(request.service, request.username, request.password, request.url, request.notes)

  private def normalize(
      service: String,
      username: String,
      password: String,
      url: Option[String],
      notes: Option[String]
  ): Either[AppError, NormalizedInput] =
    val normalizedService = service.trim
    val normalizedUsername = username.trim
    val errors = List(
      Option.when(normalizedService.isEmpty)("service is required"),
      Option.when(normalizedUsername.isEmpty)("username is required"),
      Option.when(password.isEmpty)("password is required")
    ).flatten

    if errors.nonEmpty then Left(AppError.Validation(errors.mkString("; ")))
    else Right(NormalizedInput(normalizedService, normalizedUsername, password, optional(url), optional(notes)))

  private def optional(value: Option[String]): Option[String] =
    value.map(_.trim).filter(_.nonEmpty)

  private def toEntry(
      id: UUID,
      input: NormalizedInput,
      createdAt: Instant,
      updatedAt: Instant
  ): PasswordEntry =
    PasswordEntry(
      id = id,
      service = input.service,
      username = input.username,
      password = input.password,
      url = input.url,
      notes = input.notes,
      createdAt = createdAt,
      updatedAt = updatedAt
    )

  private def matches(entry: PasswordEntry, criteria: SearchCriteria): Boolean =
    criteria.query.forall { raw =>
      val query = raw.toLowerCase(Locale.ROOT)
      val values = criteria.field match
        case SearchField.All      => Vector(entry.service, entry.username) ++ entry.url ++ entry.notes
        case SearchField.Service  => Vector(entry.service)
        case SearchField.Username => Vector(entry.username)
        case SearchField.Url      => entry.url.toVector
        case SearchField.Notes    => entry.notes.toVector

      values.exists { value =>
        val normalized = value.toLowerCase(Locale.ROOT)
        criteria.mode match
          case SearchMode.Exact   => normalized == query
          case SearchMode.Partial => normalized.contains(query)
      }
    }

object PasswordService:
  private final case class NormalizedInput(
      service: String,
      username: String,
      password: String,
      url: Option[String],
      notes: Option[String]
  )
