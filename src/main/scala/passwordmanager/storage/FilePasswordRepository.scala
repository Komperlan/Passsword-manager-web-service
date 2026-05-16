package passwordmanager.storage

import cats.effect.Ref
import cats.effect.Sync
import cats.syntax.flatMap.*
import cats.syntax.functor.*
import io.circe.Decoder
import io.circe.Encoder
import io.circe.parser.decode
import io.circe.syntax.*
import io.circe.generic.semiauto.deriveDecoder
import io.circe.generic.semiauto.deriveEncoder
import passwordmanager.model.JsonCodecs.given
import passwordmanager.model.PasswordEntry
import passwordmanager.model.PasswordHistory

import java.nio.charset.StandardCharsets
import java.nio.file.Files as JFiles
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.UUID

final class FilePasswordRepository[F[_]: Sync] private (
    path: Path,
    stateRef: Ref[F, FilePasswordRepository.StoreState]
) extends PasswordRepository[F]:
  import FilePasswordRepository.StoreState
  import FilePasswordRepository.StoredData

  def list: F[List[PasswordEntry]] =
    stateRef.get.map(_.entries.values.toList.sortBy(_.createdAt.toEpochMilli))

  def get(id: UUID): F[Option[PasswordEntry]] =
    stateRef.get.map(_.entries.get(id))

  def create(entry: PasswordEntry): F[PasswordEntry] =
    stateRef
      .modify { state =>
        val next = state.copy(entries = state.entries.updated(entry.id, entry))
        (next, next)
      }
      .flatMap(persist)
      .as(entry)

  def createMany(entries: List[PasswordEntry]): F[List[PasswordEntry]] =
    stateRef
      .modify { state =>
        val nextEntries = entries.foldLeft(state.entries)((acc, entry) => acc.updated(entry.id, entry))
        val next = state.copy(entries = nextEntries)
        (next, next)
      }
      .flatMap(persist)
      .as(entries)

  def update(entry: PasswordEntry, history: Option[PasswordHistory]): F[Option[PasswordEntry]] =
    stateRef
      .modify { state =>
        if state.entries.contains(entry.id) then
          val nextHistories = history.fold(state.histories)(state.histories :+ _)
          val next = state.copy(entries = state.entries.updated(entry.id, entry), histories = nextHistories)
          (next, Some((next, entry)))
        else (state, None)
      }
      .flatMap {
        case Some((state, entry)) => persist(state).as(Some(entry))
        case None                 => Sync[F].pure(None)
      }

  def delete(id: UUID): F[Boolean] =
    stateRef
      .modify { state =>
        if state.entries.contains(id) then
          val next = state.copy(entries = state.entries - id, histories = state.histories.filterNot(_.entryId == id))
          (next, Some(next))
        else (state, None)
      }
      .flatMap {
        case Some(state) => persist(state).as(true)
        case None        => Sync[F].pure(false)
      }

  def history(entryId: UUID): F[List[PasswordHistory]] =
    stateRef.get.map(_.histories.filter(_.entryId == entryId).toList.sortBy(_.changedAt.toEpochMilli).reverse)

  private def persist(state: StoreState): F[Unit] =
    Sync[F].blocking {
      val parent = path.getParent
      if parent != null then JFiles.createDirectories(parent)

      val data = StoredData(
        entries = state.entries.values.toList.sortBy(_.createdAt.toEpochMilli),
        histories = state.histories.toList.sortBy(_.changedAt.toEpochMilli)
      )

      JFiles.writeString(
        path,
        data.asJson.spaces2,
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.TRUNCATE_EXISTING,
        StandardOpenOption.WRITE
      )
    }.void

object FilePasswordRepository:
  private final case class StoreState(entries: Map[UUID, PasswordEntry], histories: Vector[PasswordHistory])

  private object StoreState:
    val empty: StoreState = StoreState(Map.empty, Vector.empty)

    def from(data: StoredData): StoreState =
      StoreState(data.entries.map(entry => entry.id -> entry).toMap, data.histories.toVector)

  private final case class StoredData(entries: List[PasswordEntry], histories: List[PasswordHistory])

  private object StoredData:
    given Encoder[StoredData] = deriveEncoder[StoredData]
    given Decoder[StoredData] = deriveDecoder[StoredData]

  def create[F[_]: Sync](path: Path): F[PasswordRepository[F]] =
    for
      state <- load(path)
      ref <- Ref.of[F, StoreState](state)
    yield new FilePasswordRepository(path, ref)

  private def load[F[_]: Sync](path: Path): F[StoreState] =
    Sync[F].blocking {
      if JFiles.exists(path) then
        val raw = JFiles.readString(path, StandardCharsets.UTF_8)
        if raw.trim.isEmpty then StoreState.empty
        else
          decode[StoredData](raw) match
            case Right(data) => StoreState.from(data)
            case Left(error) =>
              throw IllegalStateException(s"Cannot read storage file ${path.toAbsolutePath}: ${error.getMessage}")
      else StoreState.empty
    }
