package passwordmanager

import munit.FunSuite
import passwordmanager.csv.CsvCodec
import passwordmanager.model.CreatePasswordRequest
import passwordmanager.model.PasswordEntry

import java.time.Instant
import java.util.UUID

final class CsvCodecSuite extends FunSuite:
  test("decodes csv with quoted commas and quotes") {
    val csv =
      "service,username,password,url,notes\n" +
        "GitHub,alice,\"sec,ret\",\"https://github.com\",\"uses \"\"work\"\" account\"\n"

    assertEquals(
      CsvCodec.decode(csv),
      Right(
        List(
          CreatePasswordRequest(
            service = "GitHub",
            username = "alice",
            password = "sec,ret",
            url = Some("https://github.com"),
            notes = Some("uses \"work\" account")
          )
        )
      )
    )
  }

  test("rejects csv without required headers") {
    val csv = "service,password\nGitHub,secret\n"

    assertEquals(CsvCodec.decode(csv), Left("CSV header is missing required columns: username"))
  }

  test("encodes csv with escaping") {
    val id = UUID.fromString("00000000-0000-0000-0000-000000000001")
    val now = Instant.parse("2026-05-16T10:00:00Z")
    val entry = PasswordEntry(
      id = id,
      service = "GitHub",
      username = "alice",
      password = "sec,ret",
      url = Some("https://github.com"),
      notes = Some("uses \"work\" account"),
      createdAt = now,
      updatedAt = now
    )

    assertEquals(
      CsvCodec.encode(List(entry)),
      "service,username,password,url,notes\nGitHub,alice,\"sec,ret\",https://github.com,\"uses \"\"work\"\" account\"\n"
    )
  }
