package passwordmanager

import cats.effect.IO
import io.circe.syntax.*
import munit.CatsEffectSuite
import org.http4s.EntityEncoder
import org.http4s.HttpApp
import org.http4s.Method
import org.http4s.Request
import org.http4s.Status
import org.http4s.Uri
import org.http4s.circe.CirceEntityCodec.*
import org.http4s.implicits.*
import passwordmanager.http.PasswordRoutes
import passwordmanager.model.CreatePasswordRequest
import passwordmanager.model.ImportResponse
import passwordmanager.model.JsonCodecs.given
import passwordmanager.model.PasswordEntry
import passwordmanager.service.PasswordService
import passwordmanager.storage.FilePasswordRepository

import java.nio.file.Files

final class PasswordRoutesSuite extends CatsEffectSuite:
  test("creates and reads password entry through http routes") {
    app.flatMap { app =>
      val createRequest = Request[IO](Method.POST, uri"/api/v1/passwords")
        .withEntity(CreatePasswordRequest("GitHub", "alice", "secret", None, None).asJson)

      for
        createResponse <- app.run(createRequest)
        created <- createResponse.as[PasswordEntry]
        getResponse <- app.run(Request[IO](Method.GET, Uri.unsafeFromString(s"/api/v1/passwords/${created.id}")))
        fetched <- getResponse.as[PasswordEntry]
      yield
        assertEquals(createResponse.status, Status.Created)
        assertEquals(getResponse.status, Status.Ok)
        assertEquals(fetched.id, created.id)
        assertEquals(fetched.service, "GitHub")
    }
  }

  test("imports and exports csv through http routes") {
    app.flatMap { app =>
      val csv = "service,username,password,url,notes\nGitHub,alice,secret,https://github.com,work\n"
      val importRequest = Request[IO](Method.POST, uri"/api/v1/passwords/import")
        .withEntity(csv)(using EntityEncoder.stringEncoder[IO])

      for
        importResponse <- app.run(importRequest)
        imported <- importResponse.as[ImportResponse]
        exportResponse <- app.run(Request[IO](Method.GET, uri"/api/v1/passwords/export"))
        exported <- exportResponse.as[String]
      yield
        assertEquals(importResponse.status, Status.Created)
        assertEquals(imported.imported, 1)
        assertEquals(exportResponse.status, Status.Ok)
        assert(exported.contains("GitHub,alice,secret,https://github.com,work"))
    }
  }

  test("returns bad request for invalid search params") {
    app.flatMap { app =>
      val request = Request[IO](Method.GET, Uri.unsafeFromString("/api/v1/passwords?match=startsWith"))

      app.run(request).map(response => assertEquals(response.status, Status.BadRequest))
    }
  }

  test("serves swagger ui and openapi yaml") {
    app.flatMap { app =>
      for
        swaggerResponse <- app.run(Request[IO](Method.GET, uri"/swagger"))
        swaggerBody <- swaggerResponse.as[String]
        docsResponse <- app.run(Request[IO](Method.GET, uri"/docs"))
        openApiResponse <- app.run(Request[IO](Method.GET, uri"/openapi.yaml"))
        openApiBody <- openApiResponse.as[String]
      yield
        assertEquals(swaggerResponse.status, Status.Ok)
        assertEquals(docsResponse.status, Status.Ok)
        assert(swaggerBody.contains("SwaggerUIBundle"))
        assert(swaggerBody.contains("/openapi.yaml"))
        assertEquals(openApiResponse.status, Status.Ok)
        assert(openApiBody.contains("openapi: 3.0.3"))
        assert(openApiBody.contains("/api/v1/passwords"))
    }
  }

  private def app: IO[HttpApp[IO]] =
    IO.blocking(Files.createTempFile("password-manager-routes-test", ".json")).flatMap { path =>
      FilePasswordRepository.create[IO](path).map { repository =>
        PasswordRoutes.routes[IO](new PasswordService[IO](repository)).orNotFound
      }
    }
