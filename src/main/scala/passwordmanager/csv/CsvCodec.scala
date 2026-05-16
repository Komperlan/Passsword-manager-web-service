package passwordmanager.csv

import passwordmanager.model.CreatePasswordRequest
import passwordmanager.model.PasswordEntry

object CsvCodec:
  private val headers = Vector("service", "username", "password", "url", "notes")

  def encode(entries: List[PasswordEntry]): String =
    val rows =
      headers +: entries.map(entry =>
        Vector(
          entry.service,
          entry.username,
          entry.password,
          entry.url.getOrElse(""),
          entry.notes.getOrElse("")
        )
      )

    rows.map(_.map(escape).mkString(",")).mkString("\n") + "\n"

  def decode(input: String): Either[String, List[CreatePasswordRequest]] =
    parseRows(input).flatMap { rows =>
      val meaningfulRows = rows.filterNot(_.forall(_.trim.isEmpty))

      meaningfulRows.headOption.toRight("CSV must contain a header row").flatMap { header =>
        val indexes = header.map(_.trim.toLowerCase).zipWithIndex.toMap
        val missing = Vector("service", "username", "password").filterNot(indexes.contains)

        if missing.nonEmpty then Left(s"CSV header is missing required columns: ${missing.mkString(", ")}")
        else
          meaningfulRows.tail.zipWithIndex
            .foldLeft(Right(Vector.empty): Either[String, Vector[CreatePasswordRequest]]) {
              case (Left(error), _) => Left(error)
              case (Right(acc), (row, index)) =>
                rowToRequest(row, indexes, index + 2).map(acc :+ _)
            }
            .map(_.toList)
      }
    }

  private def rowToRequest(
      row: Vector[String],
      indexes: Map[String, Int],
      rowNumber: Int
  ): Either[String, CreatePasswordRequest] =
    val service = value(row, indexes, "service").trim
    val username = value(row, indexes, "username").trim
    val password = value(row, indexes, "password")

    if service.isEmpty then Left(s"Row $rowNumber: service is required")
    else if username.isEmpty then Left(s"Row $rowNumber: username is required")
    else if password.isEmpty then Left(s"Row $rowNumber: password is required")
    else
      Right(
        CreatePasswordRequest(
          service = service,
          username = username,
          password = password,
          url = optional(value(row, indexes, "url")),
          notes = optional(value(row, indexes, "notes"))
        )
      )

  private def value(row: Vector[String], indexes: Map[String, Int], name: String): String =
    indexes.get(name).flatMap(row.lift).getOrElse("")

  private def optional(value: String): Option[String] =
    Option(value.trim).filter(_.nonEmpty)

  private def escape(value: String): String =
    val escaped = value.replace("\"", "\"\"")
    val needsQuotes = escaped.exists(ch => ch == ',' || ch == '"' || ch == '\n' || ch == '\r')
    if needsQuotes then "\"" + escaped + "\"" else escaped

  private def parseRows(input: String): Either[String, Vector[Vector[String]]] =
    val rows = Vector.newBuilder[Vector[String]]
    val field = new StringBuilder
    var row = Vector.empty[String]
    var inQuotes = false
    var index = 0

    def finishField(): Unit =
      row = row :+ field.toString
      field.clear()

    def finishRow(): Unit =
      finishField()
      rows += row
      row = Vector.empty[String]

    while index < input.length do
      val char = input.charAt(index)

      if inQuotes then
        if char == '"' then
          val hasEscapedQuote = index + 1 < input.length && input.charAt(index + 1) == '"'
          if hasEscapedQuote then
            field.append('"')
            index += 1
          else inQuotes = false
        else field.append(char)
      else
        char match
          case '"' if field.isEmpty => inQuotes = true
          case ','                  => finishField()
          case '\n'                 => finishRow()
          case '\r' =>
            finishRow()
            if index + 1 < input.length && input.charAt(index + 1) == '\n' then index += 1
          case other => field.append(other)

      index += 1

    if inQuotes then Left("CSV contains an unclosed quoted field")
    else
      if field.nonEmpty || row.nonEmpty then finishRow()
      Right(rows.result())
