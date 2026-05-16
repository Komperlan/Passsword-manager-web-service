package passwordmanager

import cats.effect.IO
import munit.CatsEffectSuite
import passwordmanager.model.AppError
import passwordmanager.model.CreatePasswordRequest
import passwordmanager.model.SearchCriteria
import passwordmanager.model.SearchField
import passwordmanager.model.SearchMode
import passwordmanager.model.UpdatePasswordRequest
import passwordmanager.service.PasswordService
import passwordmanager.storage.FilePasswordRepository

import java.nio.file.Files

final class PasswordServiceSuite extends CatsEffectSuite:
  test("creates entries and searches by exact and partial match") {
    service.flatMap { service =>
      for
        created <- value(
          service.create(
            CreatePasswordRequest("GitHub", "alice", "secret", Some("https://github.com"), Some("work"))
          )
        )
        partial <- value(service.list(SearchCriteria(Some("git"), SearchMode.Partial, SearchField.Service)))
        exact <- value(service.list(SearchCriteria(Some("github"), SearchMode.Exact, SearchField.Service)))
        missed <- value(service.list(SearchCriteria(Some("git"), SearchMode.Exact, SearchField.Service)))
      yield
        assertEquals(partial.map(_.id), List(created.id))
        assertEquals(exact.map(_.id), List(created.id))
        assertEquals(missed, Nil)
    }
  }

  test("stores password change history") {
    service.flatMap { service =>
      for
        created <- value(service.create(CreatePasswordRequest("GitHub", "alice", "old", None, None)))
        updated <- value(service.update(created.id, UpdatePasswordRequest("GitHub", "alice", "new", None, None)))
        history <- value(service.history(created.id))
      yield
        assertEquals(updated.password, "new")
        assertEquals(history.size, 1)
        assertEquals(history.head.oldPassword, "old")
        assertEquals(history.head.newPassword, "new")
    }
  }

  test("calculates password reuse statistics") {
    service.flatMap { service =>
      for
        _ <- value(service.create(CreatePasswordRequest("GitHub", "alice", "same", None, None)))
        _ <- value(service.create(CreatePasswordRequest("GitLab", "bob", "same", None, None)))
        _ <- value(service.create(CreatePasswordRequest("Slack", "carol", "unique", None, None)))
        stats <- value(service.stats(2))
      yield
        assertEquals(stats.totalEntries, 3)
        assertEquals(stats.uniquePasswordValues, 2)
        assertEquals(stats.reusedPasswordValues, 1)
        assertEquals(stats.entriesWithReusedPasswords, 2)
        assertEquals(stats.oldestPasswords.size, 2)
    }
  }

  private def service: IO[PasswordService[IO]] =
    IO.blocking(Files.createTempFile("password-manager-service-test", ".json")).flatMap { path =>
      FilePasswordRepository.create[IO](path).map(repository => new PasswordService[IO](repository))
    }

  private def value[A](fa: IO[Either[AppError, A]]): IO[A] =
    fa.flatMap {
      case Right(value) => IO.pure(value)
      case Left(error)  => IO.raiseError(new RuntimeException(error.message))
    }
