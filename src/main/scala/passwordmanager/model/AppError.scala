package passwordmanager.model

import java.util.UUID

sealed trait AppError:
  def message: String

object AppError:
  final case class NotFound(id: UUID) extends AppError:
    val message: String = s"Password entry $id was not found"

  final case class Validation(message: String) extends AppError

  final case class Csv(message: String) extends AppError
