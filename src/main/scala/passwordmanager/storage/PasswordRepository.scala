package passwordmanager.storage

import passwordmanager.model.PasswordEntry
import passwordmanager.model.PasswordHistory

import java.util.UUID

trait PasswordRepository[F[_]]:
  def list: F[List[PasswordEntry]]

  def get(id: UUID): F[Option[PasswordEntry]]

  def create(entry: PasswordEntry): F[PasswordEntry]

  def createMany(entries: List[PasswordEntry]): F[List[PasswordEntry]]

  def update(entry: PasswordEntry, history: Option[PasswordHistory]): F[Option[PasswordEntry]]

  def delete(id: UUID): F[Boolean]

  def history(entryId: UUID): F[List[PasswordHistory]]
