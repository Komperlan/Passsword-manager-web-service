package passwordmanager.http

import cats.effect.Async
import cats.syntax.all.*
import io.circe.Decoder
import io.circe.Encoder
import passwordmanager.model.AppError
import passwordmanager.model.CreatePasswordRequest
import passwordmanager.model.ErrorResponse
import passwordmanager.model.JsonCodecs.given
import passwordmanager.model.SearchCriteria
import passwordmanager.model.UpdatePasswordRequest
import passwordmanager.service.PasswordService
import org.http4s.Header
import org.http4s.HttpRoutes
import org.http4s.Request
import org.http4s.Response
import org.http4s.circe.CirceEntityCodec.*
import org.http4s.dsl.Http4sDsl
import org.typelevel.ci.CIString

import java.util.UUID

object PasswordRoutes:
  def routes[F[_]: Async](service: PasswordService[F]): HttpRoutes[F] =
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    def parseId(raw: String): Either[AppError, UUID] =
      Either.catchNonFatal(UUID.fromString(raw)).leftMap(_ => AppError.Validation(s"Invalid UUID: $raw"))

    def decodeJson[A: Decoder](request: Request[F]): F[Either[AppError, A]] =
      request.as[A].attempt.map(_.leftMap(_ => AppError.Validation("Invalid JSON body")))

    def errorResponse(error: AppError): F[Response[F]] =
      error match
        case AppError.NotFound(_)   => NotFound(ErrorResponse(error.message))
        case AppError.Validation(_) => BadRequest(ErrorResponse(error.message))
        case AppError.Csv(_)        => BadRequest(ErrorResponse(error.message))

    def respond[A: Encoder](result: Either[AppError, A], success: A => F[Response[F]]): F[Response[F]] =
      result.fold(errorResponse, success)

    def respondNoContent(result: Either[AppError, Unit]): F[Response[F]] =
      result.fold(errorResponse, _ => NoContent())

    def withId[A: Encoder](raw: String)(action: UUID => F[Either[AppError, A]])(
        success: A => F[Response[F]]
    ): F[Response[F]] =
      parseId(raw) match
        case Left(error) => errorResponse(error)
        case Right(id)   => action(id).flatMap(result => respond(result, success))

    def withIdNoContent(raw: String)(action: UUID => F[Either[AppError, Unit]]): F[Response[F]] =
      parseId(raw) match
        case Left(error) => errorResponse(error)
        case Right(id)   => action(id).flatMap(respondNoContent)

    def textResponse(body: String, contentType: String): F[Response[F]] =
      Ok(body).map(_.putHeaders(Header.Raw(CIString("Content-Type"), contentType)))

    def csvResponse(body: String): F[Response[F]] =
      Ok(body).map(
        _.putHeaders(
          Header.Raw(CIString("Content-Type"), "text/csv; charset=utf-8"),
          Header.Raw(CIString("Content-Disposition"), "attachment; filename=\"passwords.csv\"")
        )
      )

    def oldestLimit(request: Request[F]): Either[AppError, Int] =
      request.params
        .get("oldestLimit")
        .orElse(request.params.get("limit"))
        .map(value => value.toIntOption.toRight(AppError.Validation(s"Invalid oldestLimit: $value")))
        .getOrElse(Right(5))

    HttpRoutes.of[F] {
      case GET -> Root / "health" =>
        Ok(Map("status" -> "ok"))

      case GET -> Root / "docs" =>
        textResponse(OpenApi.swaggerUi, "text/html; charset=utf-8")

      case GET -> Root / "swagger" =>
        textResponse(OpenApi.swaggerUi, "text/html; charset=utf-8")

      case GET -> Root / "swagger-ui" =>
        textResponse(OpenApi.swaggerUi, "text/html; charset=utf-8")

      case GET -> Root / "openapi.yaml" =>
        textResponse(OpenApi.yaml, "application/yaml; charset=utf-8")

      case request @ GET -> Root / "api" / "v1" / "passwords" =>
        SearchCriteria.fromParams(request.params).leftMap(AppError.Validation.apply) match
          case Left(error) => errorResponse(error)
          case Right(criteria) =>
            service.list(criteria).flatMap(result => respond(result, Ok(_)))

      case request @ POST -> Root / "api" / "v1" / "passwords" =>
        decodeJson[CreatePasswordRequest](request).flatMap {
          case Left(error) => errorResponse(error)
          case Right(body) => service.create(body).flatMap(result => respond(result, Created(_)))
        }

      case request @ POST -> Root / "api" / "v1" / "passwords" / "import" =>
        request.bodyText.compile.string.flatMap { body =>
          service.importCsv(body).flatMap(result => respond(result, Created(_)))
        }

      case GET -> Root / "api" / "v1" / "passwords" / "export" =>
        service.exportCsv.flatMap(csvResponse)

      case request @ GET -> Root / "api" / "v1" / "passwords" / "stats" =>
        oldestLimit(request) match
          case Left(error) => errorResponse(error)
          case Right(limit) =>
            service.stats(limit).flatMap(result => respond(result, Ok(_)))

      case GET -> Root / "api" / "v1" / "passwords" / rawId / "history" =>
        withId(rawId)(service.history)(Ok(_))

      case GET -> Root / "api" / "v1" / "passwords" / rawId =>
        withId(rawId)(service.get)(Ok(_))

      case request @ PUT -> Root / "api" / "v1" / "passwords" / rawId =>
        parseId(rawId) match
          case Left(error) => errorResponse(error)
          case Right(id) =>
            decodeJson[UpdatePasswordRequest](request).flatMap {
              case Left(error) => errorResponse(error)
              case Right(body) => service.update(id, body).flatMap(result => respond(result, Ok(_)))
            }

      case DELETE -> Root / "api" / "v1" / "passwords" / rawId =>
        withIdNoContent(rawId)(service.delete)
    }
