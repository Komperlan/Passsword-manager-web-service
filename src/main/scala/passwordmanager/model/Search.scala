package passwordmanager.model

import java.util.Locale

enum SearchMode:
  case Exact, Partial

object SearchMode:
  def from(value: String): Either[String, SearchMode] =
    value.trim.toLowerCase(Locale.ROOT) match
      case "exact"   => Right(SearchMode.Exact)
      case "partial" => Right(SearchMode.Partial)
      case other     => Left(s"Unknown match mode: $other")

enum SearchField:
  case All, Service, Username, Url, Notes

object SearchField:
  def from(value: String): Either[String, SearchField] =
    value.trim.toLowerCase(Locale.ROOT) match
      case "all"      => Right(SearchField.All)
      case "service"  => Right(SearchField.Service)
      case "username" => Right(SearchField.Username)
      case "url"      => Right(SearchField.Url)
      case "notes"    => Right(SearchField.Notes)
      case other      => Left(s"Unknown search field: $other")

final case class SearchCriteria(query: Option[String], mode: SearchMode, field: SearchField)

object SearchCriteria:
  val empty: SearchCriteria = SearchCriteria(None, SearchMode.Partial, SearchField.All)

  def fromParams(params: Map[String, String]): Either[String, SearchCriteria] =
    for
      mode <- params.get("match").map(SearchMode.from).getOrElse(Right(SearchMode.Partial))
      field <- params.get("field").map(SearchField.from).getOrElse(Right(SearchField.All))
    yield SearchCriteria(params.get("query").map(_.trim).filter(_.nonEmpty), mode, field)
